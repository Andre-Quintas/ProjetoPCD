package iscot.events;

import java.sql.Time;

import iscot.enums.Type;
import iscot.enums.Areas;

public abstract class SensorEvent extends Event{

	private static final long serialVersionUID = 1L;

	public SensorEvent(String eventId, Areas area) {
		super(eventId, area, Type.SENSOR);
	}

}
