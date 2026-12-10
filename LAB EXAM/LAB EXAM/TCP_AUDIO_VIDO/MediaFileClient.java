import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.Scanner;

/**
 * TCP Audio / Video file SENDER (client).
 * Run:  java MediaFileClient                (server on same computer)
 *       java MediaFileClient 192.168.1.10   (server on another computer)
 */
public class MediaFileClient {

    static final int PORT = 5001;
    static final int BLOCK_SIZE = 64 * 1024;
    static final int STEP_DELAY_MS = 600;     // small pause so each step is readable

    public static void main(String[] args) {

        String host = args.length > 0 ? args[0] : "127.0.0.1";

        System.out.println("========== TCP AUDIO / VIDEO CLIENT ==========");
        System.out.println("[CONNECT] Connecting to " + host + ":" + PORT);

        try (Socket socket = new Socket();
             Scanner sc = new Scanner(System.in)) {

            // Sequence numbers shown on screen (fixed so both terminals match)
            long clientIsn = 1000;
            long serverIsn = 5000;

            // ---------------- TCP THREE-WAY HANDSHAKE ----------------
            System.out.println("\n--- TCP THREE-WAY HANDSHAKE ---");
            System.out.println("[1] SYN sent to server              (seq=" + clientIsn + ")");

            socket.connect(new InetSocketAddress(host, PORT), 10000);
            socket.setTcpNoDelay(true);

            step();
            System.out.println("[2] SYN+ACK received from server    (seq=" + serverIsn + ", ack=" + (clientIsn + 1) + ")");
            step();
            System.out.println("[3] ACK sent to server              (ack=" + (serverIsn + 1) + ")");
            System.out.println("[TCP CONNECTED] Connection established!");

            System.out.println("\n--- CONNECTION DETAILS ---");
            System.out.println("Client IP: " + socket.getLocalAddress().getHostAddress());
            System.out.println("Client Port: " + socket.getLocalPort());
            System.out.println("Server IP: " + socket.getInetAddress().getHostAddress());
            System.out.println("Server Port: " + socket.getPort());

            DataInputStream in = new DataInputStream(
                new BufferedInputStream(socket.getInputStream()));
            DataOutputStream out = new DataOutputStream(
                new BufferedOutputStream(socket.getOutputStream()));

            long nextSeq = clientIsn + 1;      // next byte to send

            while (true) {

                System.out.println("\n========== FILE TRANSFER MENU ==========");
                System.out.println("1. Transfer Audio File");
                System.out.println("2. Transfer Video File");
                System.out.println("0. Exit");
                System.out.print("Enter choice: ");

                if (!sc.hasNextLine()) break;
                String choice = sc.nextLine().trim();

                if (choice.equals("0") || choice.equalsIgnoreCase("/quit")) break;

                if (!choice.equals("1") && !choice.equals("2")) {
                    System.out.println("[ERROR] Invalid choice");
                    continue;
                }

                String type = choice.equals("1") ? "AUDIO" : "VIDEO";

                System.out.print("Enter " + type.toLowerCase() + " file path: ");
                if (!sc.hasNextLine()) break;

                String filename = sc.nextLine().trim();
                if (filename.length() >= 2 && filename.startsWith("\"") && filename.endsWith("\""))
                    filename = filename.substring(1, filename.length() - 1);

                Path path;
                try {
                    path = Paths.get(filename);
                    if (!Files.isRegularFile(path)) {
                        System.out.println("[ERROR] File not found");
                        continue;
                    }
                } catch (InvalidPathException e) {
                    System.out.println("[ERROR] Invalid file path");
                    continue;
                }

                long size = Files.size(path);

                System.out.println("\n========== " + type + " FILE TRANSFER ==========");

                out.writeUTF("FILE");
                out.writeUTF(type);
                out.writeUTF(path.getFileName().toString());
                out.writeLong(size);
                out.flush();

                System.out.println("[FILE REQUEST SENT] " + path.getFileName());
                System.out.println("[FILE SIZE] " + size + " bytes");

                String ready = in.readUTF();
                if (!ready.equals("READY")) throw new IOException("Server not ready");
                System.out.println("[APP ACK RECEIVED] Server ready\n");

                long blocks = (size + BLOCK_SIZE - 1) / BLOCK_SIZE;
                boolean perBlock = blocks <= 40;       // big files: progress bar only

                byte[] buffer = new byte[BLOCK_SIZE];
                long sent = 0;
                int blockNumber = 0;

                try (DataInputStream file = new DataInputStream(
                        new BufferedInputStream(Files.newInputStream(path)))) {

                    while (sent < size) {

                        int count = (int) Math.min(BLOCK_SIZE, size - sent);
                        file.readFully(buffer, 0, count);

                        out.write(buffer, 0, count);
                        out.flush();

                        long seq = nextSeq;
                        sent += count;
                        nextSeq += count;
                        blockNumber++;

                        int ack = in.readInt();
                        if (ack != blockNumber) throw new IOException("Invalid acknowledgment");

                        if (perBlock)
                            System.out.println("[DATA SENT] Block #" + blockNumber +
                                " | seq=" + seq + " | [ACK RECEIVED]");
                        else
                            showProgress(sent, size, ack);
                    }
                }

                if (size == 0) System.out.println("[DATA] Empty file");
                else if (!perBlock) System.out.println();

                String response = in.readUTF();
                if (response.equals("FILE_OK")) {
                    System.out.println("\n[APP ACK RECEIVED] Transfer successful");
                } else {
                    System.out.println("\n[ERROR] File verification failed");
                }
            }

            // ---------------- TCP CONNECTION TERMINATION ----------------
            out.writeUTF("QUIT");
            out.flush();
            System.out.println("\n[DISCONNECT REQUEST SENT] /quit");
            System.out.println("[APP ACK RECEIVED] " + in.readUTF());

            System.out.println("\n--- TCP CONNECTION TERMINATION ---");
            socket.shutdownOutput();                   // client's FIN
            System.out.println("[1] FIN sent to server");
            step();

            socket.setSoTimeout(15000);
            if (in.read() != -1)                       // -1 = server's FIN arrived
                throw new IOException("Unexpected data from server");

            System.out.println("[2] ACK+FIN received from server");
            step();
            System.out.println("[3] ACK sent to server");
            System.out.println("[TCP CLOSED] Connection closed");

        } catch (Exception e) {
            System.out.println("[ERROR] " + e.getMessage());
        }

        System.out.println("[CLOSED] Client stopped");
    }

    static void showProgress(long current, long total, int ack) {
        int percent = total == 0 ? 100 : (int) (100.0 * current / total);
        int filled = percent / 5;
        String bar = "#".repeat(filled) + "-".repeat(20 - filled);
        System.out.printf("\r[SENDING] [%s] %3d%% | ACK RECEIVED #%d", bar, percent, ack);
        System.out.flush();
    }

    static void step() {
        try { Thread.sleep(STEP_DELAY_MS); } catch (InterruptedException ignored) { }
    }
}