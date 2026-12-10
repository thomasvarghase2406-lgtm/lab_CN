import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

public class Server {
    static final int PORT = 5000;
    static final int CHUNK = 1024;
    static final String FOLDER = "server_files";
    static DatagramSocket socket;

    static void send(String text, InetAddress ip, int port) throws IOException {
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        socket.send(new DatagramPacket(data, data.length, ip, port));
    }

    static DatagramPacket receive() throws IOException {
        byte[] data = new byte[2048];
        DatagramPacket p = new DatagramPacket(data, data.length);
        socket.receive(p);
        return p;
    }

    static String text(DatagramPacket p) {
        return new String(p.getData(), p.getOffset(), p.getLength(), StandardCharsets.UTF_8);
    }

    static boolean sameClient(DatagramPacket p, InetAddress ip, int port) {
        return p.getAddress().equals(ip) && p.getPort() == port;
    }

    static String waitForClient(InetAddress ip, int port) throws IOException {
        while (true) {
            DatagramPacket p = receive();
            if (sameClient(p, ip, port)) return text(p);
        }
    }

    static boolean validName(String name) {
        return !name.isEmpty() && !name.equals(".") && !name.equals("..") &&
               !name.contains("/") && !name.contains("\\") && !name.contains("|");
    }

    static void progress(String label, long done, long total) {
        int percent = total == 0 ? 100 : (int) Math.min(100, done * 100 / total);
        int filled = percent / 5;
        StringBuilder bar = new StringBuilder();
        for (int i = 0; i < 20; i++) bar.append(i < filled ? '#' : '-');
        System.out.print("\r" + label + " [" + bar + "] " + percent + "%");
        System.out.flush();
        if (done >= total) System.out.println();
    }

    static void upload(String command, InetAddress ip, int port) throws IOException {
        String[] fields = command.split("\\|", 4);
        if (fields.length != 4 || !validName(fields[1])) {
            send("REJECT|Invalid filename", ip, port);
            return;
        }
        String name = fields[1];
        long size;
        try { size = Long.parseLong(fields[3]); }
        catch (NumberFormatException e) { send("REJECT|Invalid size", ip, port); return; }
        if (size < 0) { send("REJECT|Invalid size", ip, port); return; }

        System.out.println("\nIncoming " + fields[2] + ": " + name + " (" + size + " bytes)");
        System.out.print("Accept file? (y/n): ");
        String answer = new BufferedReader(new InputStreamReader(System.in)).readLine();
        if (!"y".equalsIgnoreCase(answer)) {
            send("REJECT|Server declined", ip, port);
            return;
        }

        File output = new File(FOLDER, name);
        long received = 0;
        int expected = 0;
        boolean complete = false;
        socket.setSoTimeout(10000);
        try (FileOutputStream out = new FileOutputStream(output)) {
            send("READY", ip, port);
            while (received < size) {
                DatagramPacket p = receive();
                if (!sameClient(p, ip, port)) continue;
                if (p.getLength() < 4) continue;
                DataInputStream data = new DataInputStream(new ByteArrayInputStream(
                        p.getData(), p.getOffset(), p.getLength()));
                int seq = data.readInt();
                if (seq == expected) {
                    int bytes = p.getLength() - 4;
                    if (bytes > size - received) throw new IOException("Unexpected data length");
                    out.write(p.getData(), p.getOffset() + 4, bytes);
                    received += bytes;
                    expected++;
                    progress("Receiving  ", received, size);
                }
                // Re-ACK duplicates, so retransmissions cannot duplicate file contents.
                if (seq <= expected - 1) send("ACK|" + seq, ip, port);
            }
            complete = true;
            // Keep replying to the final data packet if its ACK was lost.
            send("SUCCESS", ip, port);
            System.out.println("Upload saved: " + output.getAbsolutePath());
        } catch (IOException e) {
            System.out.println("Upload incomplete: " + e.getMessage());
        } finally {
            socket.setSoTimeout(0);
            if (!complete) output.delete();
        }
    }

    static void list(InetAddress ip, int port) throws IOException {
        StringBuilder sb = new StringBuilder("FILELIST|");
        File[] files = new File(FOLDER).listFiles();
        if (files != null) for (File f : files)
            if (f.isFile()) sb.append(f.getName()).append(" | ").append(f.length()).append(" bytes\n");
        if (sb.length() == 9) sb.append("NO_FILES");
        send(sb.toString(), ip, port);
    }

    static void download(String command, InetAddress ip, int port) throws IOException {
        String name = command.substring("DOWNLOAD|".length());
        if (!validName(name)) { send("ERROR|Invalid filename", ip, port); return; }
        File file = new File(FOLDER, name);
        if (!file.isFile()) { send("ERROR|File not found", ip, port); return; }

        socket.setSoTimeout(10000);
        try {
            send("FILE|" + name + "|" + file.length(), ip, port);
            if (!waitForClient(ip, port).equals("READY")) {
                System.out.println("Download cancelled"); return;
            }
            try (FileInputStream in = new FileInputStream(file)) {
                byte[] buffer = new byte[CHUNK];
                int n, seq = 0;
                long sent = 0;
                while ((n = in.read(buffer)) != -1) {
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    DataOutputStream data = new DataOutputStream(bytes);
                    data.writeInt(seq);
                    data.write(buffer, 0, n);
                    byte[] packetData = bytes.toByteArray();
                    boolean acked = false;
                    for (int attempt = 0; attempt < 5 && !acked; attempt++) {
                        socket.send(new DatagramPacket(packetData, packetData.length, ip, port));
                        try { acked = waitForClient(ip, port).equals("ACK|" + seq); }
                        catch (SocketTimeoutException e) { /* retry */ }
                    }
                    if (!acked) throw new IOException("No ACK for chunk " + seq);
                    sent += n;
                    seq++;
                    progress("Sending    ", sent, file.length());
                }
            }
            System.out.println("Download sent: " + name);
        } catch (IOException e) {
            System.out.println("Download failed: " + e.getMessage());
        } finally {
            socket.setSoTimeout(0);
        }
    }

    public static void main(String[] args) throws Exception {
        new File(FOLDER).mkdirs();
        socket = new DatagramSocket(PORT, InetAddress.getByName("127.0.0.1"));
        System.out.println("UDP FILE SERVER");
        System.out.println("Server IP: " + socket.getLocalAddress().getHostAddress());
        System.out.println("Server Port: " + socket.getLocalPort());
        System.out.println("Waiting for client requests...");
        while (true) {
            DatagramPacket p = receive();
            String command = text(p);
            InetAddress ip = p.getAddress();
            int port = p.getPort();
            if (command.startsWith("UPLOAD|")) upload(command, ip, port);
            else if (command.equals("LIST")) list(ip, port);
            else if (command.startsWith("DOWNLOAD|")) download(command, ip, port);
            else if (command.equals("EXIT")) System.out.println("Client " + port + " exited");
        }
    }
}
