package id.mager.recorder;

import android.os.SystemClock;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Penerjemah script ala Macro Recorder (.mcr).
 * Perintah: LABEL, GOTO, DELAY, TAP, SWIPE, BACK, HOME, RECENTS,
 * IF IMAGE, IF NOT IMAGE, ELSE, ENDIF, TAP IMAGE, WAIT IMAGE, STOP.
 */
public class ScriptEngine {

    public static class Cmd {
        String op;
        String[] a;
        int line;
    }

    public static class Program {
        final List<Cmd> cmds = new ArrayList<>();
        final Map<String, Integer> labels = new HashMap<>();
        int[] elseOf;
        int[] endOf;
    }

    private static IllegalArgumentException err(Cmd c, String m) {
        return new IllegalArgumentException("baris " + c.line + ": " + m);
    }

    private static boolean isIf(String op) {
        return op.equals("IF IMAGE") || op.equals("IF NOT IMAGE");
    }

    public static Program parse(String text) {
        Program p = new Program();
        String[] lines = text.split("\\r?\\n");
        for (int i = 0; i < lines.length; i++) {
            String t = lines[i].trim();
            if (t.isEmpty() || t.startsWith("//") || t.startsWith("#")) continue;
            String[] parts = t.split(":", -1);
            Cmd c = new Cmd();
            c.op = parts[0].trim().toUpperCase(Locale.US).replaceAll("\\s+", " ");
            c.a = Arrays.copyOfRange(parts, 1, parts.length);
            for (int k = 0; k < c.a.length; k++) c.a[k] = c.a[k].trim();
            c.line = i + 1;
            if (c.op.equals("LABEL")) {
                if (c.a.length < 1 || c.a[0].isEmpty()) throw err(c, "LABEL butuh nama");
                p.labels.put(c.a[0].toLowerCase(Locale.US), p.cmds.size());
            }
            p.cmds.add(c);
        }

        int n = p.cmds.size();
        p.elseOf = new int[n];
        p.endOf = new int[n];
        Arrays.fill(p.elseOf, -1);
        Arrays.fill(p.endOf, -1);
        Deque<Integer> st = new ArrayDeque<>();
        for (int i = 0; i < n; i++) {
            Cmd c = p.cmds.get(i);
            if (isIf(c.op)) {
                if (c.a.length < 1 || c.a[0].isEmpty()) throw err(c, c.op + " butuh nama gambar");
                st.push(i);
            } else if (c.op.equals("ELSE")) {
                if (st.isEmpty()) throw err(c, "ELSE tanpa IF");
                int top = st.peek();
                if (p.elseOf[top] >= 0) throw err(c, "ELSE dobel");
                p.elseOf[top] = i;
            } else if (c.op.equals("ENDIF")) {
                if (st.isEmpty()) throw err(c, "ENDIF tanpa IF");
                int top = st.pop();
                p.endOf[top] = i;
                if (p.elseOf[top] >= 0) p.endOf[p.elseOf[top]] = i;
            } else if (c.op.equals("GOTO")) {
                if (c.a.length < 1 || !p.labels.containsKey(c.a[0].toLowerCase(Locale.US)))
                    throw err(c, "LABEL '" + (c.a.length > 0 ? c.a[0] : "") + "' tidak ditemukan");
            } else if (c.op.equals("TAP IMAGE") || c.op.equals("WAIT IMAGE")) {
                if (c.a.length < 1 || c.a[0].isEmpty()) throw err(c, c.op + " butuh nama gambar");
            }
        }
        if (!st.isEmpty()) throw err(p.cmds.get(st.peek()), "IF tanpa ENDIF");
        return p;
    }

    public static boolean needsImages(String text) {
        try {
            for (Cmd c : parse(text).cmds) if (c.op.contains("IMAGE")) return true;
        } catch (Exception ignored) { }
        return false;
    }

    private static int num(Cmd c, int idx, int def) {
        if (idx >= c.a.length || c.a[idx].isEmpty()) return def;
        try {
            return Integer.parseInt(c.a[idx].replaceAll("[^0-9\\-]", ""));
        } catch (Exception e) {
            throw err(c, "angka tidak valid: " + c.a[idx]);
        }
    }

    public static void run(Program p, MacroService s) throws InterruptedException {
        int pc = 0;
        int n = p.cmds.size();
        String lastName = null;
        int[] lastPos = null;
        long lastAt = 0;
        while (s.isScriptRunning() && pc < n) {
            if (Thread.interrupted()) throw new InterruptedException();
            Cmd c = p.cmds.get(pc);
            switch (c.op) {
                case "LABEL":
                case "ENDIF":
                    pc++;
                    break;
                case "GOTO":
                    pc = p.labels.get(c.a[0].toLowerCase(Locale.US)) + 1;
                    Thread.sleep(10);
                    break;
                case "DELAY":
                    Thread.sleep(Math.max(0, num(c, 0, 0)));
                    pc++;
                    break;
                case "TAP": {
                    int x = num(c, 0, 0), y = num(c, 1, 0), d = num(c, 2, 60);
                    s.gestureSync(new float[]{x}, new float[]{y}, d);
                    pc++;
                    break;
                }
                case "SWIPE": {
                    int x1 = num(c, 0, 0), y1 = num(c, 1, 0), x2 = num(c, 2, 0), y2 = num(c, 3, 0), d = num(c, 4, 300);
                    s.gestureSync(new float[]{x1, x2}, new float[]{y1, y2}, d);
                    pc++;
                    break;
                }
                case "HOLD": {
                    int x = num(c, 0, 0), y = num(c, 1, 0), ms = num(c, 2, 1000);
                    s.holdSync(x, y, ms);
                    pc++;
                    break;
                }
                case "BACK":
                case "HOME":
                case "RECENTS":
                    s.doGlobal(c.op);
                    Thread.sleep(200);
                    pc++;
                    break;
                case "IF IMAGE":
                case "IF NOT IMAGE": {
                    int[] pos = s.findImage(c.a[0], num(c, 1, 92));
                    boolean found = pos != null;
                    lastName = c.a[0];
                    lastPos = pos;
                    lastAt = SystemClock.uptimeMillis();
                    boolean cond = c.op.equals("IF IMAGE") ? found : !found;
                    if (cond) pc++;
                    else pc = (p.elseOf[pc] >= 0 ? p.elseOf[pc] : p.endOf[pc]) + 1;
                    break;
                }
                case "ELSE":
                    pc = p.endOf[pc] + 1;
                    break;
                case "TAP IMAGE": {
                    int[] at;
                    if (c.a[0].equals(lastName) && lastPos != null && SystemClock.uptimeMillis() - lastAt < 1500) {
                        at = lastPos;
                    } else {
                        at = s.findImage(c.a[0], num(c, 1, 92));
                    }
                    lastName = null;
                    lastPos = null;
                    if (at != null) s.gestureSync(new float[]{at[0]}, new float[]{at[1]}, 60);
                    pc++;
                    break;
                }
                case "WAIT IMAGE": {
                    int sim = num(c, 1, 92);
                    long end = SystemClock.uptimeMillis() + num(c, 2, 10000);
                    while (s.isScriptRunning() && SystemClock.uptimeMillis() < end
                            && s.findImage(c.a[0], sim) == null) {
                        Thread.sleep(250);
                    }
                    pc++;
                    break;
                }
                case "STOP":
                    return;
                default:
                    pc++; // perintah tak dikenal dilewati
                    break;
            }
        }
    }
}
