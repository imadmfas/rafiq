package com.imadbyd.link;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/** The way over the same Wi-Fi, with no internet: the phone calls out for the car and the car answers with where it is. */
public final class Lan {
    public static final int PORT = 8767;
    private static final int MAX = 64 * 1024;

    private Lan() {}

    /** How a phone reaches a network: Android sends to mobile data by itself when the Wi-Fi has no internet. */
    public interface Route {
        void bind(Socket s) throws IOException;
        void bind(DatagramSocket s) throws IOException;
    }

    public static final Route PLAIN = new Route() {
        @Override public void bind(Socket s) { }
        @Override public void bind(DatagramSocket s) { }
    };

    /** The car's side: answers calls for [id] and sealed messages. */
    public static final class Host {
        private final String id;
        private final CarServer server;
        private volatile boolean running;
        private ServerSocket tcp;
        private DatagramSocket udp;

        public Host(String id, CarServer server) { this.id = id; this.server = server; }

        public synchronized void start() throws IOException {
            if (running) return;
            running = true;
            tcp = new ServerSocket();
            tcp.setReuseAddress(true);
            tcp.bind(new InetSocketAddress(PORT));
            udp = new DatagramSocket(null);
            udp.setReuseAddress(true);
            udp.bind(new InetSocketAddress(PORT));
            daemon("lan-host", () -> {
                while (running) {
                    try {
                        Socket s = tcp.accept();
                        daemon("lan-answer", () -> answer(s));
                    } catch (IOException e) { pause(); }
                }
            });
            daemon("lan-found", () -> {
                byte[] b = new byte[128];
                while (running) {
                    try {
                        DatagramPacket p = new DatagramPacket(b, b.length);
                        udp.receive(p);
                        if (!new String(b, 0, p.getLength(), StandardCharsets.US_ASCII).equals("IMADBYD?" + id)) continue;
                        byte[] a = ("IMADBYD!" + id).getBytes(StandardCharsets.US_ASCII);
                        udp.send(new DatagramPacket(a, a.length, p.getSocketAddress()));
                    } catch (IOException e) { pause(); }
                }
            });
        }

        private void pause() { if (running) try { Thread.sleep(1000); } catch (InterruptedException ignored) { } }

        private void answer(Socket s) {
            try (Socket c = s) {
                c.setSoTimeout(20_000);
                byte[] q = read(c);
                CarServer.Reply r = server.answer(q, false);
                if (r != null) write(c, r.message);
            } catch (IOException ignored) { }
        }

        public synchronized void stop() {
            running = false;
            try { if (tcp != null) tcp.close(); } catch (IOException ignored) { }
            if (udp != null) udp.close();
        }
    }

    /** The address of the car with this id, or null when it is not on this network. */
    public static String find(String id, Route route, int waitMs) {
        try (DatagramSocket s = new DatagramSocket()) {
            route.bind(s);
            s.setBroadcast(true);
            s.setSoTimeout(waitMs);
            byte[] q = ("IMADBYD?" + id).getBytes(StandardCharsets.US_ASCII);
            for (InetAddress to : broadcasts()) {
                try { s.send(new DatagramPacket(q, q.length, to, PORT)); } catch (IOException ignored) { }
            }
            byte[] b = new byte[128];
            long until = System.nanoTime() + waitMs * 1_000_000L;
            while (System.nanoTime() < until) {
                DatagramPacket p = new DatagramPacket(b, b.length);
                s.receive(p);
                if (new String(b, 0, p.getLength(), StandardCharsets.US_ASCII).equals("IMADBYD!" + id)) return p.getAddress().getHostAddress();
            }
        } catch (IOException ignored) { }
        return null;
    }

    private static Set<InetAddress> broadcasts() throws IOException {
        Set<InetAddress> all = new LinkedHashSet<>();
        all.add(InetAddress.getByName("255.255.255.255"));
        for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!n.isUp() || n.isLoopback()) continue;
            for (InterfaceAddress a : n.getInterfaceAddresses()) if (a.getBroadcast() != null) all.add(a.getBroadcast());
        }
        return all;
    }

    /** Opens the way to a car; throws when it is not there (nothing was sent then). */
    public static Socket connect(String host, Route route, int waitMs) throws IOException {
        Socket s = new Socket();
        try {
            route.bind(s);
            s.connect(new InetSocketAddress(host, PORT), waitMs);
            return s;
        } catch (IOException e) {
            s.close();
            throw e;
        }
    }

    public static byte[] exchange(Socket s, byte[] message, int waitMs) throws IOException {
        try (Socket c = s) {
            c.setSoTimeout(waitMs);
            write(c, message);
            return read(c);
        }
    }

    private static byte[] read(Socket s) throws IOException {
        DataInputStream in = new DataInputStream(s.getInputStream());
        int n = in.readInt();
        if (n < 0 || n > MAX) throw new IOException("bad length");
        byte[] b = new byte[n];
        in.readFully(b);
        return b;
    }

    private static void write(Socket s, byte[] b) throws IOException {
        DataOutputStream o = new DataOutputStream(s.getOutputStream());
        o.writeInt(b.length);
        o.write(b);
        o.flush();
    }

    static void daemon(String name, Runnable r) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        t.start();
    }
}
