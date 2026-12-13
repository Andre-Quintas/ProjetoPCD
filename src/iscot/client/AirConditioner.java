package iscot.client;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.net.UnknownHostException;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JPanel;

import iscot.client.gui.ACIcon;
import iscot.enums.AirConditioningMode;
import iscot.enums.Areas;
import iscot.enums.Type;
import iscot.events.AreaTemperatureOrderEvent;
import iscot.events.Event;
import iscot.events.RegistrationEvent;


public class AirConditioner {

	/**
	 * 
	 * @param server address and port
	 * @param roomName: string
	 * @throws IOException 
	 * @throws UnknownHostException 
	 * @throws NumberFormatException 
	 * @throws InterruptedException 
	 * @throws ClassNotFoundException 
	 */
	public static void main(String[] args) throws NumberFormatException, UnknownHostException, IOException, InterruptedException, ClassNotFoundException {
		if(args.length!=3) {
			System.err.println("Invalid arguments!");
		}
		else {
			// TODO connect to server
			
			// Ler argumentos e ligar ao servidor
			String host = args[0];
			int port = Integer.parseInt(args[1]);

			Socket socket = new Socket(host, port);
			ObjectOutputStream out = new ObjectOutputStream(socket.getOutputStream());
			out.flush();
			ObjectInputStream in = new ObjectInputStream(socket.getInputStream());
			
			// TODO register with the server
			Areas area=Areas.valueOf(args[2]);
			
			RegistrationEvent regRequest = new RegistrationEvent(null, area, Type.ACTUATOR);
			out.writeObject(regRequest);
			out.flush();

			RegistrationEvent regResponse = (RegistrationEvent) in.readObject();
			String clientId = regResponse.getEventId();
			System.out.println("AC registado com ID: " + clientId);
			
			
			JFrame janela = new JFrame("Ar Condicionado em "+area);
			janela.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

			// Criar os componentes gráficos
			JPanel painel=new JPanel();
			painel.setLayout(new BorderLayout());
			ACIcon ac = new ACIcon();

			painel.add(ac,BorderLayout.CENTER);

			janela.setContentPane(painel);
			janela.setSize(180, 180);
			janela.setLocation(600, 400);
			janela.setVisible(true);
			

			// TODO: receive and handle messages from server
			while (true) {
			    Object msg = in.readObject();
			    if (!(msg instanceof Event)) {
                    throw new IOException("Unexpected message from server: " + msg);
			    }
			    Event event = (Event) msg;
			    if (msg instanceof AreaTemperatureOrderEvent) {
			        AreaTemperatureOrderEvent order = (AreaTemperatureOrderEvent) msg;
			        if (order.getArea() == area) {
			            // Atualiza o estado gráfico na thread da GUI
			        	System.out.println("Ordem recebida: " + order);
			        	double temp = order.getTemperature();
			            ClientAcknowledgements.acknowledgeAfterUiUpdate(out, event, clientId, () -> {
			            	if (temp < 16 || temp > 30) {
								ac.setModo(AirConditioningMode.Desligado);
							} else {
								ac.setTemperatura(temp);
								ac.setModo(temp <= 21 ? AirConditioningMode.Frio : AirConditioningMode.Aquecimento);
							}
			            });
			            continue;
			        }
			    }
			    ClientAcknowledgements.acknowledge(out, event, clientId);
			}
			
			// TODO: for first phase: create an appropriate event hardcoded locally and change the GUI accordingly

		}
	}
}
