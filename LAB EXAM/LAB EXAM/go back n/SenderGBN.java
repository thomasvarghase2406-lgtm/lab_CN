import java.net.*;
import java.util.Scanner;

public class SenderGBN {
    static final int PORT = 3333;
    static final int TIMEOUT = 10000;

    static void sendFrame(DatagramSocket socket, int frame, int modulus,
                          boolean retry) throws Exception {
        int seq = frame % modulus;
        byte[] data = ("Frame:" + seq + ":" + modulus).getBytes();
        socket.send(new DatagramPacket(data, data.length));
        System.out.println((retry ? "[FRAME RESENT]" : "[FRAME SENT]")
                + " Frame " + frame + " | Seq=" + seq);
    }

    static int receiveACK(DatagramSocket socket) throws Exception {
        byte[] data = new byte[1024];
        DatagramPacket packet = new DatagramPacket(data, data.length);
        socket.receive(packet);
        String ack = new String(data, 0, packet.getLength()).trim();
        if (!ack.startsWith("ACK:")) return -1;
        try {
            return Integer.parseInt(ack.substring(4));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    static void showWindow(int base, int next, int total, int modulus) {
        int end = (int) Math.min((long) total, (long) base + modulus - 1);
        System.out.println("[WINDOW SLID] Base frame=" + base
                + " | Base Seq=" + (base % modulus)
                + " | Outstanding=" + (next - base));
        if (base < total)
            System.out.println("[SENDER WINDOW] Frames " + base + " to " + (end - 1));
    }

    public static void main(String[] args) throws Exception {
        try (Scanner sc = new Scanner(System.in)) {
            System.out.println("===== GO-BACK-N ARQ SENDER =====");
            System.out.print("Enter number of bits for sequence number (r): ");
            int r = sc.nextInt();
            if (r < 1 || r > 30) {
                System.out.println("Enter sequence bits between 1 and 30.");
                return;
            }
            int modulus = 1 << r;
            int windowSize = modulus - 1;
            System.out.println("Calculated Window Size: " + windowSize);
            System.out.print("Enter total number of frames to send: ");
            int total = sc.nextInt();
            if (total <= 0) return;
            String host = args.length > 0 ? args[0] : "localhost";
            try (DatagramSocket socket = new DatagramSocket()) {
                socket.connect(InetAddress.getByName(host), PORT);
                System.out.println("\n[SOCKET CREATED]");
                System.out.println("Sender IP: " + socket.getLocalAddress().getHostAddress());
                System.out.println("Sender Port: " + socket.getLocalPort());
                System.out.println("Receiver IP: " + socket.getInetAddress().getHostAddress());
                System.out.println("Receiver Port: " + PORT);
                System.out.println("[SENDER WINDOW SIZE] " + windowSize);
                System.out.println("[RECEIVER WINDOW SIZE] 1");
                System.out.println("[SEQUENCE NUMBER BITS] " + r);
                System.out.println("[SEQUENCE RANGE] 0 to " + (modulus - 1));
                System.out.println("[TIMEOUT] " + TIMEOUT + " ms\n");

                int base = 0, next = 0;
                long deadline = 0;
                while (base < total) {
                    while (next < total && next - base < windowSize) {
                        if (base == next)
                            deadline = System.nanoTime() + TIMEOUT * 1_000_000L;
                        sendFrame(socket, next++, modulus, false);
                    }
                    try {
                        long remaining = deadline - System.nanoTime();
                        if (remaining <= 0) throw new SocketTimeoutException();
                        socket.setSoTimeout((int) ((remaining + 999999L) / 1000000L));
                        int ack = receiveACK(socket);
                        if (ack < 0 || ack >= modulus) continue;
                        System.out.println("[ACK RECEIVED] ACK:" + ack);

                        int distance = (ack - (base % modulus) + modulus) % modulus;
                        if (distance < next - base) {
                            base += distance + 1;
                            System.out.println("[CUMULATIVE ACK] Frames 0 to " + (base - 1));
                            showWindow(base, next, total, modulus);
                            deadline = System.nanoTime() + TIMEOUT * 1_000_000L;
                        } else {
                            System.out.println("[DUPLICATE / OLD ACK] Window unchanged");
                        }
                    } catch (SocketTimeoutException e) {
                        System.out.println("[TIMEOUT] Frame " + base + " | Seq=" + (base % modulus));
                        System.out.println("[GO-BACK-N RETRANSMISSION] Frames " + base + " to " + (next - 1));
                        deadline = System.nanoTime() + TIMEOUT * 1_000_000L;
                        for (int frame = base; frame < next; frame++)
                            sendFrame(socket, frame, modulus, true);
                    }
                }
                System.out.println("\n[SUCCESS] All frames acknowledged!");
            }
            System.out.println("[SOCKET CLOSED]");
        }
    }
}
