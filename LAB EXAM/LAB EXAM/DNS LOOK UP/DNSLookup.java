
import java.net.*;
import java.util.Scanner;

public class DNSLookup {

    public static void main(String[] args) {

        Scanner sc = new Scanner(System.in);

        while (true) {

            System.out.println("\n----- DNS LOOKUP -----");
            System.out.println("1. Domain Name to IP Address");
            System.out.println("2. IP Address to Hostname");
            System.out.println("3. Exit");
            System.out.print("Enter choice: ");

            int choice;

            try {
                choice = Integer.parseInt(sc.nextLine());
            } catch (NumberFormatException e) {
                System.out.println("Invalid choice");
                continue;
            }

            try {
                switch (choice) {

                    case 1:
                        System.out.print("Enter domain name: ");
                        String domain = sc.nextLine().trim();

                        InetAddress[] addresses =
                                InetAddress.getAllByName(domain);

                        System.out.println("\nDomain: " + domain);
                        System.out.println("IP Addresses:");

                        for (InetAddress address : addresses) {
                            System.out.println(address.getHostAddress());
                        }
                        break;

                    case 2:
                        System.out.print("Enter IP address: ");
                        String ip = sc.nextLine().trim();

                        if (!ip.matches(
                                "(\\d{1,3}\\.){3}\\d{1,3}")) {
                            System.out.println("Invalid IPv4 format");
                            break;
                        }

                        String[] parts = ip.split("\\.");
                        boolean valid = true;

                        for (String part : parts) {
                            if (Integer.parseInt(part) > 255) {
                                valid = false;
                                break;
                            }
                        }

                        if (!valid) {
                            System.out.println("Invalid IPv4 address");
                            break;
                        }

                        InetAddress address =
                                InetAddress.getByAddress(
                                        java.util.Arrays.stream(parts)
                                        .mapToInt(Integer::parseInt)
                                        .collect(
                                            java.io.ByteArrayOutputStream::new,
                                            (out, n) -> out.write(n),
                                            (a, b) -> {
                                                byte[] bytes = b.toByteArray();
                                                a.write(bytes, 0, bytes.length);
                                            }
                                        ).toByteArray()
                                );

                        String hostname = address.getCanonicalHostName();

                        System.out.println("\nIP Address: " + ip);

                        if (hostname.equals(address.getHostAddress())) {
                            System.out.println("No reverse DNS record found");
                        } else {
                            System.out.println("Hostname: " + hostname);
                        }
                        break;

                    case 3:
                        System.out.println("Exiting DNS Lookup...");
                        sc.close();
                        return;

                    default:
                        System.out.println("Invalid choice");
                }

            } catch (UnknownHostException e) {
                System.out.println("DNS lookup failed: " + e.getMessage());
            } catch (Exception e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }
}
