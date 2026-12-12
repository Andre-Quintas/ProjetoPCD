package iscot.events;

import iscot.enums.Areas;
import iscot.enums.Type;

public abstract class HighLevelOrderEvent extends Event{

	private static final long serialVersionUID = 1L;

	public HighLevelOrderEvent(String eventId, Areas area) {
		super(eventId, area, Type.DECIDER);
	}

}
