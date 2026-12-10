
import java.net.*;
import java.util.Scanner;
import java.util.Random;
import java.nio.charset.StandardCharsets;

public class ReceiverARQ {

    static final int PORT = 3333;
    static Random random = new Random();

    // Display protocol information
    static void displayInfo() {
        System.out.println("===== ONE-BIT ARQ RECEIVER =====");
        System.out.println("Frame Size: 7 bytes");
        System.out.println("Window Size: 1");
        System.out.println("Sequence Number Size: 1 bit (logical)");
        System.out.println("Sequence Numbers: 0 and 1");
        System.out.println("Initial Expected Sequence Number: 0");
    }

    // Select frame loss mode
    static int selectMode(Scanner sc) {

        while (true) {
            System.out.println("\n1. Random Frame Loss (30%)");
            System.out.println("2. Manual Frame Loss (yes/no)");
            System.out.print("Enter mode: ");

            String mode = sc.nextLine().trim();

            if (mode.equals("1"))
                return 1;

            if (mode.equals("2"))
                return 2;

            System.out.println("Invalid mode.");
        }
    }

    // Random frame loss
    static boolean randomFrameLoss() {
        return random.nextInt(10) < 3;
    }

    // Manual frame loss
    static boolean manualFrameLoss(Scanner sc, int seq) {

        while (true) {
            System.out.print("Drop Frame " + seq + "? (yes/no): ");

            String choice = sc.nextLine().trim();

            if (choice.equalsIgnoreCase("yes"))
                return true;

            if (choice.equalsIgnoreCase("no"))
                return false;

            System.out.println("Enter yes or no.");
        }
    }

    // Decide whether to drop frame
    static boolean shouldDropFrame(int mode,
                                   Scanner sc, int seq) {

        if (mode == 1)
            return randomFrameLoss();

        return manualFrameLoss(sc, seq);
    }

    // Receive frame
    static DatagramPacket receiveFrame(DatagramSocket socket)
                                       throws Exception {

        byte[] buffer = new byte[1024];

        DatagramPacket packet =
                new DatagramPacket(buffer, buffer.length);

        socket.receive(packet);

        return packet;
    }

    // Extract sequence number
    static int getSequenceNumber(DatagramPacket packet) {

        String frame = new String(
                packet.getData(), 0, packet.getLength(),
                StandardCharsets.UTF_8);

        if (frame.equals("Frame:0"))
            return 0;

        if (frame.equals("Frame:1"))
            return 1;

        return -1;
    }

    // Send acknowledgment
    static void sendACK(DatagramSocket socket,
                        DatagramPacket packet,
                        int seq) throws Exception {

        byte[] data = ("ACK:" + seq)
                .getBytes(StandardCharsets.UTF_8);

        DatagramPacket ack = new DatagramPacket(
                data, data.length,
                packet.getAddress(), packet.getPort());

        socket.send(ack);

        System.out.println("ACK Sent: " + seq);
    }

    // Main function
    public static void main(String[] args) throws Exception {

        Scanner sc = new Scanner(System.in);
        DatagramSocket socket = new DatagramSocket(PORT);

        displayInfo();

        int mode = selectMode(sc);
        int expectedSeq = 0;

        System.out.println("\nWaiting for frames...");

        while (true) {

            DatagramPacket packet = receiveFrame(socket);

            int seq = getSequenceNumber(packet);

            if (seq == -1)
                continue;

            System.out.println("\nFrame Received: " + seq);
            System.out.println("Sequence Number: " + seq);
            System.out.println("Expected Sequence Number: "
                    + expectedSeq);

            // Frame loss
            if (shouldDropFrame(mode, sc, seq)) {

                System.out.println("Frame " + seq + " Lost");
                System.out.println("No ACK Sent");
                continue;
            }

            // Duplicate frame detection
            if (seq != expectedSeq) {

                System.out.println("Duplicate Frame " + seq);
                System.out.println("Frame Discarded");

                sendACK(socket, packet, seq);
                continue;
            }

            // Accept frame
            System.out.println("Frame " + seq + " Accepted");

            sendACK(socket, packet, seq);

            expectedSeq = 1 - expectedSeq;

            System.out.println("Next Expected Sequence Number: "
                    + expectedSeq);
        }
    }
}
