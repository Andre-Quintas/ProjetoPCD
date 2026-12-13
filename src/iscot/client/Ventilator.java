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

import iscot.client.gui.LightIcon;
import iscot.client.gui.VentilatorIcon;
import iscot.enums.Areas;
import iscot.enums.Type;
import iscot.events.AreaVentilationOrderEvent;
import iscot.events.Event;
import iscot.events.RegistrationEvent;


public class Ventilator {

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
			System.out.println("Ventilador registado com ID: " + clientId);
			
			
			JFrame janela = new JFrame("Ventilador em "+area);
			janela.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

			// Criar os componentes gráficos
			JPanel painel=new JPanel();
			painel.setLayout(new BorderLayout());
			VentilatorIcon ventilator = new VentilatorIcon();

			JButton btnToggle = new JButton("Ligar / Desligar");

			btnToggle.addActionListener(e -> {
				boolean isVentilatorON = ventilator.isLigado();

				AreaVentilationOrderEvent event = new AreaVentilationOrderEvent(null, area, !isVentilatorON);
				System.out.println(event);
            });

			painel.add(ventilator,BorderLayout.CENTER);
			painel.add(btnToggle, BorderLayout.SOUTH);

			janela.setContentPane(painel);
			janela.setLocation(600, 400);
			janela.setMinimumSize(janela.getSize());
			janela.pack();
			janela.setVisible(true);
			

			// TODO: receive and handle messages from server
			while (true) {
			    Object msg = in.readObject();
			    if (!(msg instanceof Event)) {
                    throw new IOException("Unexpected message from server: " + msg);
			    }
			    Event event = (Event) msg;
			    if (msg instanceof AreaVentilationOrderEvent) {
			        AreaVentilationOrderEvent order = (AreaVentilationOrderEvent) msg;
			        if (order.getArea() == area) {
			            // Atualiza o estado gráfico na thread da GUI
			            ClientAcknowledgements.acknowledgeAfterUiUpdate(out, event, clientId,
                            () -> ventilator.setAtivo(order.isTurnOn()));
			            continue;
			        }
			    }
			    ClientAcknowledgements.acknowledge(out, event, clientId);
			}
			
			// TODO: for first phase: create an appropriate event hardcoded locally and change the GUI accordingly

		}
	}
}
