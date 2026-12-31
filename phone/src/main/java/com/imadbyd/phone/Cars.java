package com.imadbyd.phone;

import android.content.Context;
import android.content.SharedPreferences;

import com.imadbyd.link.Pairing;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** The cars this phone has added, each with its key, and the last thing each one said. Kept in the app's private storage. */
final class Cars {
    static final class Car {
        final Pairing pairing;
        final String name;
        Car(Pairing p, String name) { pairing = p; this.name = name; }
        String id() { return pairing.id(); }
    }

    private Cars() {}

    private static SharedPreferences file(Context c) { return c.getSharedPreferences("cars", Context.MODE_PRIVATE); }

    static List<Car> all(Context c) {
        List<Car> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(file(c).getString("list", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                l.add(new Car(new Pairing(Pairing.unhex(o.getString("k")), o.getString("n"), o.optString("h")), o.getString("n")));
            }
        } catch (Exception ignored) { }
        return l;
    }

    private static void save(Context c, List<Car> l) {
        JSONArray a = new JSONArray();
        try {
            for (Car x : l) a.put(new JSONObject().put("k", Pairing.hex(x.pairing.key)).put("n", x.name).put("h", x.pairing.host));
        } catch (Exception ignored) { }
        file(c).edit().putString("list", a.toString()).apply();
    }

    static void add(Context c, Pairing p) {
        List<Car> l = all(c);
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id().equals(p.id())) l.remove(i);
        l.add(new Car(p, p.name.isEmpty() ? "سيارتي" : p.name));
        save(c, l);
        choose(c, p.id());
    }

    static void rename(Context c, String id, String name) {
        List<Car> l = all(c);
        for (int i = 0; i < l.size(); i++) if (l.get(i).id().equals(id)) l.set(i, new Car(l.get(i).pairing, name));
        save(c, l);
    }

    static void remove(Context c, String id) {
        List<Car> l = all(c);
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).id().equals(id)) l.remove(i);
        save(c, l);
        file(c).edit().remove("last_" + id).apply();
    }

    static Car chosen(Context c) {
        List<Car> l = all(c);
        String id = file(c).getString("chosen", "");
        for (Car x : l) if (x.id().equals(id)) return x;
        return l.isEmpty() ? null : l.get(0);
    }

    static void choose(Context c, String id) { file(c).edit().putString("chosen", id).apply(); }

    static JSONObject last(Context c, String id) {
        try { return new JSONObject(file(c).getString("last_" + id, "")); } catch (Exception e) { return null; }
    }

    static void keep(Context c, String id, JSONObject status) { file(c).edit().putString("last_" + id, status.toString()).apply(); }

    static String phoneId(Context c) {
        String p = file(c).getString("phone", null);
        if (p == null) file(c).edit().putString("phone", p = Pairing.random(8)).apply();
        return p;
    }
}
