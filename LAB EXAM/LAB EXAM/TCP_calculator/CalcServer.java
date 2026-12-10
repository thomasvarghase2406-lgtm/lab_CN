import java.io.*;
import java.net.*;
import java.util.Locale;

/**
 * TCP Calculator SERVER (Arithmetic + Trigonometry).
 * Run:  javac CalcServer.java CalcClient.java
 *       java CalcServer
 */
public class CalcServer {

    static final int PORT = 5002;
    static final int STEP_DELAY_MS = 600;      // small pause so each step is readable

    public static void main(String[] args) {

        System.out.println("========== TCP CALCULATOR SERVER ==========");

        try (ServerSocket server = new ServerSocket(PORT)) {

            System.out.println("[SOCKET] Server created on port " + PORT);
            System.out.println("[SERVER IP] " + localIps());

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

        while (true) {

            long seq = clientIsn + 1 + counter.count;   // next byte expected from client

            String command = in.readUTF();

            if (command.equals("QUIT")) {
                System.out.println("\n[DISCONNECT REQUEST RECEIVED]");
                out.writeUTF("BYE_ACK");
                out.flush();
                System.out.println("[APP ACK SENT] Goodbye acknowledged");
                break;
            }

            if (!command.equals("CALC"))
                throw new IOException("Invalid request");

            String type = in.readUTF();
            String op = in.readUTF();
            double a = in.readDouble();
            double b = in.readDouble();

            String expr = expression(type, op, a, b);

            System.out.println("\n========== " + (type.equals("ARITH") ? "ARITHMETIC" : "TRIGONOMETRY") +
                " CALCULATION ==========");
            System.out.println("[REQUEST RECEIVED] " + expr + " | seq=" + seq);

            try {
                double result = compute(type, op, a, b);
                out.writeUTF("RESULT");
                out.writeUTF(fmt(result));
                out.flush();
                System.out.println("[RESULT SENT + ACK] " + expr + " = " + fmt(result));
            } catch (ArithmeticException e) {
                out.writeUTF("ERROR");
                out.writeUTF(e.getMessage());
                out.flush();
                System.out.println("[ERROR SENT + ACK] " + e.getMessage());
            }
            System.out.println("[ACK RECEIVED]");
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

    // ---------------- calculation ----------------
    static double compute(String type, String op, double a, double b) {

        double result;

        if (type.equals("ARITH")) {
            switch (op) {
                case "+": result = a + b; break;
                case "-": result = a - b; break;
                case "*": result = a * b; break;
                case "/":
                    if (b == 0) throw new ArithmeticException("Division by zero");
                    result = a / b; break;
                case "%":
                    if (b == 0) throw new ArithmeticException("Division by zero");
                    result = a % b; break;
                default: throw new ArithmeticException("Unknown operator " + op);
            }
        } else if (type.equals("TRIG")) {
            double rad = Math.toRadians(a);
            switch (op) {
                case "sin": result = Math.sin(rad); break;
                case "cos": result = Math.cos(rad); break;
                case "tan":
                    if (Math.abs(Math.cos(rad)) < 1e-10)
                        throw new ArithmeticException("tan is undefined for this angle");
                    result = Math.tan(rad); break;
                case "asin":
                    if (a < -1 || a > 1) throw new ArithmeticException("Value must be between -1 and 1");
                    result = Math.toDegrees(Math.asin(a)); break;
                case "acos":
                    if (a < -1 || a > 1) throw new ArithmeticException("Value must be between -1 and 1");
                    result = Math.toDegrees(Math.acos(a)); break;
                case "atan": result = Math.toDegrees(Math.atan(a)); break;
                default: throw new ArithmeticException("Unknown function " + op);
            }
        } else {
            throw new ArithmeticException("Unknown request type");
        }

        if (Double.isNaN(result) || Double.isInfinite(result))
            throw new ArithmeticException("Result is not a valid number");

        return result;
    }

    static String expression(String type, String op, double a, double b) {
        return type.equals("ARITH")
            ? fmt(a) + " " + op + " " + fmt(b)
            : op + "(" + fmt(a) + ")";
    }

    static String fmt(double v) {
        String s = String.format(Locale.ROOT, "%.6f", v);
        if (s.contains(".")) s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return s.equals("-0") ? "0" : s;
    }

    static void step() {
        try { Thread.sleep(STEP_DELAY_MS); } catch (InterruptedException ignored) { }
    }

    static String localIps() {
        StringBuilder sb = new StringBuilder();
        try {
            for (NetworkInterface ni : java.util.Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : java.util.Collections.list(ni.getInetAddresses()))
                    if (a instanceof Inet4Address)
                        sb.append(sb.length() > 0 ? ", " : "").append(a.getHostAddress());
            }
        } catch (Exception ignored) { }
        return sb.length() > 0 ? sb + "  (use one of these in the client)" : "127.0.0.1";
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