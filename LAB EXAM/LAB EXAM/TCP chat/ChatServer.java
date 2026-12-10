
import java.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

public class ChatServer {

    // Output streams of all connected clients (used for broadcasting)
    static List<DataOutputStream> clients =
            new CopyOnWriteArrayList<>();

    static AtomicInteger nextId = new AtomicInteger(1);

    public static void main(String[] args) throws Exception {

        int port = args.length > 0 ? Integer.parseInt(args[0]) : 3333;

        // Berkeley primitives: socket() + bind() + listen()
        // Binding to 0.0.0.0 accepts connections from both wired
        // (Ethernet) and wireless (Wi-Fi) interfaces
        ServerSocket ss = new ServerSocket(
                port, 50, InetAddress.getByName("0.0.0.0"));

        System.out.println("TCP Multithreaded Chat Server Started");
        System.out.println("Server Port: " + ss.getLocalPort());

        System.out.println("\nWaiting for clients...");

        while (true) {
            // Berkeley primitive: accept()
            Socket s = ss.accept();
            int id = nextId.getAndIncrement();
            new Thread(() -> handleClient(s, id)).start();
        }
    }

    // Send a text notice (join/leave) to every other client
    static void broadcastInfo(DataOutputStream from, String text) {

        for (DataOutputStream o : clients) {
            if (o != from) {
                try {
                    synchronized (o) {
                        o.writeUTF("INFO");
                        o.writeUTF(text);
                        o.flush();
                    }
                } catch (IOException ignored) {}
            }
        }
    }

    // Send a chat message to every other client; returns how many got it
    static int broadcastChat(DataOutputStream from, int id,
                             int msgId, String message) {

        int delivered = 0;

        for (DataOutputStream o : clients) {
            if (o != from) {
                try {
                    synchronized (o) {
                        o.writeUTF("CHAT");
                        o.writeInt(id);
                        o.writeInt(msgId);
                        o.writeUTF(message);
                        o.flush();
                    }
                    delivered++;
                } catch (IOException ignored) {}
            }
        }

        return delivered;
    }

    static void handleClient(Socket s, int id) {

        int port = s.getPort();
        DataOutputStream out = null;

        try {
            System.out.println("\n[Client " + id + "] ----- TCP THREE-WAY HANDSHAKE -----");
            System.out.println("[Client " + id + "] SYN received from client");
            System.out.println("[Client " + id + "] SYN + ACK sent to client");
            System.out.println("[Client " + id + "] ACK received from client");
            System.out.println("[Client " + id + "] TCP Connection Established");

            System.out.println("\n[Client " + id + "] ----- CONNECTION DETAILS -----");
            System.out.println("[Client " + id + "] " + "Server IP: " +
                    s.getLocalAddress().getHostAddress());
            System.out.println("[Client " + id + "] " + "Server Port: " + s.getLocalPort());
            System.out.println("[Client " + id + "] " + "Client IP: " +
                    s.getInetAddress().getHostAddress());
            System.out.println("[Client " + id + "] " + "Client Port: " + port);

            DataInputStream in =
                    new DataInputStream(s.getInputStream());
            out = new DataOutputStream(s.getOutputStream());

            clients.add(out);

            // Tell the client its number
            synchronized (out) {
                out.writeUTF("WELCOME");
                out.writeInt(id);
                out.flush();
            }

            System.out.println("[Client " + id + "] Connected");
            System.out.println("[Client " + id + "] " + "Total clients: " + clients.size());

            broadcastInfo(out, "Client " + id + " joined the chat");

            while (true) {

                // Berkeley primitive: recv()
                String command = in.readUTF();

                if (command.equals("MSG")) {

                    int msgId = in.readInt();
                    String message = in.readUTF();

                    System.out.println("[Client " + id +
                            "] [DATA RECEIVED #" + msgId + "] " + message);

                    // ACK back to the sender
                    synchronized (out) {
                        out.writeUTF("ACK");
                        out.writeInt(msgId);
                        out.flush();
                    }

                    System.out.println("[Client " + id +
                            "] [APP ACK SENT] Message #" + msgId);

                    // Berkeley primitive: send() to every other client
                    int delivered = broadcastChat(out, id, msgId, message);

                    System.out.println("[Client " + id +
                            "] [BROADCAST] Sent to " + delivered +
                            " other client(s)");

                } else if (command.equals("ACK_CHAT")) {

                    int fromId = in.readInt();
                    int msgId = in.readInt();

                    System.out.println("[Client " + id +
                            "] [APP ACK RECEIVED] Chat from Client " +
                            fromId + ", message #" + msgId);

                } else if (command.equals("QUIT")) {

                    break;

                } else {
                    throw new IOException("Invalid command: " + command);
                }
            }

        } catch (IOException e) {
            System.out.println("Client " + id + " disconnected");
        } finally {

            if (out != null) {
                clients.remove(out);
                broadcastInfo(out, "Client " + id + " left the chat");
            }

            try {
                // Berkeley primitive: close()
                s.close();
            } catch (IOException ignored) {}

            System.out.println("TCP Connection Closed: Client " + id);
        }
    }
}
