import java.io.*;
import java.net.*;
import java.util.Locale;
import java.util.Scanner;

/**
 * TCP Calculator CLIENT (Arithmetic + Trigonometry).
 * Run:  java CalcClient                (server on same computer)
 *       java CalcClient 192.168.1.10   (server on another computer)
 */
public class CalcClient {

    static final int PORT = 5002;
    static final int STEP_DELAY_MS = 600;     // small pause so each step is readable

    public static void main(String[] args) {

        String host = args.length > 0 ? args[0] : "127.0.0.1";

        System.out.println("========== TCP CALCULATOR CLIENT ==========");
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

            while (true) {

                System.out.println("\n========== CALCULATOR MENU ==========");
                System.out.println("1. Arithmetic Calculator");
                System.out.println("2. Trigonometry Calculator");
                System.out.println("0. Exit");
                System.out.print("Enter choice: ");

                String choice = sc.nextLine().trim();

                if (choice.equals("0") || choice.equalsIgnoreCase("/quit")) break;

                if (!choice.equals("1") && !choice.equals("2")) {
                    System.out.println("[ERROR] Invalid choice");
                    continue;
                }

                String type, op;
                double a, b = 0;

                try {
                    if (choice.equals("1")) {
                        type = "ARITH";
                        System.out.print("Enter first number: ");
                        a = Double.parseDouble(sc.nextLine().trim());

                        System.out.print("Enter operator (+  -  *  /  %): ");
                        op = sc.nextLine().trim();
                        if (!op.matches("[+\\-*/%]")) {
                            System.out.println("[ERROR] Invalid operator");
                            continue;
                        }

                        System.out.print("Enter second number: ");
                        b = Double.parseDouble(sc.nextLine().trim());

                    } else {
                        type = "TRIG";
                        System.out.print("Enter function (sin cos tan asin acos atan): ");
                        op = sc.nextLine().trim().toLowerCase();
                        if (!op.matches("sin|cos|tan|asin|acos|atan")) {
                            System.out.println("[ERROR] Invalid function");
                            continue;
                        }

                        System.out.print("Enter value (angle in degrees): ");
                        a = Double.parseDouble(sc.nextLine().trim());
                    }
                } catch (NumberFormatException e) {
                    System.out.println("[ERROR] Invalid number");
                    continue;
                }

                String expr = expression(type, op, a, b);
                long seq = clientIsn + 1 + out.size();     // next byte to send

                System.out.println("\n========== " + (type.equals("ARITH") ? "ARITHMETIC" : "TRIGONOMETRY") +
                    " CALCULATION ==========");

                out.writeUTF("CALC");
                out.writeUTF(type);
                out.writeUTF(op);
                out.writeDouble(a);
                out.writeDouble(b);
                out.flush();

                System.out.println("[REQUEST SENT] " + expr + " | seq=" + seq);

                String reply = in.readUTF();

                if (reply.equals("RESULT"))
                    System.out.println("[RESULT + ACK RECEIVED] " + expr + " = " + in.readUTF());
                else
                    System.out.println("[ERROR + ACK RECEIVED] " + in.readUTF());
                System.out.println("[ACK SENT]");
            }

            // ---------------- TCP CONNECTION TERMINATION ----------------
            out.writeUTF("QUIT");
            out.flush();
            System.out.println("\n[DISCONNECT REQUEST SENT] /quit");
            System.out.println("[APP ACK RECEIVED] " + in.readUTF());

            System.out.println("\n--- TCP CONNECTION TERMINATION ---");
            socket.shutdownOutput();                   // client's FIN
            System.out.println("[1] FIN sent to server");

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
}