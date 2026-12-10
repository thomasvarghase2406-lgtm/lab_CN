
import java.net.*;
import java.io.*;
import java.util.Scanner;

public class ChatClient {

    public static void main(String[] args) throws Exception {

        // Usage: java ChatClient [server-ip] [port]
        // Use the server's wired (Ethernet) or wireless (Wi-Fi) IP
        String host = args.length > 0 ? args[0] : "127.0.0.1";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 3333;

        System.out.println("TCP Chat Client Started");
        System.out.println("Connecting to server...");

        System.out.println("\n----- TCP THREE-WAY HANDSHAKE -----");
        System.out.println("SYN sent to server");

        // Berkeley primitives: socket() + connect()
        Socket s = new Socket(host, port);

        System.out.println("SYN + ACK received from server");
        System.out.println("ACK sent to server");
        System.out.println("TCP Connection Established");

        System.out.println("\n----- CONNECTION DETAILS -----");
        System.out.println("Client IP: " +
                s.getLocalAddress().getHostAddress());
        System.out.println("Client Port: " + s.getLocalPort());
        System.out.println("Server IP: " +
                s.getInetAddress().getHostAddress());
        System.out.println("Server Port: " + s.getPort());

        DataInputStream in =
                new DataInputStream(s.getInputStream());
        DataOutputStream out =
                new DataOutputStream(s.getOutputStream());

        Scanner sc = new Scanner(System.in);

        System.out.println("\n----- GROUP CHAT -----");
        System.out.println("Type /quit to disconnect");

        // First message from server: our client number
        if (!in.readUTF().equals("WELCOME")) {
            throw new IOException("Server did not send client ID");
        }

        int clientId = in.readInt();

        System.out.println("You are Client " + clientId);

        // Receiver thread: recv() messages and ACKs from the server
        Thread receiver = new Thread(() -> {
            try {
                while (true) {

                    String command = in.readUTF();

                    // \r moves to line start so output replaces "You: "
                    System.out.print("\r");

                    if (command.equals("ACK")) {

                        int number = in.readInt();

                        System.out.println("[APP ACK RECEIVED] " +
                                "Server received message #" + number);

                    } else if (command.equals("CHAT")) {

                        int fromId = in.readInt();
                        int number = in.readInt();
                        String message = in.readUTF();

                        System.out.println("Client " + fromId +
                                ": " + message);

                        synchronized (out) {
                            out.writeUTF("ACK_CHAT");
                            out.writeInt(fromId);
                            out.writeInt(number);
                            out.flush();
                        }

                        System.out.println("[APP ACK SENT] " +
                                "Message #" + number +
                                " received from Client " + fromId);

                    } else if (command.equals("INFO")) {

                        System.out.println(in.readUTF());
                    }

                    System.out.print("You: ");
                }
            } catch (IOException e) {
                if (!s.isClosed())
                    System.out.println("\nServer closed the connection");
            }
        });

        receiver.setDaemon(true);
        receiver.start();

        // Main thread: send() what the user types
        int messageId = 1;

        while (true) {

            System.out.print("You: ");

            if (!sc.hasNextLine())
                break;

            String message = sc.nextLine();

            if (message.isEmpty())
                continue;

            synchronized (out) {

                if (message.equalsIgnoreCase("/quit")) {
                    out.writeUTF("QUIT");
                    out.flush();
                    break;
                }

                out.writeUTF("MSG");
                out.writeInt(messageId);
                out.writeUTF(message);
                out.flush();
            }

            System.out.println("[DATA SENT #" + messageId + "] " + message);

            messageId++;
        }

        // Berkeley primitive: close()
        s.close();
        sc.close();

        System.out.println("\nTCP Connection Closed");
    }
}
