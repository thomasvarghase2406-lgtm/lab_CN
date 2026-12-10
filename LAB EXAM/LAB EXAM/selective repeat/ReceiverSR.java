import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.Scanner;

public class ReceiverSR {
    static final int PORT = 3333;
    static final Random random = new Random();

    static boolean randomFrameLoss() {
        return random.nextInt(10) < 3;
    }

    static boolean manualFrameLoss(Scanner sc, int frame, int seq) {
        while (true) {
            System.out.print("Drop Frame " + frame + " (Seq=" + seq + ")? (Y/N): ");
            String choice = sc.next();
            if (choice.equalsIgnoreCase("y")) return true;
            if (choice.equalsIgnoreCase("n")) return false;
            System.out.println("Enter Y or N.");
        }
    }

    static boolean shouldDropFrame(int mode, Scanner sc, int frame, int seq) {
        return mode == 1 ? randomFrameLoss() : manualFrameLoss(sc, frame, seq);
    }

    static void reply(DatagramSocket socket, DatagramPacket packet,
                      String text) throws Exception {
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        socket.send(new DatagramPacket(data, data.length,
                    packet.getAddress(), packet.getPort()));
    }

    static void sendACK(DatagramSocket socket, DatagramPacket packet,
                        int seq, int frame, boolean duplicate) throws Exception {
        reply(socket, packet, "ACK:" + seq);
        System.out.println((duplicate ? "[ACK RESENT]" : "[INDIVIDUAL ACK SENT]")
                + " ACK:" + seq + " | Frame " + frame);
    }

    public static void main(String[] args) throws Exception {
        System.out.println("===== SELECTIVE REPEAT ARQ RECEIVER =====");
        try (Scanner sc = new Scanner(System.in);
             DatagramSocket socket = new DatagramSocket(PORT)) {
            System.out.println("[SOCKET CREATED]");
            System.out.println("[LISTENING] Port " + PORT);
            System.out.println("1. Random Frame Loss (30%)");
            System.out.println("2. Manual Frame Loss (Y/N)");
            System.out.print("Enter mode: ");
            int mode = sc.nextInt();
            if (mode != 1 && mode != 2) {
                System.out.println("Invalid mode.");
                return;
            }
            System.out.println("Waiting for sender...");

            InetAddress senderIP = null;
            int senderPort = -1;
            int expected = 0, total = 0, space = 0, window = 0;
            boolean[] received = new boolean[0];

            while (true) {
                byte[] data = new byte[256];
                DatagramPacket packet = new DatagramPacket(data, data.length);
                socket.receive(packet);
                String text = new String(data, 0, packet.getLength(),
                                         StandardCharsets.UTF_8);
                boolean sameSender = packet.getAddress().equals(senderIP)
                        && packet.getPort() == senderPort;

                if (text.startsWith("START|")) {
                    String[] parts = text.split("\\|");
                    if (parts.length != 3) continue;
                    int r, count;
                    try {
                        r = Integer.parseInt(parts[1]);
                        count = Integer.parseInt(parts[2]);
                    } catch (NumberFormatException e) {
                        continue;
                    }
                    if (r < 1 || r > 6 || count < 1 || count > 1000) continue;

                    if (sameSender) {
                        reply(socket, packet, "READY|" + window);
                        continue;
                    }
                    if (senderIP != null) continue;

                    senderIP = packet.getAddress();
                    senderPort = packet.getPort();
                    space = 1 << r;
                    window = space / 2;
                    total = count;
                    expected = 0;
                    received = new boolean[total];

                    System.out.println("\n[SENDER] " + senderIP.getHostAddress()
                            + ":" + senderPort);
                    System.out.println("[SEQUENCE NUMBER BITS] " + r);
                    System.out.println("[SEQUENCE RANGE] 0 to " + (space - 1));
                    System.out.println("[SENDER WINDOW SIZE] " + window);
                    System.out.println("[RECEIVER WINDOW SIZE] " + window);
                    System.out.println("[TOTAL FRAMES] " + total);
                    reply(socket, packet, "READY|" + window);
                    continue;
                }

                if (!sameSender) continue;
                if (text.equals("END")) {
                    if (expected == total) {
                        System.out.println("\n[COMPLETE] " + expected + "/" + total
                                + " frames delivered to application");
                        break;
                    }
                    continue;
                }
                if (!text.startsWith("Frame:")) continue;

                int seq;
                try {
                    seq = Integer.parseInt(text.substring(6));
                } catch (NumberFormatException e) {
                    continue;
                }
                if (seq < 0 || seq >= space) continue;

                int offset = Math.floorMod(seq - expected % space, space);
                int frame = expected + offset;

                // Sequence numbers in the previous window identify duplicates.
                if (offset >= window) {
                    int oldFrame = frame - space;
                    if (oldFrame >= 0 && oldFrame < expected) {
                        System.out.println("\n[DUPLICATE FRAME] Frame " + oldFrame
                                + " | Seq=" + seq);
                        sendACK(socket, packet, seq, oldFrame, true);
                    } else {
                        System.out.println("[OUTSIDE WINDOW] Seq=" + seq + " discarded");
                    }
                    continue;
                }
                if (frame >= total) {
                    System.out.println("[OUTSIDE WINDOW] Seq=" + seq + " discarded");
                    continue;
                }

                System.out.println("\n[FRAME ARRIVED] Frame " + frame + " | Seq=" + seq);
                System.out.println("[EXPECTED FRAME] " + expected
                        + " | Seq=" + expected % space);

                if (received[frame]) {
                    System.out.println("[DUPLICATE FRAME] Already buffered");
                    sendACK(socket, packet, seq, frame, true);
                    continue;
                }

                if (shouldDropFrame(mode, sc, frame, seq)) {
                    System.out.println("[SIMULATED FRAME LOSS] Frame " + frame);
                    System.out.println("[NO ACK SENT] Frame dropped");
                    continue;
                }

                received[frame] = true;
                if (frame == expected)
                    System.out.println("[FRAME ACCEPTED] Frame " + frame);
                else
                    System.out.println("[OUT OF ORDER - BUFFERED] Frame " + frame);

                sendACK(socket, packet, seq, frame, false);

                int oldExpected = expected;
                while (expected < total && received[expected]) {
                    System.out.println("[DELIVERED TO APPLICATION] Frame " + expected
                            + " | Seq=" + expected % space);
                    expected++;
                }
                if (expected != oldExpected)
                    System.out.println("[RECEIVER WINDOW SLID] Base = " + expected
                            + " | Seq=" + expected % space);
                else
                    System.out.println("[RECEIVER WINDOW UNCHANGED] Waiting for Frame "
                            + expected);
            }
        }
        System.out.println("[SOCKET CLOSED]");
    }
}
