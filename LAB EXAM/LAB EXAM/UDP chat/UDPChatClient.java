import java.net.*;
import java.io.IOException;
import java.util.Scanner;
import java.nio.charset.StandardCharsets;

public class UDPChatClient {
    static final int PORT = 3333;

    // Send datagram
    static void send(DatagramSocket socket, String message)
            throws IOException {
        byte[] data = message.getBytes(StandardCharsets.UTF_8);
        socket.send(new DatagramPacket(data, data.length));
    }

    // Receive datagram
    static String receive(DatagramSocket socket) throws IOException {
        byte[] buffer = new byte[2048];
        DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
        socket.receive(packet);
        return new String(packet.getData(), 0, packet.getLength(),
            StandardCharsets.UTF_8);
    }

    // Display socket details
    static void displayInfo(DatagramSocket socket) {
        System.out.println("===== UDP GROUP CHAT CLIENT =====");
        System.out.println("[SOCKET CREATED]");
        System.out.println("Client IP: " + socket.getLocalAddress().getHostAddress());
        System.out.println("Client Port: " + socket.getLocalPort());
        System.out.println("Server IP: " + socket.getInetAddress().getHostAddress());
        System.out.println("Server Port: " + PORT);
    }

    // Register with server
    static void register(DatagramSocket socket) throws IOException {
        socket.setSoTimeout(4000);
        send(socket, "JOIN");
        System.out.println("[JOIN SENT]");
        String response = receive(socket);
        socket.setSoTimeout(0);
        if (!response.startsWith("WELCOME|"))
            throw new IOException("Registration failed");
        System.out.println("[REGISTERED] Client " + response.substring(8));
    }

    // Receive messages continuously
    static void receiveMessages(DatagramSocket socket) {
        try {
            while (!socket.isClosed()) {
                String data = receive(socket);
                if (data.startsWith("CHAT|")) {
                    String[] parts = data.split("\\|", 3);
                    if (parts.length == 3)
                        System.out.println("[CLIENT " + parts[1] + "] " + parts[2]);
                } else if (data.startsWith("ERROR|")) {
                    System.out.println("[ERROR] " + data.substring(6));
                }
            }
        } catch (IOException e) {
            if (!socket.isClosed())
                System.out.println("[ERROR] " + e.getMessage());
        }
    }

    public static void main(String[] args) throws Exception {
        String host = args.length > 0 ? args[0] : "127.0.0.1";
        Scanner scanner = new Scanner(System.in);
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.connect(InetAddress.getByName(host), PORT);
            displayInfo(socket);
            register(socket);
            Thread receiver = new Thread(() -> receiveMessages(socket));
            receiver.start();
            System.out.println("\nType messages to chat.");
            System.out.println("Type /quit to exit.\n");
            while (scanner.hasNextLine()) {
                String message = scanner.nextLine();
                if (message.equalsIgnoreCase("/quit"))
                    break;
                if (message.trim().isEmpty())
                    continue;
                String data = "MSG|" + message;
                if (data.getBytes(StandardCharsets.UTF_8).length > 1200) {
                    System.out.println("Message too long.");
                    continue;
                }
                send(socket, data);
                System.out.println("[DATA SENT] " + message);
            }
            send(socket, "QUIT");
            System.out.println("[LEAVE SENT]");
            socket.close();
            receiver.join();
            System.out.println("[SOCKET CLOSED]");
        } catch (IOException e) {
            System.out.println("[ERROR] " + e.getMessage());
        }
        scanner.close();
    }
}
