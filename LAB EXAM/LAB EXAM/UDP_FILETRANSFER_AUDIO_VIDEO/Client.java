import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

public class Client {
    static final int PORT = 5000;
    static final int CHUNK = 1024;
    static DatagramSocket socket;
    static InetAddress server;
    static Scanner sc = new Scanner(System.in);

    static void send(String message) throws IOException {
        byte[] data = message.getBytes(StandardCharsets.UTF_8);
        socket.send(new DatagramPacket(data, data.length, server, PORT));
    }

    static DatagramPacket receivePacket() throws IOException {
        byte[] b = new byte[2048];
        DatagramPacket p = new DatagramPacket(b, b.length);
        socket.receive(p);
        return p;
    }

    static String receive() throws IOException {
        while (true) {
            DatagramPacket p = receivePacket();
            if (p.getAddress().equals(server) && p.getPort() == PORT)
                return new String(p.getData(), p.getOffset(), p.getLength(), StandardCharsets.UTF_8);
        }
    }

    static String type(String name) {
        name = name.toLowerCase();
        if (name.endsWith(".txt")) return "TEXT";
        if (name.matches(".*\\.(py|java|c|cpp|sh|js)")) return "SCRIPT";
        if (name.matches(".*\\.(mp3|wav)")) return "AUDIO";
        if (name.matches(".*\\.(mp4|avi|mkv)")) return "VIDEO";
        return "INVALID";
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

    static void upload() throws IOException {
        System.out.print("Enter file path: ");
        File f = new File(sc.nextLine().replace("\"", ""));
        if (!f.isFile()) { System.out.println("File not found"); return; }
        String fileType = type(f.getName());
        if (fileType.equals("INVALID")) { System.out.println("Unsupported file type"); return; }
        // Allow the server operator time to accept or reject the file.
        socket.setSoTimeout(120000);
        send("UPLOAD|" + f.getName() + "|" + fileType + "|" + f.length());
        String response;
        try { response = receive(); }
        finally { socket.setSoTimeout(1000); }
        if (!response.equals("READY")) { System.out.println(response); return; }

        try (FileInputStream in = new FileInputStream(f)) {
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
                    socket.send(new DatagramPacket(packetData, packetData.length, server, PORT));
                    try {
                        String ack = receive();
                        acked = ack.equals("ACK|" + seq);
                    } catch (SocketTimeoutException e) { /* retry */ }
                }
                if (!acked) throw new IOException("No ACK for chunk " + seq);
                sent += n;
                seq++;
                progress("Uploading  ", sent, f.length());
            }
        }
        socket.setSoTimeout(10000);
        try { System.out.println("Server: " + receive()); }
        finally { socket.setSoTimeout(1000); }
    }

    static void listFiles() throws IOException {
        send("LIST");
        socket.setSoTimeout(10000);
        String result;
        try { result = receive(); }
        finally { socket.setSoTimeout(1000); }
        if (result.startsWith("FILELIST|"))
            System.out.println("\nServer files:\n" + result.substring(9));
        else System.out.println(result);
    }

    static void download() throws IOException {
        listFiles();
        System.out.print("Enter file name: ");
        String name = sc.nextLine();
        socket.setSoTimeout(10000);
        send("DOWNLOAD|" + name);
        String response;
        try { response = receive(); }
        finally { socket.setSoTimeout(1000); }
        if (!response.startsWith("FILE|")) { System.out.println(response); return; }
        String[] parts = response.split("\\|", 3);
        long size = Long.parseLong(parts[2]);
        System.out.print("Download " + name + " (" + size + " bytes)? (y/n): ");
        if (!sc.nextLine().equalsIgnoreCase("y")) { send("CANCEL"); return; }
        send("READY");
        File file = new File("downloaded_" + new File(name).getName());
        long received = 0;
        int expected = 0;
        boolean complete = false;
        try (FileOutputStream out = new FileOutputStream(file)) {
            while (received < size) {
                DatagramPacket p = receivePacket();
                if (!p.getAddress().equals(server) || p.getPort() != PORT || p.getLength() < 4)
                    continue;
                DataInputStream data = new DataInputStream(new ByteArrayInputStream(
                        p.getData(), p.getOffset(), p.getLength()));
                int seq = data.readInt();
                if (seq == expected) {
                    int n = p.getLength() - 4;
                    if (n > size - received) throw new IOException("Unexpected data length");
                    out.write(p.getData(), p.getOffset() + 4, n);
                    received += n;
                    expected++;
                    progress("Downloading", received, size);
                }
                if (seq <= expected - 1) send("ACK|" + seq);
            }
            complete = true;
        } finally {
            if (!complete) file.delete();
        }
        System.out.println("Downloaded: " + file.getAbsolutePath());
    }

    public static void main(String[] args) throws Exception {
        socket = new DatagramSocket();
        socket.setSoTimeout(1000);
        server = InetAddress.getByName("127.0.0.1");
        System.out.println("UDP FILE CLIENT");
        System.out.println("Client IP: 127.0.0.1");
        System.out.println("Client Port: " + socket.getLocalPort());
        System.out.println("Server IP: " + server.getHostAddress());
        System.out.println("Server Port: " + PORT);
        while (true) {
            System.out.println("\n1. Upload File\n2. View Server Files\n3. Download File\n4. Exit");
            System.out.print("Enter choice: ");
            String choice = sc.nextLine();
            try {
                if (choice.equals("1")) upload();
                else if (choice.equals("2")) listFiles();
                else if (choice.equals("3")) download();
                else if (choice.equals("4")) { send("EXIT"); break; }
                else System.out.println("Invalid choice");
            } catch (SocketTimeoutException e) {
                System.out.println("Timed out waiting for packet");
            } catch (IOException e) {
                System.out.println("Transfer error: " + e.getMessage());
            }
        }
        socket.close();
        sc.close();
        System.out.println("Client closed");
    }
}
