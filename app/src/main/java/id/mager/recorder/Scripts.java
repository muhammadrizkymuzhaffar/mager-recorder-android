package id.mager.recorder;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Penyimpanan script (.txt) dan gambar acuan (.png) di folder internal aplikasi. */
public class Scripts {

    private static File dir(Context c, String name) {
        File d = new File(c.getFilesDir(), name);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static File scriptsDir(Context c) { return dir(c, "scripts"); }
    public static File imagesDir(Context c) { return dir(c, "images"); }

    /** Nama aman untuk file: huruf, angka, _ dan -. */
    public static String safe(String n) {
        String s = n == null ? "" : n.trim().replaceAll("[^A-Za-z0-9_\\-]", "_");
        return s.isEmpty() ? "tanpa_nama" : s;
    }

    private static List<String> list(File d, String ext) {
        List<String> out = new ArrayList<>();
        File[] fs = d.listFiles();
        if (fs != null) {
            for (File f : fs) {
                String n = f.getName();
                if (n.endsWith(ext)) out.add(n.substring(0, n.length() - ext.length()));
            }
        }
        Collections.sort(out);
        return out;
    }

    public static List<String> listScripts(Context c) { return list(scriptsDir(c), ".txt"); }
    public static List<String> listImages(Context c) { return list(imagesDir(c), ".png"); }

    public static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        return bo.toByteArray();
    }

    /** Baca teks; mendukung UTF-8 dan UTF-16 (dengan BOM). */
    public static String decodeText(byte[] d) {
        if (d.length >= 2 && (d[0] & 255) == 0xFF && (d[1] & 255) == 0xFE)
            return new String(d, 2, d.length - 2, StandardCharsets.UTF_16LE);
        if (d.length >= 2 && (d[0] & 255) == 0xFE && (d[1] & 255) == 0xFF)
            return new String(d, 2, d.length - 2, StandardCharsets.UTF_16BE);
        if (d.length >= 3 && (d[0] & 255) == 0xEF && (d[1] & 255) == 0xBB && (d[2] & 255) == 0xBF)
            return new String(d, 3, d.length - 3, StandardCharsets.UTF_8);
        return new String(d, StandardCharsets.UTF_8);
    }

    public static String readScript(Context c, String name) {
        File f = new File(scriptsDir(c), safe(name) + ".txt");
        if (!f.exists()) return null;
        try (FileInputStream in = new FileInputStream(f)) {
            return decodeText(readAll(in));
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean writeScript(Context c, String name, String text) {
        try (FileOutputStream out = new FileOutputStream(new File(scriptsDir(c), safe(name) + ".txt"))) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void deleteScript(Context c, String name) {
        new File(scriptsDir(c), safe(name) + ".txt").delete();
    }

    public static Bitmap loadImage(Context c, String name) {
        File f = new File(imagesDir(c), safe(name) + ".png");
        if (!f.exists()) return null;
        return BitmapFactory.decodeFile(f.getAbsolutePath());
    }

    public static boolean saveImage(Context c, String name, Bitmap b) {
        return savePng(new File(imagesDir(c), safe(name) + ".png"), b);
    }

    public static void deleteImage(Context c, String name) {
        new File(imagesDir(c), safe(name) + ".png").delete();
    }

    public static File shotFile(Context c) {
        return new File(c.getCacheDir(), "layar_terakhir.png");
    }

    public static boolean savePng(File f, Bitmap b) {
        try (FileOutputStream out = new FileOutputStream(f)) {
            return b.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (Exception e) {
            return false;
        }
    }
}
