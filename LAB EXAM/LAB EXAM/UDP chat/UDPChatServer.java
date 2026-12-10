import java.net.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

public class UDPChatServer {
    static final int PORT = 3333;
    static int nextId = 1;
    static DatagramSocket socket;
    static final ConcurrentHashMap<InetSocketAddress, ClientWorker>
        clients = new ConcurrentHashMap<>();

    // Send datagram
    static synchronized void send(String message,
            InetSocketAddress address) throws IOException {
        byte[] data = message.getBytes(StandardCharsets.UTF_8);
        socket.send(new DatagramPacket(data, data.length, address));
    }

    // Register new client
    static void registerClient(InetSocketAddress address)
            throws IOException {
        ClientWorker worker = clients.get(address);
        if (worker == null) {
            worker = new ClientWorker(nextId++, address);
            send("WELCOME|" + worker.id, address);
            clients.put(address, worker);
            new Thread(worker).start();
            System.out.println("[CLIENT " + worker.id +
                " REGISTERED] " + address);
            System.out.println("[THREAD CREATED] Client " + worker.id);
        } else {
            send("WELCOME|" + worker.id, address);
        }
    }

    // Separate thread for each client
    static class ClientWorker implements Runnable {
        int id;
        InetSocketAddress address;
        BlockingQueue<String> inbox = new LinkedBlockingQueue<>();

        ClientWorker(int id, InetSocketAddress address) {
            this.id = id;
            this.address = address;
        }

        public void run() {
            try {
                while (true) {
                    String data = inbox.take();
                    if (data.equals("QUIT")) {
                        System.out.println("[CLIENT " + id + " LEFT]");
                        break;
                    }
                    if (data.startsWith("MSG|")) {
                        String message = data.substring(4);
                        System.out.println("[DATA RECEIVED] Client " +
                            id + ": " + message);
                        broadcast(message);
                    }
                }
            } catch (Exception e) {
                System.out.println("[ERROR] " + e.getMessage());
            } finally {
                clients.remove(address, this);
                System.out.println("[THREAD ENDED] Client " + id);
            }
        }

        // Forward message to other clients
        void broadcast(String message) throws IOException {
            int count = 0;
            for (ClientWorker other : clients.values()) {
                if (other != this) {
                    send("CHAT|" + id + "|" + message, other.address);
                    count++;
                }
            }
            System.out.println("[BROADCAST] Sent to " + count + " client(s)");
        }
    }

    public static void main(String[] args) throws Exception {
        socket = new DatagramSocket(PORT);
        System.out.println("===== UDP MULTITHREADED CHAT SERVER =====");
        System.out.println("[SOCKET CREATED]");
        System.out.println("Server Port: " + PORT);
        System.out.println("UDP is connectionless.");
        System.out.println("[LISTENING] Waiting for datagrams...\n");

        while (true) {
            byte[] buffer = new byte[2048];
            DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
            socket.receive(packet);
            InetSocketAddress address = new InetSocketAddress(
                packet.getAddress(), packet.getPort());
            String data = new String(packet.getData(), 0,
                packet.getLength(), StandardCharsets.UTF_8);
            if (data.equals("JOIN")) {
                registerClient(address);
            } else {
                ClientWorker worker = clients.get(address);
                if (worker != null)
                    worker.inbox.offer(data);
                else
                    send("ERROR|Register first", address);
            }
        }
    }
}
