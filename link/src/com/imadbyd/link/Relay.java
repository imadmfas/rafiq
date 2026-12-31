package com.imadbyd.link;

import java.util.ArrayList;
import java.util.List;

/**
 * The way over the internet: the car and the phone both keep a connection to the same public message relays and leave sealed
 * messages for each other there. Two relays at once, so that one that is down does not matter.
 */
public final class Relay {
    public interface Listener { void message(byte[] payload); }
    public interface Log { void line(String text); }

    /** host:port, with "tcp:" before it for one without TLS (tests). */
    public static final String[] PUBLIC = {"broker.emqx.io:8883", "broker.hivemq.com:8883"};

    private final List<Mqtt> links = new ArrayList<>();
    private final List<Thread> threads = new ArrayList<>();
    private volatile boolean running;
    private volatile Log log = t -> { };

    public static String toCar(String id) { return "imadbyd/" + id + "/c"; }
    public static String toPhone(String id, String phone) { return "imadbyd/" + id + "/p/" + phone; }

    public Relay log(Log l) { log = l; return this; }

    public synchronized void start(String[] servers, String topic, Listener listener) {
        if (running) return;
        running = true;
        for (String server : servers) {
            boolean tls = !server.startsWith("tcp:");
            String[] at = (tls ? server : server.substring(4)).split(":");
            Mqtt m = new Mqtt(at[0], Integer.parseInt(at[1]), tls);
            links.add(m);
            Thread t = new Thread(() -> keep(m, at[0], topic, listener), "relay-" + at[0]);
            t.setDaemon(true);
            threads.add(t);
            t.start();
        }
    }

    private void keep(Mqtt m, String host, String topic, Listener listener) {
        long wait = 1_000;
        String said = "";
        while (running) {
            long began = System.nanoTime();
            try {
                m.run(topic, listener::message);
            } catch (Exception e) {
                String why = host + ": " + e.getClass().getSimpleName() + " " + e.getMessage();
                if (running && !why.equals(said)) log.line(said = why);
            }
            if ((System.nanoTime() - began) / 1_000_000L > 60_000) wait = 1_000;
            try { Thread.sleep(wait); } catch (InterruptedException e) { if (!running) return; wait = 500; }
            wait = Math.min(wait * 2, 60_000);
        }
    }

    /** Leaves the message at every relay that is connected; false when none is. */
    public boolean publish(String topic, byte[] message) {
        boolean sent = false;
        for (Mqtt m : copy()) sent |= m.publish(topic, message);
        return sent;
    }

    public int connected() {
        int n = 0;
        for (Mqtt m : copy()) if (m.isReady()) n++;
        return n;
    }

    /** The network changed: do not sit out the wait. */
    public synchronized void hurry() { for (Thread t : threads) t.interrupt(); }

    public synchronized void stop() {
        running = false;
        for (Thread t : threads) t.interrupt();
        // Closing says goodbye over the network, which Android does not allow on the main thread.
        List<Mqtt> open = new ArrayList<>(links);
        Lan.daemon("relay-close", () -> { for (Mqtt m : open) m.close(); });
        links.clear();
        threads.clear();
    }

    private synchronized List<Mqtt> copy() { return new ArrayList<>(links); }
}
