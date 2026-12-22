package id.mager.recorder;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Penyimpanan makro (JSON di folder internal aplikasi) + pengaturan putar. */
public class MacroStore {

    public static class Step {
        public String type = "gesture"; // gesture | back | home
        public long delay;              // jeda sebelum langkah (ms)
        public long duration;           // lama sentuhan (ms)
        public float[] xs = new float[0];
        public float[] ys = new float[0];
        public long[] ts = new long[0];   // waktu (ms dari awal sentuhan) tiap titik; untuk putar-ulang tahan joystick

        public String describe() {
            if ("back".equals(type)) return "Tombol Kembali";
            if ("home".equals(type)) return "Tombol Home";
            if (xs.length == 0) return "Kosong";
            float dx = xs[xs.length - 1] - xs[0];
            float dy = ys[ys.length - 1] - ys[0];
            boolean moved = Math.hypot(dx, dy) > 30;
            if (!moved) {
                String kind = duration >= 500 ? "Tekan lama" : "Ketuk";
                return String.format(Locale.US, "%s (%d, %d)", kind, (int) xs[0], (int) ys[0]);
            }
            return String.format(Locale.US, "Geser (%d, %d) → (%d, %d)",
                    (int) xs[0], (int) ys[0], (int) xs[xs.length - 1], (int) ys[ys.length - 1]);
        }
    }

    public static class Macro {
        public long id;
        public String name;
        public List<Step> steps = new ArrayList<>();

        public long totalMs() {
            long t = 0;
            for (Step s : steps) t += s.delay + s.duration;
            return t;
        }
    }

    private static File file(Context c) {
        return new File(c.getFilesDir(), "macros.json");
    }

    public static List<Macro> load(Context c) {
        List<Macro> list = new ArrayList<>();
        File f = file(c);
        if (!f.exists()) return list;
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            JSONArray arr = new JSONArray(new String(bo.toByteArray(), StandardCharsets.UTF_8));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Macro m = new Macro();
                m.id = o.getLong("id");
                m.name = o.optString("name", "Makro");
                JSONArray st = o.getJSONArray("steps");
                for (int j = 0; j < st.length(); j++) {
                    JSONObject so = st.getJSONObject(j);
                    Step s = new Step();
                    s.type = so.optString("type", "gesture");
                    s.delay = so.optLong("delay", 0);
                    s.duration = so.optLong("duration", 1);
                    JSONArray xs = so.optJSONArray("xs");
                    JSONArray ys = so.optJSONArray("ys");
                    if (xs != null && ys != null) {
                        int len = Math.min(xs.length(), ys.length());
                        s.xs = new float[len];
                        s.ys = new float[len];
                        for (int k = 0; k < len; k++) {
                            s.xs[k] = (float) xs.getDouble(k);
                            s.ys[k] = (float) ys.getDouble(k);
                        }
                        JSONArray tsa = so.optJSONArray("ts");
                        if (tsa != null && tsa.length() == len) {
                            s.ts = new long[len];
                            for (int k = 0; k < len; k++) s.ts[k] = tsa.getLong(k);
                        }
                    }
                    m.steps.add(s);
                }
                list.add(m);
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public static void save(Context c, List<Macro> list) {
        try {
            JSONArray arr = new JSONArray();
            for (Macro m : list) {
                JSONObject o = new JSONObject();
                o.put("id", m.id);
                o.put("name", m.name);
                JSONArray st = new JSONArray();
                for (Step s : m.steps) {
                    JSONObject so = new JSONObject();
                    so.put("type", s.type);
                    so.put("delay", s.delay);
                    so.put("duration", s.duration);
                    JSONArray xs = new JSONArray();
                    JSONArray ys = new JSONArray();
                    for (int k = 0; k < s.xs.length; k++) {
                        xs.put((double) s.xs[k]);
                        ys.put((double) s.ys[k]);
                    }
                    so.put("xs", xs);
                    so.put("ys", ys);
                    if (s.ts != null && s.ts.length == s.xs.length) {
                        JSONArray tsa = new JSONArray();
                        for (int k = 0; k < s.ts.length; k++) tsa.put(s.ts[k]);
                        so.put("ts", tsa);
                    }
                    st.put(so);
                }
                o.put("steps", st);
                arr.put(o);
            }
            try (FileOutputStream out = new FileOutputStream(file(c))) {
                out.write(arr.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
        }
    }

    public static Macro find(List<Macro> list, long id) {
        for (Macro m : list) if (m.id == id) return m;
        return null;
    }

    // ---------- Pengaturan ----------
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("mager", Context.MODE_PRIVATE);
    }

    public static long getSelected(Context c) { return prefs(c).getLong("selected", -1); }
    public static void setSelected(Context c, long id) { prefs(c).edit().putLong("selected", id).apply(); }

    public static int getLoops(Context c) { return prefs(c).getInt("loops", 1); }
    public static void setLoops(Context c, int v) { prefs(c).edit().putInt("loops", v).apply(); }

    public static float getSpeed(Context c) { return prefs(c).getFloat("speed", 1f); }
    public static void setSpeed(Context c, float v) { prefs(c).edit().putFloat("speed", v).apply(); }

    /** Makro terpilih; kalau belum ada yang dipilih, ambil yang terakhir direkam. */
    public static Macro getSelectedMacro(Context c) {
        List<Macro> list = load(c);
        if (list.isEmpty()) return null;
        Macro m = find(list, getSelected(c));
        return m != null ? m : list.get(list.size() - 1);
    }

    public static String formatMs(long ms) {
        return String.format(Locale.US, "%.1f dtk", ms / 1000f);
    }
}
