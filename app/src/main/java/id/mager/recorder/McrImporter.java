package id.mager.recorder;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import java.util.Locale;

/** Mengubah script Macro Recorder Windows (.mcr) menjadi script Mager Recorder. */
public class McrImporter {

    /** File paket Mager: baris pertama "#MAGER", berisi gambar + script siap pakai. */
    public static boolean isBundle(String text) {
        return text.trim().startsWith("#MAGER");
    }

    private static String convertBundle(Context ctx, String text) {
        StringBuilder out = new StringBuilder();
        for (String line : text.split("\\r?\\n")) {
            String t = line.trim();
            if (t.startsWith("#MAGER")) continue;
            if (t.toUpperCase(Locale.US).startsWith("IMAGE DATA")) {
                String[] p = t.split(":", -1);
                if (p.length >= 3) {
                    try {
                        byte[] bytes = Base64.decode(p[2].trim(), Base64.DEFAULT);
                        Bitmap b = decodeBmp(bytes);
                        if (b != null) Scripts.saveImage(ctx, p[1].trim(), b);
                    } catch (Exception ignored) { }
                }
                continue;
            }
            out.append(line).append('\n');
        }
        return out.toString();
    }

    public static String convert(Context ctx, String text, String baseName) {
        if (isBundle(text)) return convertBundle(ctx, text);
        String base = Scripts.safe(baseName);
        if (base.length() > 16) base = base.substring(0, 16);
        StringBuilder out = new StringBuilder();
        out.append("// Diimpor dari ").append(baseName).append(".mcr\n");
        out.append("// PERHATIAN: koordinat & gambar berasal dari layar PC.\n");
        out.append("// Ganti gambar pakai 📷 di panel, dan sesuaikan koordinat TAP dengan layar HP.\n\n");

        int imgNo = 0;
        boolean pending = false;
        int downX = 0, downY = 0;
        long pendingDelay = 0;
        String indent = "";

        String[] lines = text.split("\\r?\\n");
        for (String line : lines) {
            String t = line.trim();
            if (t.isEmpty()) continue;
            String[] p = t.split("\\s*:\\s*", -1);
            String op = p[0].trim().toUpperCase(Locale.US).replaceAll("\\s+", " ");

            if (op.equals("DELAY") && pending) {
                pendingDelay += parse(p, 1, 0);
                continue;
            }

            switch (op) {
                case "LABEL":
                case "GOTO":
                    out.append(indent).append(op).append(" : ").append(p.length > 1 ? p[1] : "").append('\n');
                    break;
                case "DELAY":
                    out.append(indent).append("DELAY : ").append(parse(p, 1, 0)).append('\n');
                    break;
                case "ENDIF":
                    if (indent.length() >= 2) indent = indent.substring(2);
                    out.append(indent).append("ENDIF\n");
                    break;
                case "ELSE":
                    out.append(indent.length() >= 2 ? indent.substring(2) : "").append("ELSE\n");
                    break;
                case "IF IMAGE":
                case "IF NOT IMAGE": {
                    imgNo++;
                    String name = base + "_gambar" + imgNo;
                    boolean saved = false;
                    if (p.length > 1) {
                        try {
                            byte[] bytes = Base64.decode(p[1], Base64.DEFAULT);
                            Bitmap b = decodeBmp(bytes);
                            if (b != null) saved = Scripts.saveImage(ctx, name, b);
                        } catch (Exception ignored) { }
                    }
                    int tol = parse(p, 3, 10);
                    int sim = Math.max(85, Math.min(97, 95 - tol / 10));
                    if (!saved) out.append(indent).append("// (gambar gagal dibaca, ambil ulang pakai 📷)\n");
                    out.append(indent).append(op).append(" : ").append(name).append(" : ").append(sim).append('\n');
                    indent += "  ";
                    break;
                }
                case "MOUSE": {
                    int x = parse(p, 1, 0), y = parse(p, 2, 0);
                    String act = p.length > 3 ? p[3].toLowerCase(Locale.US) : "";
                    if (act.contains("leftbuttondown")) {
                        pending = true;
                        downX = x;
                        downY = y;
                        pendingDelay = 0;
                    } else if (act.contains("leftbuttonup") && pending) {
                        long d = Math.max(50, pendingDelay);
                        if (Math.abs(x - downX) < 8 && Math.abs(y - downY) < 8) {
                            out.append(indent).append("TAP : ").append(downX).append(" : ").append(downY)
                                    .append(" : ").append(d).append('\n');
                        } else {
                            out.append(indent).append("SWIPE : ").append(downX).append(" : ").append(downY)
                                    .append(" : ").append(x).append(" : ").append(y).append(" : ").append(d).append('\n');
                        }
                        pending = false;
                        pendingDelay = 0;
                    } else if (!act.contains("move")) {
                        out.append(indent).append("// (PC) ").append(t).append('\n');
                    }
                    break;
                }
                case "KEYBOARD": {
                    String act = p.length > 2 ? p[2].toLowerCase(Locale.US) : "";
                    if (!act.contains("keyup")) {
                        out.append(indent).append("// (PC) Tombol keyboard ").append(p.length > 1 ? p[1] : "")
                                .append(" -> ganti dengan TAP tombol di layar HP\n");
                    }
                    break;
                }
                case "SWITCH TO WINDOW":
                    out.append(indent).append("// (PC) pindah ke jendela: ").append(p.length > 1 ? p[1] : "").append('\n');
                    break;
                default:
                    out.append(indent).append("// (tidak didukung) ").append(t.length() > 80 ? t.substring(0, 80) + "…" : t).append('\n');
                    break;
            }
        }
        return out.toString();
    }

    private static int parse(String[] p, int i, int def) {
        if (i >= p.length) return def;
        try {
            return Integer.parseInt(p[i].trim());
        } catch (Exception e) {
            return def;
        }
    }

    private static int le32(byte[] d, int o) {
        return (d[o] & 255) | ((d[o + 1] & 255) << 8) | ((d[o + 2] & 255) << 16) | ((d[o + 3] & 255) << 24);
    }

    private static int le16(byte[] d, int o) {
        return (d[o] & 255) | ((d[o + 1] & 255) << 8);
    }

    /** Dekoder BMP 24/32-bit sederhana (format gambar di file .mcr). */
    static Bitmap decodeBmp(byte[] d) {
        try {
            if (d.length > 54 && d[0] == 'B' && d[1] == 'M') {
                int off = le32(d, 10);
                int w = le32(d, 18);
                int hRaw = le32(d, 22);
                int bpp = le16(d, 28);
                int comp = le32(d, 30);
                if ((bpp == 24 || bpp == 32) && (comp == 0 || comp == 3) && w > 0 && hRaw != 0) {
                    boolean bottomUp = hRaw > 0;
                    int h = Math.abs(hRaw);
                    int bytes = bpp / 8;
                    int rowSize = ((w * bpp + 31) / 32) * 4;
                    int[] px = new int[w * h];
                    for (int y = 0; y < h; y++) {
                        int srcRow = bottomUp ? (h - 1 - y) : y;
                        int base = off + srcRow * rowSize;
                        for (int x = 0; x < w; x++) {
                            int i = base + x * bytes;
                            if (i + 2 >= d.length) break;
                            int b = d[i] & 255, g = d[i + 1] & 255, r = d[i + 2] & 255;
                            px[y * w + x] = 0xFF000000 | (r << 16) | (g << 8) | b;
                        }
                    }
                    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
                }
            }
        } catch (Exception ignored) { }
        return BitmapFactory.decodeByteArray(d, 0, d.length);
    }
}
