
import java.net.*;
import java.util.Scanner;
import java.nio.charset.StandardCharsets;

public class SenderARQ {

    static final int PORT = 3333;
    static final int TIMEOUT = 10000;
    static final int MAX_ATTEMPTS = 10;

    // Display protocol information
    static void displayInfo() {
        System.out.println("===== ONE-BIT ARQ SENDER =====");
        System.out.println("Frame Size: 7 bytes");
        System.out.println("Window Size: 1");
        System.out.println("Sequence Number Size: 1 bit (logical)");
        System.out.println("Sequence Numbers: 0 and 1");
        System.out.println("Initial Sequence Number: 0");
        System.out.println("Timeout: " + TIMEOUT + " ms");
    }
// system.out.println(inital sequence number :0)
    // Ask user to send next frame
    static boolean askToSend(Scanner sc, int seq) {
        while (true) {
            System.out.print("\nSend Frame " + seq + "? (y/n): ");
            String choice = sc.nextLine().trim();

            if (choice.equalsIgnoreCase("y"))
                return true;

            if (choice.equalsIgnoreCase("n"))
                return false;

            System.out.println("Enter y or n.");
        }
    }

    // Send frame
    static void sendFrame(DatagramSocket socket,
                          int seq) throws Exception {

        byte[] data = ("Frame:" + seq)
                .getBytes(StandardCharsets.UTF_8);

        DatagramPacket packet = new DatagramPacket(
                data, data.length,
                socket.getInetAddress(), PORT);

        socket.send(packet);

        System.out.println("Frame Sent: " + seq);
        System.out.println("Sequence Number: " + seq);
    }

    // Receive acknowledgment
    static boolean receiveACK(DatagramSocket socket,
                              int seq) throws Exception {

        socket.setSoTimeout(TIMEOUT);

        try {
            byte[] buffer = new byte[256];

            DatagramPacket packet =
                    new DatagramPacket(buffer, buffer.length);

            System.out.println("Waiting for ACK " + seq);

            socket.receive(packet);

            String ack = new String(
                    packet.getData(), 0, packet.getLength(),
                    StandardCharsets.UTF_8);

            if (ack.equals("ACK:" + seq)) {
                System.out.println("ACK Received: " + seq);
                return true;
            }

            System.out.println("Unexpected ACK: " + ack);
            return false;

        } catch (SocketTimeoutException e) {

            System.out.println("Timeout for Frame " + seq);
            return false;
        }
    }

    // Transmission and retransmission
    static boolean transmitFrame(DatagramSocket socket,
                                 int seq) throws Exception {

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {

            if (attempt > 1)
                System.out.println("Retransmitting Frame " + seq);

            sendFrame(socket, seq);

            if (receiveACK(socket, seq))
                return true;
        }

        System.out.println("Maximum attempts reached.");
        return false;
    }

    // Main function
    public static void main(String[] args) throws Exception {

        Scanner sc = new Scanner(System.in);
        DatagramSocket socket = new DatagramSocket();

        socket.connect(InetAddress.getByName("localhost"), PORT);

        displayInfo();

        int seq = 0;

        while (askToSend(sc, seq)) {

            if (!transmitFrame(socket, seq))
                break;

            // Change sequence only after receiving ACK
            seq = 1 - seq;

            System.out.println("Next Sequence Number: " + seq);
        }

        socket.close();
        sc.close();

        System.out.println("Sender terminated.");
    }
}
