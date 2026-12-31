package com.imadbyd.link;

import org.json.JSONObject;

import java.io.IOException;
import java.net.Socket;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/** The phone's end: asks one car something, by the shared Wi-Fi when the car is on it and over the internet when it is not. */
public final class PhoneClient {
    public interface Routes { List<Lan.Route> now(); }

    /** Nobody answered: [sent] says whether the request may have reached the car all the same. */
    public static final class Unreachable extends IOException {
        public final boolean sent;
        Unreachable(String why, boolean sent) { super(why); this.sent = sent; }
    }

    private static final long LOOK_AGAIN_MS = 12_000;

    private final Pairing car;
    private final String id, phone, model;
    private final Routes routes;
    private final Relay relay = new Relay();
    private final ConcurrentLinkedQueue<String> passes = new ConcurrentLinkedQueue<>();
    private final Map<String, ArrayBlockingQueue<JSONObject>> waiting = new ConcurrentHashMap<>();
    private volatile String host;
    private volatile Lan.Route hostRoute;
    private volatile boolean looking;
    private volatile long lookedAt = -LOOK_AGAIN_MS;
    /** "wifi" or "internet": how the last answer came. */
    public volatile String way = "";

    public PhoneClient(Pairing car, String phoneId, String model, Routes routes) {
        this.car = car;
        this.id = car.id();
        this.phone = phoneId;
        this.model = model;
        this.routes = routes;
    }

    public void start(String[] servers) {
        relay.start(servers, Relay.toPhone(id, phone), this::arrived);
        look();
    }

    public void stop() { relay.stop(); }

    public void networkChanged() {
        host = null;
        lookedAt = -LOOK_AGAIN_MS;
        relay.hurry();
        look();
    }

    public boolean online() { return relay.connected() > 0; }

    /** Sends [request] and waits for the car's answer. Not for the main thread. */
    public JSONObject ask(JSONObject request, int waitMs) throws IOException {
        for (int attempt = 0; ; attempt++) {
            JSONObject a = once(request, waitMs);
            String pass = a.optString("n");
            if (!pass.isEmpty()) passes.add(pass);
            // "again": the car did nothing, because the pass was missing or old; the answer brought a new one.
            if (!a.optBoolean("again")) return a;
            if (attempt >= 3) throw new Unreachable("no pass", false);
        }
    }

    private JSONObject once(JSONObject request, int waitMs) throws IOException {
        String r = Pairing.random(8);
        byte[] sealed;
        try {
            JSONObject q = new JSONObject(request.toString()).put("r", r).put("p", phone).put("m", model);
            String pass = passes.poll();
            if (pass != null) q.put("n", pass);
            sealed = Envelope.seal(car.key, Envelope.TO_CAR, q.toString());
        } catch (org.json.JSONException e) {
            throw new IOException(e);
        }

        String at = host;
        if (at != null) {
            Socket s = null;
            try {
                s = Lan.connect(at, hostRoute, 1_500);
            } catch (IOException gone) {
                host = null;
            }
            if (s != null) {
                try {
                    JSONObject a = read(Lan.exchange(s, sealed, waitMs));
                    if (a != null && r.equals(a.optString("r"))) { way = "wifi"; return a; }
                } catch (IOException e) {
                    throw new Unreachable("the car did not answer", true);
                }
                host = null;
                throw new Unreachable("not this car", false);
            }
        }
        look();

        ArrayBlockingQueue<JSONObject> box = new ArrayBlockingQueue<>(1);
        waiting.put(r, box);
        try {
            long until = System.nanoTime() + waitMs * 1_000_000L;
            while (!relay.publish(Relay.toCar(id), sealed)) {
                // Still connecting, or no internet; the Wi-Fi may find the car meanwhile.
                if (host != null) return once(request, waitMs);
                if (System.nanoTime() > until) throw new Unreachable("no connection", false);
                Thread.sleep(150);
            }
            JSONObject a = box.poll(Math.max(1_000, (until - System.nanoTime()) / 1_000_000L), TimeUnit.MILLISECONDS);
            if (a == null) throw new Unreachable("the car did not answer", true);
            way = "internet";
            return a;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Unreachable("stopped", true);
        } finally {
            waiting.remove(r);
        }
    }

    private JSONObject read(byte[] message) {
        String text = Envelope.open(car.key, Envelope.TO_PHONE, message);
        try { return text == null ? null : new JSONObject(text); } catch (org.json.JSONException e) { return null; }
    }

    private void arrived(byte[] message) {
        JSONObject a = read(message);
        if (a == null) return;
        ArrayBlockingQueue<JSONObject> box = waiting.get(a.optString("r"));
        if (box != null) box.offer(a);
    }

    private void look() {
        long now = System.nanoTime() / 1_000_000L;
        if (looking || host != null || now - lookedAt < LOOK_AGAIN_MS) return;
        looking = true;
        lookedAt = now;
        Lan.daemon("lan-look", () -> {
            try {
                for (Lan.Route route : routes.now()) {
                    String found = Lan.find(id, route, 900);
                    // Some networks do not pass calls on: try where the car said it was.
                    if (found == null && !car.host.isEmpty()) {
                        try { Lan.connect(car.host, route, 700).close(); found = car.host; } catch (IOException ignored) { }
                    }
                    if (found != null) { hostRoute = route; host = found; return; }
                }
            } finally {
                looking = false;
            }
        });
    }
}
