package iscot.events;

import iscot.enums.Areas;

public class AreaTemperatureOrderEvent extends HighLevelOrderEvent {

	private static final long serialVersionUID = 1L;

	private final double temperature;
	
	public AreaTemperatureOrderEvent(String eventId, Areas area, double temperature) {
		super(eventId, area);
		this.temperature = temperature;
	}
	
	public double getTemperature() {
		return temperature;
	}
	
	@Override
    public String toString() {
        return "AreaTemperatureOrderEvent [eventId=" + getEventId() + ", area=" + getArea() + ", temperature=" + temperature + "Cº]";
    }

}
