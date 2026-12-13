package iscot.protocol;

import java.io.Serializable;

public final class ConsumptionAck implements Serializable {

	private static final long serialVersionUID = 1L;

	private final String eventId;
	private final String consumerId;

	public ConsumptionAck(String eventId, String consumerId) {
		this.eventId = eventId;
		this.consumerId = consumerId;
	}

	public String getEventId() {
		return eventId;
	}

	public String getConsumerId() {
		return consumerId;
	}
}
