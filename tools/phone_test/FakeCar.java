import com.imadbyd.link.*;
import org.json.JSONObject;
import java.nio.file.*;

/** A car made of nothing, to try the phone app against: prints its code into the file named first, answers like a parked car. */
public class FakeCar {
    static int temp = 24;
    public static void main(String[] a) throws Exception {
        Pairing p = new Pairing(Pairing.newKey(), "سيارة عماد", "");
        Files.write(Paths.get(a[0]), p.toUri().getBytes("UTF-8"));
        CarServer car = new CarServer(p.key, (q, net) -> {
            if (!"status".equals(q.getString("c"))) System.out.println("GOT " + (net ? "internet " : "wifi ") + q.getString("c") + " " + q.optString("f") + "." + q.optString("s") + "=" + q.optString("v"));
            if (!"status".equals(q.getString("c"))) {
                if ("temperature".equals(q.optString("s"))) temp = q.getInt("v");
                return new JSONObject().put("ok", true).put("say", "تم");
            }
            return new JSONObject().put("ok", true).put("at", System.currentTimeMillis()).put("soc", 82).put("ev", 82).put("fuel", 95).put("fuelRange", 1290)
                    .put("odo", 17865).put("out", 12).put("gear", "P").put("speed", 0).put("temp", temp).put("fan", 3)
                    .put("place", new JSONObject().put("lat", 33.3152).put("lon", 44.3661).put("at", System.currentTimeMillis()));
        });
        Relay r = new Relay().log(s -> System.out.println("relay " + s));
        r.start(Relay.PUBLIC, Relay.toCar(p.id()), m -> new Thread(() -> {
            CarServer.Reply x = car.answer(m, true);
            if (x != null) r.publish(Relay.toPhone(p.id(), x.phone), x.message);
        }).start());
        for (int i = 0; ; i++) { Thread.sleep(3000); if (i % 5 == 0) System.out.println("relays connected: " + r.connected()); }
    }
}
