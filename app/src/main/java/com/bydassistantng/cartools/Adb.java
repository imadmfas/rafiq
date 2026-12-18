package com.bydassistantng.cartools;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

import javax.crypto.Cipher;

/**
 * A minimal ADB client that connects to the head unit's own adbd over TCP
 * (localhost / wireless-adb port) and runs shell commands. The RSA key is
 * generated once and kept in app storage; the first connection pops the car's
 * "Allow USB debugging?" dialog, which the user accepts once.
 *
 * Read-only by nature of what the caller runs: GrantActivity only issues
 * `pm grant` / query commands. Nothing here drives the vehicle.
 */
public final class Adb implements AutoCloseable {

    // ADB protocol commands.
    private static final int A_CNXN = 0x4e584e43;
    private static final int A_AUTH = 0x48545541;
    private static final int A_OPEN = 0x4e45504f;
    private static final int A_OKAY = 0x59414b4f;
    private static final int A_CLSE = 0x45534c43;
    private static final int A_WRTE = 0x45545257;

    private static final int AUTH_TOKEN = 1;
    private static final int AUTH_SIGNATURE = 2;
    private static final int AUTH_RSAPUBLICKEY = 3;

    private static final int A_VERSION = 0x01000001;
    private static final int MAXDATA = 256 * 1024;

    // SHA-1 DigestInfo prefix; PKCS1Padding cipher adds the 00 01 FF..FF 00 wrapper.
    private static final byte[] SIG_PAD = {
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02,
            0x1a, 0x05, 0x00, 0x04, 0x14
    };

    private final Socket socket;
    private final DataInputStream in;
    private final OutputStream out;
    private int nextLocalId = 1;
    public final StringBuilder trace = new StringBuilder();

    private Adb(Socket s) throws Exception {
        this.socket = s;
        this.in = new DataInputStream(s.getInputStream());
        this.out = s.getOutputStream();
    }

    /**
     * Connects and authenticates. Throws with a readable message on failure.
     * @param authWaitMs how long to wait for the on-screen "Allow" tap.
     */
    public static Adb connect(Context ctx, String host, int port, int authWaitMs) throws Exception {
        KeyPair kp = loadOrCreateKey(ctx);
        Socket s = new Socket();
        s.connect(new InetSocketAddress(host, port), 4000);
        s.setSoTimeout(8000);
        Adb adb = new Adb(s);
        adb.handshake(kp, authWaitMs);
        return adb;
    }

    private void handshake(KeyPair kp, int authWaitMs) throws Exception {
        send(A_CNXN, A_VERSION, MAXDATA, "host::\0".getBytes("US-ASCII"));
        boolean sentSig = false;
        boolean sentPub = false;
        for (int step = 0; step < 6; step++) {
            Message m = read();
            if (m.command == A_CNXN) {
                trace.append("connected: ").append(new String(m.data, "US-ASCII").trim()).append('\n');
                return;
            }
            if (m.command == A_AUTH && m.arg0 == AUTH_TOKEN) {
                if (!sentSig) {
                    byte[] sig = sign(kp.getPrivate(), m.data);
                    send(A_AUTH, AUTH_SIGNATURE, 0, sig);
                    sentSig = true;
                    trace.append("sent signature\n");
                } else if (!sentPub) {
                    send(A_AUTH, AUTH_RSAPUBLICKEY, 0, androidPublicKey((RSAPublicKey) kp.getPublic()));
                    sentPub = true;
                    trace.append("sent public key — waiting for the on-screen Allow…\n");
                    socket.setSoTimeout(authWaitMs);
                } else {
                    throw new Exception("adbd rejected the key twice");
                }
            } else {
                trace.append("unexpected ").append(cmdName(m.command)).append('\n');
            }
        }
        throw new Exception("authentication did not complete");
    }

    /** Opens a shell stream, runs one command, returns its combined output. */
    public String shell(String cmd) throws Exception {
        int local = nextLocalId++;
        send(A_OPEN, local, 0, ("shell:" + cmd + "\0").getBytes("US-ASCII"));
        int remote = 0;
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        socket.setSoTimeout(12000);
        for (int guard = 0; guard < 100000; guard++) {
            Message m = read();
            if (m.command == A_OKAY && m.arg1 == local) {
                remote = m.arg0;
            } else if (m.command == A_WRTE && m.arg1 == local) {
                buf.write(m.data);
                send(A_OKAY, local, m.arg0, new byte[0]);
            } else if (m.command == A_CLSE && m.arg1 == local) {
                send(A_CLSE, local, m.arg0, new byte[0]);
                break;
            }
        }
        return new String(buf.toByteArray(), "UTF-8");
    }

