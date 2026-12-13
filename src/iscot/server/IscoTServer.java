package iscot.server;

import java.io.EOFException;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import iscot.enums.Areas;
import iscot.enums.Type;
import iscot.events.Event;
import iscot.events.HighLevelOrderEvent;
import iscot.events.RegistrationEvent;
import iscot.events.SensorEvent;
import iscot.protocol.ConsumptionAck;

public final class IscoTServer {

	private static final int DEFAULT_PORT = 5000;
	private static final int WAIT_PERIOD_MS = 2000;
	private static long clientSequence = 0;
	private static final List<ConnectedClient> CLIENTS = new ArrayList<>();
	private static final ConcurrentHashMap<String, PendingDelivery> PENDING_DELIVERIES = new ConcurrentHashMap<>();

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

	private static class PendingDelivery {
		private final Set<String> awaitingClientIds = new HashSet<>();
		private final ModifiedCountDownLatch latch;

		PendingDelivery(List<ConnectedClient> subscribers) {
			for (ConnectedClient subscriber : subscribers) {
				awaitingClientIds.add(subscriber.id);
			}
			latch = new ModifiedCountDownLatch(awaitingClientIds.size());
		}

		synchronized boolean acknowledge(String clientId) {
			if (!awaitingClientIds.remove(clientId)) {
				return false;
			}
			latch.countdown();
			return true;
		}

		synchronized int remainingConsumers() {
			return awaitingClientIds.size();
		}

		void await(int waitPeriod) throws InterruptedException {
			latch.await(waitPeriod);
		}
	}

	// Gere a fila FIFO de um tópico e coordena o consumo com ModifiedCountDownLatch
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
					try {
						dispatch(currentEvent, subscribers);
					} finally {
						removeHead();
					}
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					break;
				}
			}
		}

		private void dispatch(Event event, List<ConnectedClient> subscribers) throws InterruptedException {
			if (subscribers.isEmpty()) {
				return;
			}

			PendingDelivery pendingDelivery = new PendingDelivery(subscribers);
			if (PENDING_DELIVERIES.putIfAbsent(event.getEventId(), pendingDelivery) != null) {
				System.err.println("[" + topicName + "] Duplicate pending event ID: " + event.getEventId());
				return;
			}

			try {
				for (ConnectedClient client : subscribers) {
					Thread deliveryThread = new Thread(() -> {
						try {
							client.send(event);
						} catch (IOException e) {
							System.err.println("[" + topicName + "] Falha ao enviar evento para " + client.id
									+ ": " + e.getMessage());
						}
					}, "deliver-" + topicName.toLowerCase() + "-" + client.id);
					deliveryThread.start();
				}

				pendingDelivery.await(WAIT_PERIOD_MS);
				if (pendingDelivery.remainingConsumers() > 0) {
					System.err.println("[" + topicName + "] Timed out waiting for "
							+ pendingDelivery.remainingConsumers() + " consumer acknowledgement(s) for event "
							+ event.getEventId());
				}
			} finally {
				PENDING_DELIVERIES.remove(event.getEventId(), pendingDelivery);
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
					if (message instanceof ConsumptionAck) {
						handleAcknowledgement((ConsumptionAck) message, currentClient);
						continue;
					}
					if (!(message instanceof Event)) {
						reject(clientSocket, "Only Event objects and consumption acknowledgements are accepted");
						return;
					}
					Event event = (Event) message;
					if (event.getEventId() == null || event.getEventId().isEmpty()) {
						reject(clientSocket, "Published events must have a unique event ID");
						return;
					}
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
		} finally {
			if (currentClient != null) {
				synchronized (CLIENTS) {
					CLIENTS.remove(currentClient);
				}
			}
		}
	}

	private static void handleAcknowledgement(ConsumptionAck acknowledgement, ConnectedClient sender) {
		if (acknowledgement.getEventId() == null || acknowledgement.getEventId().isEmpty()) {
			reject(sender, "Acknowledgement must include an event ID");
			return;
		}
		if (!sender.id.equals(acknowledgement.getConsumerId())) {
			reject(sender, "Acknowledgement consumer ID does not match the registered client");
			return;
		}

		PendingDelivery pendingDelivery = PENDING_DELIVERIES.get(acknowledgement.getEventId());
		if (pendingDelivery == null || !pendingDelivery.acknowledge(sender.id)) {
			System.err.println("Ignored duplicate, unexpected, or late acknowledgement for event "
					+ acknowledgement.getEventId() + " from " + sender.id);
		}
	}

	private static void routeEvent(Event event) {
		if (event instanceof SensorEvent) {
			SENSOR_TOPIC_QUEUE.publish(event);
		} else if (event instanceof HighLevelOrderEvent) {
			HIGHLEVEL_TOPIC_QUEUE.publish(event);
		}
	}

	private static Areas extractArea(Event event) {
		if (event instanceof SensorEvent) {
			return ((SensorEvent) event).getArea();
		} else if (event instanceof HighLevelOrderEvent) {
			return ((HighLevelOrderEvent) event).getArea();
		}
		return null;
	}

	private static List<ConnectedClient> getSubscribers(Type type, Areas area) {
		List<ConnectedClient> subscribers = new ArrayList<>();
		synchronized (CLIENTS) {
			for (ConnectedClient client : CLIENTS) {
				if (client.type == type && client.area == area) {
					subscribers.add(client);
				}
			}
		}
		return subscribers;
	}

	private static boolean isSupportedType(Type type) {
		return type == Type.SENSOR || type == Type.DECIDER || type == Type.ACTUATOR;
	}

	private static void reject(Socket socket, String reason) {
		System.err.println("Rejected client " + socket.getRemoteSocketAddress() + ": " + reason);
	}

	private static void reject(ConnectedClient client, String reason) {
		System.err.println("Rejected message from client " + client.id + ": " + reason);
	}
}