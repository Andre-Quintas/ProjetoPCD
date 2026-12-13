package iscot.client;

import java.awt.BorderLayout;
import java.io.IOException;
import java.net.Socket;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.UUID;

import javax.swing.JFrame;
import javax.swing.JPanel;
import iscot.client.gui.LightIcon;
import iscot.client.gui.SensorControl;
import iscot.enums.Areas;
import iscot.enums.Type;
import iscot.events.AreaIrrigationOrderEvent;
import iscot.events.GroundMoistureSensorEvent;
import iscot.events.RegistrationEvent;

public class GroundMoistureSensor {

	/**
	 * 
	 * @param server address and port
	 * @param roomName: string
	 * @throws IOException 
	 * @throws UnknownHostException 
	 * @throws NumberFormatException 
	 * @throws InterruptedException 
	 */
	public static void main(String[] args) throws NumberFormatException, InterruptedException, IOException, ClassNotFoundException {
		if(args.length!=3) {
			System.err.println("Invalid arguments!");
		}
		else {
			// TODO connect to the server
			
			// Ler argumentos e ligar ao servidor
			String host = args[0];
			int port = Integer.parseInt(args[1]);

			Socket socket = new Socket(host, port);
			ObjectOutputStream out = new ObjectOutputStream(socket.getOutputStream());
			out.flush();
			ObjectInputStream in = new ObjectInputStream(socket.getInputStream());
			
			// TODO register with the server
			Areas area=Areas.valueOf(args[2]);
			
			RegistrationEvent regRequest = new RegistrationEvent(null, area, Type.SENSOR);
			out.writeObject(regRequest);
			out.flush();

			RegistrationEvent regResponse = (RegistrationEvent) in.readObject();
			String clientId = regResponse.getEventId();
			System.out.println("Registado no servidor com ID: " + clientId);
			

			JFrame janela = new JFrame("Humidade do Solo em "+area);
			janela.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

			
			// Criar os componentes gráficos
			JPanel painel=new JPanel();
			painel.setLayout(new BorderLayout());
			SensorControl sensorControl= new SensorControl( "☀", "Humidade do Solo - "+area, "%",
				    0, 100, 1, 50,
				    valor -> {
				    	// TODO handle change in sensor
				    	System.out.println("Mudou para:"+valor);
				    	
                        GroundMoistureSensorEvent event = new GroundMoistureSensorEvent(
                                UUID.randomUUID().toString(), area, valor);
				    	try {
				    		out.writeObject(event);
							out.flush();
							System.out.println("Enviado: " + event);
				    	}
				    	catch (IOException ex) {
				    		System.err.println("Erro ao enviar evento: " + ex.getMessage());
				    	}
				    });
			painel.add(sensorControl,BorderLayout.CENTER);
			janela.setContentPane(painel);
			janela.setLocation(600, 400);
			janela.setMinimumSize(janela.getSize());
			janela.pack();
			janela.setVisible(true);
			
		}
	}

}
