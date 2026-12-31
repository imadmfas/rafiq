package com.imadbyd.phone;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;

/**
 * A computer's end of Android's debugging protocol, as its public description in AOSP has it (packages/modules/adb/protocol.txt): enough
 * to say who we are, wait for the owner to allow it on the car's screen, and run shell commands. The way there is a {@link Pipe}.
 */
final class Adb implements Closeable {
    interface Pipe extends Closeable {
        void write(byte[] b) throws IOException;
        /** Fills [b]; throws java.net.SocketTimeoutException when nothing came for [waitMs]. */
        void read(byte[] b, int waitMs) throws IOException;
    }

    /** The owner said no, or did not answer. */
    static final class NotAllowed extends IOException { NotAllowed() { super("not allowed"); } }

    private static final int CNXN = 0x4e584e43, AUTH = 0x48545541, OPEN = 0x4e45504f, OKAY = 0x59414b4f, WRTE = 0x45545257, CLSE = 0x45534c43;
    private static final int TOKEN = 1, SIGNATURE = 2, PUBLIC_KEY = 3;
    private static final int MAX = 1 << 20;

    private final Pipe pipe;
    private int stream;

    private Adb(Pipe pipe) { this.pipe = pipe; }

    private static final class Packet { int command, a, b; byte[] data; }

    /** [asking] is called when the car is about to ask its owner. */
    static Adb connect(Pipe pipe, KeyPair key, String name, int answerMs, Runnable asking) throws IOException {
        Adb adb = new Adb(pipe);
        adb.send(CNXN, 0x01000000, 4096, "host::\0".getBytes(StandardCharsets.UTF_8));
        boolean signed = false, asked = false;
        while (true) {
            Packet p;
            try {
                p = adb.receive(asked ? answerMs : 6_000);
            } catch (java.net.SocketTimeoutException e) {
                if (asked) throw new NotAllowed();
                throw e;
            }
            if (p.command == CNXN) return adb;
            if (p.command != AUTH || p.a != TOKEN) continue; // left over from an earlier connection
            if (!signed) {
                signed = true;
                adb.send(AUTH, SIGNATURE, 0, sign(key, p.data));
            } else if (!asked) {
                asked = true;
                asking.run();
                adb.send(AUTH, PUBLIC_KEY, 0, (base64(androidKey((RSAPublicKey) key.getPublic())) + " " + name + "\0").getBytes(StandardCharsets.UTF_8));
            }
        }
    }

    String shell(String command, int waitMs) throws IOException { return service("shell:" + command, waitMs); }

    String service(String name, int waitMs) throws IOException {
        int me = ++stream;
        send(OPEN, me, 0, (name + "\0").getBytes(StandardCharsets.UTF_8));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        while (true) {
            Packet p = receive(waitMs);
            if (p.b != me) continue;
            if (p.command == WRTE) {
                out.write(p.data);
                send(OKAY, me, p.a, new byte[0]);
            } else if (p.command == CLSE) {
                if (p.a != 0) send(CLSE, me, p.a, new byte[0]);
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        }
    }

    @Override public void close() throws IOException { pipe.close(); }

    private void send(int command, int a, int b, byte[] data) throws IOException {
        int sum = 0;
        for (byte x : data) sum += x & 255;
        pipe.write(ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN).putInt(command).putInt(a).putInt(b).putInt(data.length).putInt(sum).putInt(~command).array());
        if (data.length > 0) pipe.write(data);
    }

    private Packet receive(int waitMs) throws IOException {
        byte[] head = new byte[24];
        pipe.read(head, waitMs);
        ByteBuffer h = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
        Packet p = new Packet();
        p.command = h.getInt();
        p.a = h.getInt();
        p.b = h.getInt();
        int length = h.getInt();
        h.getInt();
        if (h.getInt() != ~p.command || length < 0 || length > MAX) throw new IOException("not ADB");
        p.data = new byte[length];
        if (length > 0) pipe.read(p.data, waitMs);
        return p;
    }

    // ------------------------------------------------------------------ keys

    /** The 20 bytes to sign are a SHA-1 already: PKCS#1 v1.5 with SHA-1's name before them. */
    private static byte[] sign(KeyPair key, byte[] token) throws IOException {
        byte[] sha1 = {0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14};
        try {
            Signature s = Signature.getInstance("NONEwithRSA");
            s.initSign(key.getPrivate());
            s.update(sha1);
            s.update(token);
            return s.sign();
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

    /** The public key as Android keeps it: size, -1/n mod 2^32, n, 2^4096 mod n, e; numbers from their low end. */
    static byte[] androidKey(RSAPublicKey key) {
        int bytes = 256;
        BigInteger n = key.getModulus(), word = BigInteger.ONE.shiftLeft(32);
        ByteBuffer b = ByteBuffer.allocate(4 + 4 + bytes + bytes + 4).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(bytes / 4);
        b.putInt(n.modInverse(word).negate().intValue());
        b.put(low(n, bytes));
        b.put(low(BigInteger.ONE.shiftLeft(bytes * 16).mod(n), bytes));
        b.putInt(key.getPublicExponent().intValue());
        return b.array();
    }

    private static byte[] low(BigInteger x, int size) {
        byte[] big = x.toByteArray(), out = new byte[size];
        for (int i = 0; i < size && i < big.length; i++) out[i] = big[big.length - 1 - i];
        return out;
    }

    /** Android has its own Base64 before 8.0 and Java's only after it. */
    static String base64(byte[] d) {
        String abc = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < d.length; i += 3) {
            int v = (d[i] & 255) << 16 | (i + 1 < d.length ? (d[i + 1] & 255) << 8 : 0) | (i + 2 < d.length ? d[i + 2] & 255 : 0);
            s.append(abc.charAt(v >> 18)).append(abc.charAt(v >> 12 & 63)).append(i + 1 < d.length ? abc.charAt(v >> 6 & 63) : '=').append(i + 2 < d.length ? abc.charAt(v & 63) : '=');
        }
        return s.toString();
    }
}
