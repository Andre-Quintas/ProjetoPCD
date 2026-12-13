package iscot.server;

public class ModifiedCountDownLatch {

	private int count;
	
	//Número de clientes por processar o evento
	public ModifiedCountDownLatch(int count) {
		this.count = count;
	}
	
	public synchronized void countdown() {
		if (count > 0) {
			count--;
			if (count == 0) {
				notifyAll();
			}
		}
	}
	
	//Fica a espera para remover o evento
	public synchronized void await(int waitPeriod) throws InterruptedException {
		if (count <= 0) {
			return;
		}
		long deadline = System.currentTimeMillis() + waitPeriod;
		long remaining = waitPeriod;
		while (count > 0 && remaining > 0) {
			wait(remaining);
			remaining = deadline - System.currentTimeMillis();
		}	
	}

}
