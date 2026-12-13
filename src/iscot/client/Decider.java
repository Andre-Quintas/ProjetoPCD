package iscot.client;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.util.UUID;

import iscot.enums.Areas;
import iscot.enums.Type;
import iscot.events.Event;
import iscot.events.AreaIrrigationOrderEvent;
import iscot.events.AreaLightingOrderEvent;
import iscot.events.AreaTemperatureOrderEvent;
import iscot.events.AreaVentilationOrderEvent;
import iscot.events.GroundMoistureSensorEvent;
import iscot.events.HighLevelOrderEvent;
import iscot.events.HumiditySensorEvent;
import iscot.events.LightSensorEvent;
import iscot.events.RegistrationEvent;
import iscot.events.TemperatureSensorEvent;

public class Decider {

	public static void main(String[] args) throws IOException, ClassNotFoundException {
		if (args.length != 3) {
			System.err.println("Invalid arguments!");
			return;
		}

		String host = args[0];
		int port = Integer.parseInt(args[1]);
		Areas area = Areas.valueOf(args[2]);

		Socket socket = new Socket(host, port);
		ObjectOutputStream out = new ObjectOutputStream(socket.getOutputStream());
		out.flush();
		ObjectInputStream in = new ObjectInputStream(socket.getInputStream());

		RegistrationEvent regRequest = new RegistrationEvent(null, area, Type.DECIDER);
		out.writeObject(regRequest);
		out.flush();

		RegistrationEvent regResponse = (RegistrationEvent) in.readObject();
		String clientId = regResponse.getEventId();
		System.out.println("Decisor registado com ID: " + clientId + " na área " + area);

		while (true) {
			Object msg = in.readObject();
			if (!(msg instanceof Event)) {
				throw new IOException("Unexpected message from server: " + msg);
			}
			Event consumedEvent = (Event) msg;
			HighLevelOrderEvent order = null;

			if (msg instanceof HumiditySensorEvent) {
				HumiditySensorEvent event = (HumiditySensorEvent) msg;
				System.out.println("Decisor recebeu: " + event);
				boolean turnOn = event.getHumidity() > 60.0;
				order = new AreaVentilationOrderEvent(UUID.randomUUID().toString(), area, turnOn);

			} else if (msg instanceof LightSensorEvent) {
				LightSensorEvent event = (LightSensorEvent) msg;
				System.out.println("Decisor recebeu: " + event);
				boolean turnOn = event.getLight() < 40.0;
				order = new AreaLightingOrderEvent(UUID.randomUUID().toString(), area, turnOn);

			} else if (msg instanceof GroundMoistureSensorEvent) {
				GroundMoistureSensorEvent event = (GroundMoistureSensorEvent) msg;
				System.out.println("Decisor recebeu: " + event);
				boolean turnOn = event.getGroundMoisture() < 35.0;
				order = new AreaIrrigationOrderEvent(UUID.randomUUID().toString(), area, turnOn);

			} else if (msg instanceof TemperatureSensorEvent) {
				TemperatureSensorEvent event = (TemperatureSensorEvent) msg;
				System.out.println("Decisor recebeu: " + event);
				double temp = event.getTemperature();
				double targetTemp;
				if (temp < 18.0) {
					targetTemp = 22.0; // Aquecimento
				} else if (temp > 25.0) {
					targetTemp = 20.0; // Arrefecimento
				} else {
					targetTemp = -1.0; // Desligado (temperatura confortável)
				}
				order = new AreaTemperatureOrderEvent(UUID.randomUUID().toString(), area, targetTemp);
			}

			if (order != null) {
				synchronized (out) {
					out.writeObject(order);
					out.flush();
				}
				System.out.println("Decisor enviou ordem: " + order);
			}
			ClientAcknowledgements.acknowledge(out, consumedEvent, clientId);
		}
	}
}