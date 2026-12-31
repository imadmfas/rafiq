package com.imadbyd.link;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** Just enough of MQTT 3.1.1 to pass small messages through a relay: connect, listen to one topic, publish, stay alive. */
final class Mqtt {
    interface Listener { void message(byte[] payload); }

    private static final int KEEP_ALIVE_S = 45;
    private static final int MAX_MESSAGE = 64 * 1024;

    private final String host;
    private final int port;
    private final boolean tls;
    private Socket socket;
    private OutputStream out;
    private volatile boolean ready;

    Mqtt(String host, int port, boolean tls) { this.host = host; this.port = port; this.tls = tls; }

    boolean isReady() { return ready; }

    /** Connects, listens to [topic] and hands over what comes, until the connection ends (always by throwing). */
    void run(String topic, Listener listener) throws IOException {
        Socket s = new Socket();
        synchronized (this) { socket = s; }
        try {
            s.connect(new InetSocketAddress(host, port), 10_000);
            if (tls) {
                SSLSocket t = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(s, host, port, true);
                SSLParameters p = t.getSSLParameters();
                p.setEndpointIdentificationAlgorithm("HTTPS"); // the certificate has to be this host's
                t.setSSLParameters(p);
                t.setSoTimeout(15_000);
                t.startHandshake();
                s = t;
                synchronized (this) { socket = t; }
            }
            s.setTcpNoDelay(true);
            s.setSoTimeout(KEEP_ALIVE_S * 1000 / 2);
            DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream()));
            synchronized (this) { out = s.getOutputStream(); }

            ByteArrayOutputStream b = new ByteArrayOutputStream();
            text(b, "MQTT");
            b.write(4);
            b.write(2); // clean session
            number(b, KEEP_ALIVE_S);
            text(b, "ib" + Pairing.random(10));
            send(0x10, b.toByteArray());
            if (in.readUnsignedByte() != 0x20) throw new IOException("no CONNACK");
            byte[] ack = body(in);
            if (ack.length < 2 || ack[1] != 0) throw new IOException("refused " + (ack.length < 2 ? "" : ack[1]));

            b.reset();
            number(b, 1);
            text(b, topic);
            b.write(0);
            send(0x82, b.toByteArray());

            boolean pinged = false;
            while (true) {
                int type;
                try {
                    type = in.readUnsignedByte();
                } catch (SocketTimeoutException quiet) {
                    if (pinged) throw new IOException("the relay went silent");
                    send(0xC0, new byte[0]);
                    pinged = true;
                    continue;
                }
                pinged = false;
                byte[] body = body(in);
                if ((type & 0xF0) == 0x90) {
                    if (body.length < 3 || (body[2] & 0x80) != 0) throw new IOException("the topic was refused");
                    ready = true;
                } else if ((type & 0xF0) == 0x30 && body.length >= 2) {
                    int at = 2 + ((body[0] & 255) << 8 | body[1] & 255) + ((type & 6) != 0 ? 2 : 0);
                    if (at > body.length) continue;
                    byte[] payload = new byte[body.length - at];
                    System.arraycopy(body, at, payload, 0, payload.length);
                    listener.message(payload);
                }
            }
        } finally {
            ready = false;
            close();
        }
    }

    boolean publish(String topic, byte[] payload) {
        if (!ready) return false;
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            text(b, topic);
            b.write(payload);
            send(0x30, b.toByteArray());
            return true;
        } catch (IOException e) {
            close();
            return false;
        }
    }

    synchronized void close() {
        ready = false;
        try { if (socket != null) socket.close(); } catch (IOException ignored) { }
    }

    private synchronized void send(int type, byte[] body) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write(type);
        int n = body.length;
        do {
            int d = n % 128;
            n /= 128;
            b.write(n > 0 ? d | 128 : d);
        } while (n > 0);
        b.write(body);
        out.write(b.toByteArray());
        out.flush();
    }

    private static byte[] body(DataInputStream in) throws IOException {
        int n = 0;
        for (int shift = 0; ; shift += 7) {
            int d = in.readUnsignedByte();
            n |= (d & 127) << shift;
            if ((d & 128) == 0) break;
            if (shift >= 21) throw new IOException("bad length");
        }
        if (n > MAX_MESSAGE) throw new IOException("too long");
        byte[] b = new byte[n];
        in.readFully(b);
        return b;
    }

    private static void number(ByteArrayOutputStream b, int n) { b.write(n >> 8); b.write(n); }

    private static void text(ByteArrayOutputStream b, String s) throws IOException {
        byte[] t = s.getBytes(StandardCharsets.UTF_8);
        number(b, t.length);
        b.write(t);
    }
}
