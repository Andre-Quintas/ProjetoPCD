package iscot.events;

import iscot.enums.Areas;
import iscot.enums.Type;

public class RegistrationEvent extends Event {

	private static final long serialVersionUID = 1L;

	public RegistrationEvent(String eventId, Areas area, Type type) {
		super(eventId, area, type);
	}
	
	@Override
    public String toString() {
        return "RegistrationEvent [eventId=" + getEventId() + ", area=" + getArea() + ", type=" + getType() + ", timestamp=" + getTimestamp() + "]";
    }

}
