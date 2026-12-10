import java.io.*;
import java.net.*;
import java.nio.file.*;

/**
 * TCP Hello + File Transfer SERVER.
 * Run:  javac HelloFileServer.java HelloFileClient.java
 *       java HelloFileServer
 */
public class HelloFileServer {

    static final int PORT = 5003;
    static final int BLOCK_SIZE = 64 * 1024;
    static final int STEP_DELAY_MS = 600;      // small pause so each step is readable

    public static void main(String[] args) {

        System.out.println("========== TCP HELLO / FILE SERVER ==========");

        try (ServerSocket server = new ServerSocket(PORT)) {

            System.out.println("[SOCKET] Server created on port " + PORT);

            System.out.println("\n[LISTEN] Waiting for client...");

            try (Socket socket = server.accept()) {
                serveClient(socket);
            } catch (EOFException e) {
                System.out.println("\n[DISCONNECTED] Client closed without QUIT");
            }

            System.out.println("\n[CLOSED] Server stopped");

        } catch (Exception e) {
            System.out.println("[ERROR] " + e.getMessage());
        }
    }

    static void serveClient(Socket socket) throws Exception {

        CountingInputStream counter = new CountingInputStream(
            new BufferedInputStream(socket.getInputStream()));
        DataInputStream in = new DataInputStream(counter);
        DataOutputStream out = new DataOutputStream(
            new BufferedOutputStream(socket.getOutputStream()));

        // Sequence numbers shown on screen (fixed so both terminals match)
        long clientIsn = 1000;
        long serverIsn = 5000;

        // ---------------- TCP THREE-WAY HANDSHAKE ----------------
        System.out.println("\n--- TCP THREE-WAY HANDSHAKE ---");
        System.out.println("[1] SYN received from client        (seq=" + clientIsn + ")");
        step();
        System.out.println("[2] SYN+ACK sent to client          (seq=" + serverIsn + ", ack=" + (clientIsn + 1) + ")");
        step();
        System.out.println("[3] ACK received from client        (ack=" + (serverIsn + 1) + ")");
        System.out.println("[TCP CONNECTED] Connection established!");

        System.out.println("\n--- CONNECTION DETAILS ---");
        System.out.println("Server IP: " + socket.getLocalAddress().getHostAddress());
        System.out.println("Server Port: " + socket.getLocalPort());
        System.out.println("Client IP: " + socket.getInetAddress().getHostAddress());
        System.out.println("Client Port: " + socket.getPort());

        Path folder = Paths.get("received_files").toAbsolutePath();
        Files.createDirectories(folder);

        while (true) {

            long seq = clientIsn + 1 + counter.count;   // next byte expected from client

            String command = in.readUTF();

            // ---------------- QUIT ----------------
            if (command.equals("QUIT")) {
                System.out.println("\n[DISCONNECT REQUEST RECEIVED]");
                out.writeUTF("BYE_ACK");
                out.flush();
                System.out.println("[APP ACK SENT] Goodbye acknowledged");
                break;
            }

            // ---------------- HELLO ----------------
            if (command.equals("HELLO")) {

                String message = in.readUTF();

                System.out.println("\n========== HELLO EXCHANGE ==========");
                System.out.println("[HELLO RECEIVED] " + message + " | seq=" + seq);

                out.writeUTF("Hello Client!");
                out.flush();

                System.out.println("[HELLO SENT + ACK] Hello Client!");
                System.out.println("[ACK RECEIVED]");
                continue;
            }

            // ---------------- FILE ----------------
            if (!command.equals("FILE"))
                throw new IOException("Invalid request");

            String filename = in.readUTF().replace('\\', '/');
            filename = filename.substring(filename.lastIndexOf('/') + 1);
            long size = in.readLong();

            if (filename.isEmpty() || size < 0)
                throw new IOException("Invalid file details");

            Path destination = uniquePath(folder, filename);

            System.out.println("\n========== FILE TRANSFER ==========");
            System.out.println("[FILE REQUEST] " + filename);
            System.out.println("[FILE SIZE] " + size + " bytes");

            out.writeUTF("READY");
            out.flush();
            System.out.println("[APP ACK SENT] Ready to receive\n");

            long blocks = (size + BLOCK_SIZE - 1) / BLOCK_SIZE;
            boolean perBlock = blocks <= 40;       // big files: progress bar only

            byte[] buffer = new byte[BLOCK_SIZE];
            long received = 0;
            int blockNumber = 0;
            boolean success = false;

            try {
                try (OutputStream file = new BufferedOutputStream(
                        Files.newOutputStream(destination, StandardOpenOption.CREATE_NEW))) {

                    while (received < size) {

                        long blockSeq = clientIsn + 1 + counter.count;
                        int count = (int) Math.min(BLOCK_SIZE, size - received);

                        in.readFully(buffer, 0, count);
                        file.write(buffer, 0, count);

                        received += count;
                        blockNumber++;

                        out.writeInt(blockNumber);
                        out.flush();

                        if (perBlock)
                            System.out.println("[DATA RECEIVED] Block #" + blockNumber +
                                " | seq=" + blockSeq + " | [ACK SENT]");
                        else
                            showProgress(received, size, blockNumber);
                    }
                }

                if (size == 0) System.out.println("[DATA] Empty file");
                else if (!perBlock) System.out.println();

                out.writeUTF("FILE_OK");
                out.flush();
                success = true;

                System.out.println("\n[APP ACK SENT] Transfer successful");
                System.out.println("[FILE SAVED] " + destination);

            } finally {
                if (!success) Files.deleteIfExists(destination);
            }
        }

        // ---------------- TCP CONNECTION TERMINATION ----------------
        System.out.println("\n--- TCP CONNECTION TERMINATION ---");

        if (in.read() != -1)                       // -1 = client's FIN arrived
            throw new IOException("Unexpected data after QUIT");

        System.out.println("[1] FIN received from client");
        step();
        socket.shutdownOutput();                   // server's ACK + FIN
        System.out.println("[2] ACK+FIN sent to client");
        step();
        System.out.println("[3] ACK received from client");
        System.out.println("[TCP CLOSED] Connection closed");
    }

    static Path uniquePath(Path folder, String filename) {
        Path path = folder.resolve(filename);
        int number = 1;
        while (Files.exists(path)) {
            path = folder.resolve(number + "_" + filename);
            number++;
        }
        return path;
    }

    static void showProgress(long current, long total, int ack) {
        int percent = total == 0 ? 100 : (int) (100.0 * current / total);
        int filled = percent / 5;
        String bar = "#".repeat(filled) + "-".repeat(20 - filled);
        System.out.printf("\r[RECEIVING] [%s] %3d%% | ACK SENT #%d", bar, percent, ack);
        System.out.flush();
    }

    static void step() {
        try { Thread.sleep(STEP_DELAY_MS); } catch (InterruptedException ignored) { }
    }

    /** Counts bytes received so the screen can show TCP-style sequence numbers. */
    static class CountingInputStream extends FilterInputStream {
        long count = 0;

        CountingInputStream(InputStream in) { super(in); }

        @Override public int read() throws IOException {
            int b = super.read();
            if (b != -1) count++;
            return b;
        }

        @Override public int read(byte[] buf, int off, int len) throws IOException {
            int n = super.read(buf, off, len);
            if (n > 0) count += n;
            return n;
        }
    }
}