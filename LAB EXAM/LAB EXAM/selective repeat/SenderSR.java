import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

public class SenderSR {
    static final int PORT = 3333;
    static final int TIMEOUT = 10000;
    static final int MAX_ATTEMPTS = 20;

    static void send(DatagramSocket socket, String text) throws Exception {
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        socket.send(new DatagramPacket(data, data.length));
    }

    static String receive(DatagramSocket socket) throws Exception {
        byte[] data = new byte[256];
        DatagramPacket packet = new DatagramPacket(data, data.length);
        socket.receive(packet);
        return new String(data, 0, packet.getLength(), StandardCharsets.UTF_8);
    }

    static boolean configureReceiver(DatagramSocket socket, int bits,
                                     int total, int window) throws Exception {
        socket.setSoTimeout(1000);
        for (int i = 0; i < 5; i++) {
            send(socket, "START|" + bits + "|" + total);
            try {
                if (receive(socket).equals("READY|" + window))
                    return true;
            } catch (SocketTimeoutException e) {
                System.out.println("[RETRY] Receiver not ready");
            }
        }
        return false;
    }

    static void sendFrame(DatagramSocket socket, int frame, int space,
                          boolean retry) throws Exception {
        int seq = frame % space;
        send(socket, "Frame:" + seq);
        System.out.println((retry ? "[FRAME RESENT]" : "[FRAME SENT]")
                + " Frame " + frame + " | Seq=" + seq);
    }

    public static void main(String[] args) throws Exception {
        System.out.println("===== SELECTIVE REPEAT ARQ SENDER =====");
        try (Scanner sc = new Scanner(System.in);
             DatagramSocket socket = new DatagramSocket()) {
            System.out.print("Enter number of sequence bits (1-6): ");
            int r = sc.nextInt();
            if (r < 1 || r > 6) {
                System.out.println("Invalid number of bits.");
                return;
            }

            int space = 1 << r;
            int window = space / 2;
            System.out.println("Calculated Window Size: " + window);
            System.out.print("Enter total number of frames (1-1000): ");
            int total = sc.nextInt();
            if (total < 1 || total > 1000) {
                System.out.println("Invalid frame count.");
                return;
            }

            String host = args.length > 0 ? args[0] : "127.0.0.1";
            InetAddress ip = InetAddress.getByName(host);
            socket.connect(ip, PORT);
            System.out.println("\n[SOCKET CREATED]");
            System.out.println("Sender IP: " + socket.getLocalAddress().getHostAddress());
            System.out.println("Sender Port: " + socket.getLocalPort());
            System.out.println("Receiver IP: " + ip.getHostAddress());
            System.out.println("Receiver Port: " + PORT);
            System.out.println("[SENDER WINDOW SIZE] " + window);
            System.out.println("[RECEIVER WINDOW SIZE] " + window);
            System.out.println("[SEQUENCE NUMBER BITS] " + r);
            System.out.println("[SEQUENCE RANGE] 0 to " + (space - 1));
            System.out.println("[TIMEOUT PER FRAME] " + TIMEOUT + " ms");

            if (!configureReceiver(socket, r, total, window)) {
                System.out.println("[ERROR] Start ReceiverSR first and select a mode.");
                return;
            }

            boolean[] acked = new boolean[total];
            long[] sentAt = new long[total];
            int[] attempts = new int[total];
            int base = 0, next = 0;
            socket.setSoTimeout(100);

            while (base < total) {
                while (next < total && next < base + window) {
                    sendFrame(socket, next, space, false);
                    sentAt[next] = System.nanoTime();
                    attempts[next]++;
                    next++;
                }

                try {
                    String ack = receive(socket);
                    if (ack.startsWith("ACK:")) {
                        int seq = Integer.parseInt(ack.substring(4));
                        if (seq >= 0 && seq < space) {
                            int frame = base + Math.floorMod(seq - base % space, space);
                            System.out.println("[ACK RECEIVED] ACK:" + seq);

                            if (frame < next && !acked[frame]) {
                                acked[frame] = true;
                                System.out.println("[INDIVIDUAL ACK] Frame " + frame
                                        + " acknowledged");
                                int oldBase = base;
                                while (base < total && acked[base])
                                    base++;
                                if (base != oldBase)
                                    System.out.println("[WINDOW SLID] Base = " + base
                                            + " | Seq=" + base % space);
                                else
                                    System.out.println("[WINDOW WAITING] Frame " + base
                                            + " not acknowledged");
                            } else {
                                System.out.println("[DUPLICATE / OLD ACK] Window unchanged");
                            }
                        }
                    }
                } catch (SocketTimeoutException ignored) {
                }

                for (int i = base; i < next; i++) {
                    if (!acked[i] &&
                        System.nanoTime() - sentAt[i] >= TIMEOUT * 1000000L) {
                        if (attempts[i] >= MAX_ATTEMPTS) {
                            System.out.println("[FAILED] Retry limit for Frame " + i);
                            return;
                        }
                        System.out.println("[TIMEOUT] No ACK for Frame " + i
                                + " | Seq=" + i % space);
                        System.out.println("[SELECTIVE RETRANSMISSION] Only Frame " + i);
                        sendFrame(socket, i, space, true);
                        sentAt[i] = System.nanoTime();
                        attempts[i]++;
                    }
                }
            }

            send(socket, "END");
            System.out.println("\n[SUCCESS] All " + total + " frames acknowledged!");
        }
        System.out.println("[SOCKET CLOSED]");
    }
}
