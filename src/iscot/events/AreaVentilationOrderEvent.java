package iscot.events;

import iscot.enums.Areas;

public class AreaVentilationOrderEvent extends HighLevelOrderEvent {

	private static final long serialVersionUID = 1L;

	private final boolean turnOn;
	
	public AreaVentilationOrderEvent(String eventId, Areas area, boolean turnOn) {
		super(eventId, area);
		this.turnOn = turnOn;
	}
	
	public boolean isTurnOn() {
		return turnOn;
	}
	
	@Override
    public String toString() {
        return "AreaVentilationOrderEvent [eventId=" + getEventId() + ", area=" + getArea() + ", turnOn=" + turnOn + "]";
    }
}