    // ---- protocol framing ----

    private void send(int command, int arg0, int arg1, byte[] data) throws Exception {
        ByteBuffer h = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        h.putInt(command);
        h.putInt(arg0);
        h.putInt(arg1);
        h.putInt(data.length);
        h.putInt(checksum(data));
        h.putInt(command ^ 0xffffffff);
        out.write(h.array());
        if (data.length > 0) out.write(data);
        out.flush();
    }

    private Message read() throws Exception {
        byte[] head = new byte[24];
        in.readFully(head);
        ByteBuffer b = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
        Message m = new Message();
        m.command = b.getInt();
        m.arg0 = b.getInt();
        m.arg1 = b.getInt();
        int len = b.getInt();
        b.getInt(); // data checksum (ignored)
        b.getInt(); // magic (ignored)
        m.data = new byte[Math.max(0, len)];
        if (len > 0) in.readFully(m.data);
        return m;
    }

    private static int checksum(byte[] data) {
        int sum = 0;
        for (byte x : data) sum += (x & 0xff);
        return sum;
    }

    private static String cmdName(int c) {
        switch (c) {
            case A_CNXN: return "CNXN";
            case A_AUTH: return "AUTH";
            case A_OPEN: return "OPEN";
            case A_OKAY: return "OKAY";
            case A_CLSE: return "CLSE";
            case A_WRTE: return "WRTE";
            default: return "0x" + Integer.toHexString(c);
        }
    }

    // ---- crypto ----

    private static byte[] sign(PrivateKey key, byte[] token) throws Exception {
        Cipher c = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        c.init(Cipher.ENCRYPT_MODE, key);
        c.update(SIG_PAD);
        return c.doFinal(token);
    }

    private static byte[] androidPublicKey(RSAPublicKey pub) {
        BigInteger n = pub.getModulus();
        int words = 2048 / 32;
        BigInteger r32 = BigInteger.ONE.shiftLeft(32);
        BigInteger n0inv = r32.subtract(n.mod(r32).modInverse(r32));
        BigInteger r = BigInteger.ONE.shiftLeft(2048);
        BigInteger rr = r.multiply(r).mod(n);
        ByteBuffer bb = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(words);
        bb.putInt((int) n0inv.longValue());
        bb.put(leFixed(n, 256));
        bb.put(leFixed(rr, 256));
        bb.putInt(pub.getPublicExponent().intValue());
        String b64 = Base64.getEncoder().encodeToString(bb.array());
        try {
            return (b64 + " unknown@rafiq\0").getBytes("US-ASCII");
        } catch (Exception e) {
            return (b64 + " unknown@rafiq\0").getBytes();
        }
    }

    private static byte[] leFixed(BigInteger v, int len) {
        byte[] be = v.toByteArray();
        byte[] mag = be;
        if (be.length > len) {
            mag = new byte[len];
            System.arraycopy(be, be.length - len, mag, 0, len);
        }
        byte[] le = new byte[len];
        for (int i = 0; i < mag.length && i < len; i++) {
            le[i] = mag[mag.length - 1 - i];
        }
        return le;
    }

    private static KeyPair loadOrCreateKey(Context ctx) throws Exception {
        File dir = ctx.getFilesDir();
        File pk = new File(dir, "adbkey.pk8");
        File pub = new File(dir, "adbkey.x509");
        if (pk.exists() && pub.exists()) {
            KeyFactory kf = KeyFactory.getInstance("RSA");
            PrivateKey priv = kf.generatePrivate(new PKCS8EncodedKeySpec(readAll(pk)));
            PublicKey pu = kf.generatePublic(new X509EncodedKeySpec(readAll(pub)));
            return new KeyPair(pu, priv);
        }
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        KeyPair kp = g.generateKeyPair();
        writeAll(pk, kp.getPrivate().getEncoded());
        writeAll(pub, kp.getPublic().getEncoded());
        return kp;
    }

    private static byte[] readAll(File f) throws Exception {
        try (FileInputStream s = new FileInputStream(f)) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = s.read(buf)) > 0) b.write(buf, 0, n);
            return b.toByteArray();
        }
    }

    private static void writeAll(File f, byte[] data) throws Exception {
        try (FileOutputStream s = new FileOutputStream(f)) {
            s.write(data);
        }
    }

    @Override
    public void close() {
        try { socket.close(); } catch (Exception ignored) { }
    }

    private static final class Message {
        int command, arg0, arg1;
        byte[] data = new byte[0];
    }
}
