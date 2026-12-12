package iscot.server;

import java.io.EOFException;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import iscot.enums.Type;
import iscot.events.Event;
import iscot.events.RegistrationEvent;

public final class IscoTServer {

	private static final int DEFAULT_PORT = 5000;
	private static final AtomicLong CLIENT_SEQUENCE = new AtomicLong();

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

		try (ServerSocket serverSocket = new ServerSocket(port)) {
			System.out.println("IscoT server listening on port " + port);
			while (true) {
				Socket clientSocket = serverSocket.accept();
				long sequence = CLIENT_SEQUENCE.incrementAndGet();
				Thread clientThread = new Thread(
						() -> handleClient(clientSocket, sequence),
						"iscot-client-" + sequence);
				clientThread.start();
			}
		}
	}

	private static void handleClient(Socket socket, long sequence) {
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
				System.out.println("Registered client " + clientId + " (" + request.getType()
						+ ", " + request.getArea() + ")");

				while (true) {
					Object message = input.readObject();
					if (!(message instanceof Event)) {
						reject(clientSocket, "Only Event objects can be sent after registration");
						return;
					}
					System.out.println("Event from " + clientId + ": " + message);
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
	}

	private static boolean isSupportedType(Type type) {
		return type == Type.SENSOR || type == Type.DECIDER || type == Type.ACTUATOR;
	}

	private static void reject(Socket socket, String reason) {
		System.err.println("Rejected client " + socket.getRemoteSocketAddress() + ": " + reason);
	}
}
