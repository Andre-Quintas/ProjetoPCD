package iscot.client;

import java.io.IOException;
import java.io.ObjectOutputStream;

import javax.swing.SwingUtilities;

import iscot.events.Event;
import iscot.protocol.ConsumptionAck;

public final class ClientAcknowledgements {

	private ClientAcknowledgements() {
	}

	public static void acknowledge(ObjectOutputStream output, Event event, String clientId) throws IOException {
		synchronized (output) {
			output.writeObject(new ConsumptionAck(event.getEventId(), clientId));
			output.flush();
		}
	}

	public static void acknowledgeAfterUiUpdate(ObjectOutputStream output, Event event, String clientId,
			Runnable update) {
		SwingUtilities.invokeLater(() -> {
			update.run();
			try {
				acknowledge(output, event, clientId);
			} catch (IOException e) {
				System.err.println("Failed to acknowledge event " + event.getEventId() + ": " + e.getMessage());
			}
		});
	}
}
