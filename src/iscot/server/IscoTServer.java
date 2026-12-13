package iscot.server;

import java.io.EOFException;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import iscot.enums.Type;
import iscot.enums.Areas;
import iscot.events.Event;
import iscot.events.RegistrationEvent;
import iscot.events.HighLevelOrderEvent;
import iscot.events.SensorEvent;

public final class IscoTServer {

	private static final int DEFAULT_PORT = 5000;
	private static final int WAIT_PERIOD_MS = 2000;
	private static long clientSequence = 0;
	private static final List<ConnectedClient> CLIENTS = new ArrayList<>();
	
	// Filas de eventos separadas por tópico 
	private static final TopicQueue SENSOR_TOPIC_QUEUE = new TopicQueue("SENSOR", Type.DECIDER);
	private static final TopicQueue HIGHLEVEL_TOPIC_QUEUE = new TopicQueue("HIGHLEVEL", Type.ACTUATOR);
		
	
	private static class ConnectedClient {
		final String id;
		final Areas area;
		final Type type;
		final ObjectOutputStream out;

		ConnectedClient(String id, Areas area, Type type, ObjectOutputStream out) {
			this.id = id;
			this.area = area;
			this.type = type;
			this.out = out;
		}

		synchronized void send(Event event) throws IOException {
			out.writeObject(event);
			out.flush();
		}
	}
	
	
	// Gere a fila FIFO de um tópico e coordena o consumo com ModifiedCountdownLatch
		private static class TopicQueue implements Runnable {
			private final String topicName;
			private final Type targetConsumerType;
			private final LinkedList<Event> queue = new LinkedList<>();

			TopicQueue(String topicName, Type targetConsumerType) {
				this.topicName = topicName;
				this.targetConsumerType = targetConsumerType;
			}

			public synchronized void publish(Event event) {
				queue.addLast(event);
				notifyAll();
			}

			private synchronized Event peekNextEvent() throws InterruptedException {
				while (queue.isEmpty()) {
					wait();
				}
				return queue.peekFirst();
			}

			private synchronized void removeHead() {
				if (!queue.isEmpty()) {
					queue.removeFirst();
				}
			}

			@Override
			public void run() {
				while (true) {
					try {
						Event currentEvent = peekNextEvent();
						Areas eventArea = extractArea(currentEvent);

						List<ConnectedClient> subscribers = getSubscribers(targetConsumerType, eventArea);
						if (!subscribers.isEmpty()) {
							ModifiedCountdownLatch latch = new ModifiedCountdownLatch(subscribers.size());

							for (ConnectedClient client : subscribers) {
								Thread deliveryThread = new Thread(() -> {
									try {
										client.send(currentEvent);
									} catch (IOException e) {
										System.err.println("[" + topicName + "] Falha ao enviar evento para " + client.id);
									} finally {
										latch.countdown();
									}
								});
								deliveryThread.start();
							}

							latch.await(WAIT_PERIOD_MS);
						}

						removeHead();
					} catch (InterruptedException e) {
						Thread.currentThread().interrupt();
						break;
					}
				}
			}
		}
		

	private IscoTServer() {
	}

	public static void main(String[] args) throws IOException {
		if (args.length > 1) {
			throw new IllegalArgumentException("Usage: IscoTServer [port]");
		}

		int port = args.length == 0 ? DEFAULT_PORT : Integer.parseInt(args[0]);
		if (port < 1 || port > 65535) {
			throw new IllegalArgumentException("Port must be between 1 and 65535");
		}
		
		
		// Arranca as threads gestoras das filas de cada tópico
		new Thread(SENSOR_TOPIC_QUEUE, "topic-sensor-dispatcher").start();
		new Thread(HIGHLEVEL_TOPIC_QUEUE, "topic-highlevel-dispatcher").start();

				
		try (ServerSocket serverSocket = new ServerSocket(port)) {
			System.out.println("IscoT server listening on port " + port);
			while (true) {
				Socket clientSocket = serverSocket.accept();
				long sequence;
				synchronized (IscoTServer.class) {
					sequence = ++clientSequence;
				}
				Thread clientThread = new Thread(
						() -> handleClient(clientSocket, sequence),
						"iscot-client-" + sequence);
				clientThread.start();
			}
		}
	}

	private static void handleClient(Socket socket, long sequence) {
		ConnectedClient currentClient = null;
		try (Socket clientSocket = socket;
				ObjectOutputStream output = new ObjectOutputStream(clientSocket.getOutputStream())) {
			output.flush();
			try (ObjectInputStream input = new ObjectInputStream(clientSocket.getInputStream())) {
				Object firstMessage = input.readObject();
				if (!(firstMessage instanceof RegistrationEvent)) {
					reject(clientSocket, "First message must be a RegistrationEvent");
					return;
				}

				RegistrationEvent request = (RegistrationEvent) firstMessage;
				if (request.getArea() == null || !isSupportedType(request.getType())) {
					reject(clientSocket, "Registration has an invalid area or client type");
					return;
				}

				String clientId = UUID.randomUUID().toString();
				RegistrationEvent accepted = new RegistrationEvent(
						clientId, request.getArea(), request.getType());
				output.writeObject(accepted);
				output.flush();
				
				currentClient = new ConnectedClient(clientId, request.getArea(), request.getType(), output);
				synchronized (CLIENTS) {
					CLIENTS.add(currentClient);
				}
				
				System.out.println("Registered client " + clientId + " (" + request.getType()
						+ ", " + request.getArea() + ")");

				while (true) {
					Object message = input.readObject();
					if (!(message instanceof Event)) {
						reject(clientSocket, "Only Event objects can be sent after registration");
						return;
					}
					Event event = (Event) message;
					System.out.println("Event from " + clientId + ": " + message);
					routeEvent(event);
				}
			} catch (EOFException e) {
				System.out.println("Client connection closed (connection " + sequence + ")");
			} catch (ClassNotFoundException e) {
				System.err.println("Could not read a message from connection " + sequence + ": "
						+ e.getMessage());
			}
		} catch (IOException e) {
			System.err.println("Client connection " + sequence + " failed: " + e.getMessage());
		}
		finally {
			if (currentClient != null) {
				synchronized (CLIENTS) {
					CLIENTS.remove(currentClient);
				}
			}
		}
	}
	
	
	private static void routeEvent(Event event) {
		List<ConnectedClient> snapshot;
		synchronized (CLIENTS) {
			snapshot = new ArrayList<>(CLIENTS);
		}

		if (event instanceof SensorEvent) {
			SensorEvent sensorEvent = (SensorEvent) event;
			for (ConnectedClient client : snapshot) {
				if (client.type == Type.DECIDER && client.area == sensorEvent.getArea()) {
					try {
						client.send(sensorEvent);
					} catch (IOException e) {
						System.err.println("Failed to send sensor event to decider " + client.id);
					}
				}
			}
		} else if (event instanceof HighLevelOrderEvent) {
			HighLevelOrderEvent orderEvent = (HighLevelOrderEvent) event;
			for (ConnectedClient client : snapshot) {
				if (client.type == Type.ACTUATOR && client.area == orderEvent.getArea()) {
					try {
						client.send(orderEvent);
					} catch (IOException e) {
						System.err.println("Failed to send order to actuator " + client.id);
					}
				}
			}
		}
	}
	

	private static boolean isSupportedType(Type type) {
		return type == Type.SENSOR || type == Type.DECIDER || type == Type.ACTUATOR;
	}

	private static void reject(Socket socket, String reason) {
		System.err.println("Rejected client " + socket.getRemoteSocketAddress() + ": " + reason);
	}
}
