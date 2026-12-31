package com.imadbyd.link;

import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.security.SecureRandom;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * What one car's QR code says: the car's own secret key (made by the car, never sent over any network), its name and its address
 * on the local network when the code was drawn. Everything else follows from the key.
 */
public final class Pairing {
    public final byte[] key;
    public final String name;
    public final String host;

    public Pairing(byte[] key, String name, String host) {
        if (key == null || key.length != 32) throw new IllegalArgumentException("key");
        this.key = key;
        this.name = name == null ? "" : name;
        this.host = host == null ? "" : host;
    }

    public static byte[] newKey() {
        byte[] k = new byte[32];
        new SecureRandom().nextBytes(k);
        return k;
    }

    /** The public name of the car's channel: it says nothing about the key. */
    public String id() {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(key, "HmacSHA256"));
            return hex(m.doFinal("imadbyd channel".getBytes("UTF-8"))).substring(0, 32);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public String toUri() {
        try {
            return "imadbyd://add?v=1&k=" + hex(key) + "&n=" + URLEncoder.encode(name, "UTF-8") + "&h=" + host;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** The car a scanned code stands for, or null when it is not one of ours. */
    public static Pairing parse(String text) {
        try {
            URI u = new URI(text.trim());
            if (!"imadbyd".equals(u.getScheme()) || !"add".equals(u.getHost())) return null;
            String k = null, n = "", h = "";
            for (String part : u.getRawQuery().split("&")) {
                int e = part.indexOf('=');
                if (e < 0) continue;
                String v = URLDecoder.decode(part.substring(e + 1), "UTF-8");
                switch (part.substring(0, e)) {
                    case "k": k = v; break;
                    case "n": n = v; break;
                    case "h": h = v; break;
                    default:
                }
            }
            if (k == null || !k.matches("[0-9a-f]{64}")) return null;
            if (!h.matches("[0-9.]{0,15}")) h = "";
            return new Pairing(unhex(k), n.length() > 40 ? n.substring(0, 40) : n, h);
        } catch (Exception e) {
            return null;
        }
    }

    public static String hex(byte[] b) {
        StringBuilder s = new StringBuilder(b.length * 2);
        for (byte x : b) s.append(Character.forDigit((x >> 4) & 15, 16)).append(Character.forDigit(x & 15, 16));
        return s.toString();
    }

    public static byte[] unhex(String s) {
        byte[] b = new byte[s.length() / 2];
        for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        return b;
    }

    public static String random(int bytes) {
        byte[] b = new byte[bytes];
        new SecureRandom().nextBytes(b);
        return hex(b);
    }
}
