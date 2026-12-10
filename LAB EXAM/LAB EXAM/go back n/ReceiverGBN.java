import java.net.*;
import java.util.Random;
import java.util.Scanner;

public class ReceiverGBN {
    static final int PORT = 3333;
    static final Random rand = new Random();

    static boolean randomFrameLoss() {
        return rand.nextInt(10) < 3;
    }

    static boolean manualFrameLoss(Scanner sc, int seq) {
        while (true) {
            System.out.print("Drop Frame with Seq=" + seq + "? (Y/N): ");
            String choice = sc.next();
            if (choice.equalsIgnoreCase("Y")) return true;
            if (choice.equalsIgnoreCase("N")) return false;
            System.out.println("Enter Y or N.");
        }
    }

    static boolean shouldDropFrame(int mode, Scanner sc, int seq) {
        return mode == 1 ? randomFrameLoss() : manualFrameLoss(sc, seq);
    }

    static void sendACK(DatagramSocket socket, DatagramPacket packet,
                        int ack, boolean repeated) throws Exception {
        byte[] data = ("ACK:" + ack).getBytes();
        socket.send(new DatagramPacket(data, data.length,
                    packet.getAddress(), packet.getPort()));
        System.out.println((repeated ? "[RESENT CUMULATIVE ACK] " :
                "[CUMULATIVE ACK SENT] ") + "ACK:" + ack);
    }

    public static void main(String[] args) throws Exception {
        try (Scanner sc = new Scanner(System.in);
             DatagramSocket socket = new DatagramSocket(PORT)) {
            System.out.println("===== GO-BACK-N ARQ RECEIVER =====");
            System.out.println("[SOCKET CREATED]");
            System.out.println("[LISTENING] Port " + PORT);
            System.out.println("[RECEIVER WINDOW SIZE] 1");
            System.out.println("[INITIAL EXPECTED SEQ] 0");
            System.out.println("\n1. Random Frame Loss (30%)");
            System.out.println("2. Manual Frame Loss (Y/N)");
            System.out.print("Enter mode: ");
            int mode = sc.nextInt();
            if (mode != 1 && mode != 2) return;
            int expectedSeq = 0, modulus = 0;
            long accepted = 0;
            SocketAddress peer = null;
            System.out.println("\nWaiting for frames...");

            while (true) {
                byte[] data = new byte[1024];
                DatagramPacket packet = new DatagramPacket(data, data.length);
                socket.receive(packet);
                String[] parts = new String(data, 0, packet.getLength()).split(":");
                if (parts.length != 3 || !parts[0].equals("Frame")) continue;
                int seq, frameModulus;
                try {
                    seq = Integer.parseInt(parts[1]);
                    frameModulus = Integer.parseInt(parts[2]);
                } catch (NumberFormatException e) {
                    continue;
                }
                if (frameModulus < 2 || frameModulus > (1 << 30) ||
                        (frameModulus & (frameModulus - 1)) != 0 ||
                        seq < 0 || seq >= frameModulus) continue;
                if (modulus == 0) {
                    modulus = frameModulus;
                    peer = packet.getSocketAddress();
                    System.out.println("[SEQUENCE NUMBER BITS] " + Integer.numberOfTrailingZeros(modulus));
                    System.out.println("[SEQUENCE RANGE] 0 to " + (modulus - 1));
                    System.out.println("[SENDER WINDOW SIZE] " + (modulus - 1));
                }
                if (modulus != frameModulus || !peer.equals(packet.getSocketAddress())) continue;
                System.out.println("\n[FRAME ARRIVED] Seq=" + seq);
                System.out.println("[SENDER] " + packet.getAddress().getHostAddress() + ":" + packet.getPort());
                System.out.println("[EXPECTED SEQ] " + expectedSeq);

                if (shouldDropFrame(mode, sc, seq)) {
                    System.out.println("[SIMULATED FRAME LOSS] Seq=" + seq);
                    System.out.println("[NO ACK SENT] Frame dropped");
                    continue;
                }
                if (seq == expectedSeq) {
                    System.out.println("[FRAME ACCEPTED] Frame " + accepted + " | Seq=" + seq);
                    sendACK(socket, packet, seq, false);
                    accepted++;
                    expectedSeq = (expectedSeq + 1) % modulus;
                    System.out.println("[NEXT EXPECTED SEQ] " + expectedSeq);
                } else {
                    System.out.println("[OUT OF ORDER / DUPLICATE] Seq=" + seq);
                    System.out.println("[FRAME DISCARDED]");
                    if (accepted > 0) {
                        int lastACK = (expectedSeq + modulus - 1) % modulus;
                        sendACK(socket, packet, lastACK, true);
                    } else {
                        System.out.println("[NO ACK SENT] No frame accepted yet");
                    }
                }
            }
        }
    }
}
