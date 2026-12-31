package com.imadbyd.link;

import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The car's end of the conversation, whichever way a message came. A request is carried out only when it was sealed with the
 * car's key and carries a pass the car itself gave out before, and each pass works once: a message that was recorded on the way
 * and is sent again does nothing.
 */
public final class CarServer {
    public interface Handler {
        /** Does what [request] asks and returns the answer. [internet]: it came through the relay, not the car's own network. */
        JSONObject handle(JSONObject request, boolean internet) throws Exception;
    }

    private static final long PASS_LIFE_MS = 10 * 60_000L;
    private static final int KEPT = 128;

    private final byte[] key;
    private final Handler handler;
    private final Map<String, Long> passes = kept();
    private final Map<String, Long> seen = kept();

    public CarServer(byte[] key, Handler handler) {
        this.key = key;
        this.handler = handler;
    }

    /** An answer and the phone it is for. */
    public static final class Reply {
        public final String phone;
        public final byte[] message;
        Reply(String phone, byte[] message) { this.phone = phone; this.message = message; }
    }

    /** The answer to a message; null when it is not from a paired phone or was answered already. */
    public Reply answer(byte[] message, boolean internet) {
        String text = Envelope.open(key, Envelope.TO_CAR, message);
        if (text == null) return null;
        try {
            JSONObject q = new JSONObject(text);
            String id = q.getString("r"), phone = q.getString("p");
            if (!phone.matches("[0-9a-f]{8,32}")) return null;
            JSONObject a;
            boolean allowed;
            synchronized (this) {
                if (seen.put(id, now()) != null) return null; // the same message by the other relay
                Long given = passes.remove(q.optString("n"));
                allowed = given != null && now() - given < PASS_LIFE_MS;
            }
            if (allowed) {
                try {
                    a = handler.handle(q, internet);
                } catch (Exception e) {
                    a = new JSONObject().put("ok", false).put("say", "تعذّر تنفيذ الأمر");
                }
            } else {
                a = new JSONObject().put("again", true);
            }
            String pass = Pairing.random(16);
            synchronized (this) { passes.put(pass, now()); }
            a.put("r", id).put("n", pass);
            return new Reply(phone, Envelope.seal(key, Envelope.TO_PHONE, a.toString()));
        } catch (Exception e) {
            return null;
        }
    }

    private static long now() { return System.nanoTime() / 1_000_000L; }

    private static Map<String, Long> kept() {
        return new LinkedHashMap<String, Long>() {
            @Override protected boolean removeEldestEntry(Map.Entry<String, Long> e) { return size() > KEPT; }
        };
    }
}
