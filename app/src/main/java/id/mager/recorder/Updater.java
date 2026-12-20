package id.mager.recorder;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Auto update: cek versi di GitHub Releases ("latest"), unduh APK,
 * lalu pasang lewat PackageInstaller (pengguna tetap mengonfirmasi).
 */
public class Updater {

    private static final String BASE =
            "https://github.com/muhammadrizkymuzhaffar/mager-recorder-android/releases/download/latest/";
    private static volatile boolean busy;

    private static void toast(Activity a, String s) {
        a.runOnUiThread(() -> Toast.makeText(a, s, Toast.LENGTH_LONG).show());
    }

    public static int localVersion(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    public static String localName(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    private static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setInstanceFollowRedirects(true);
        con.setConnectTimeout(15000);
        con.setReadTimeout(30000);
        con.setRequestProperty("Cache-Control", "no-cache");
        int code = con.getResponseCode();
        if (code >= 300 && code < 400) { // ikuti redirect manual bila perlu
            String loc = con.getHeaderField("Location");
            con.disconnect();
            return open(loc);
        }
        if (code != 200) throw new IllegalStateException("HTTP " + code);
        return con;
    }

    /** @param silent true = hanya muncul kalau ada update (dipakai saat aplikasi dibuka). */
    public static void check(final Activity a, final boolean silent) {
        if (busy) return;
        if (!silent) toast(a, "Mengecek update…");
        new Thread(() -> {
            try {
                HttpURLConnection con = open(BASE + "version.txt");
                String txt;
                try (InputStream in = con.getInputStream()) {
                    txt = new String(Scripts.readAll(in), "UTF-8").trim();
                }
                int remote = Integer.parseInt(txt);
                int local = localVersion(a);
                if (remote <= local) {
                    if (!silent) toast(a, "Sudah versi terbaru ✓");
                    return;
                }
                a.runOnUiThread(() -> {
                    if (a.isFinishing()) return;
                    new AlertDialog.Builder(a)
                            .setTitle("🔄 Update tersedia")
                            .setMessage("Versi baru Mager Recorder sudah ada.\n\n"
                                    + "Script & gambar kamu tetap aman.\n\n"
                                    + "Kalau nanti instal diblokir, matikan sementara "
                                    + "\"Pindai aplikasi dengan Play Protect\" di Play Store → Profil → Play Protect → ⚙.")
                            .setNegativeButton("Nanti", null)
                            .setPositiveButton("Update sekarang", (d, w) -> download(a))
                            .show();
                });
            } catch (Exception e) {
                if (!silent) toast(a, "Gagal cek update: " + e.getMessage());
            }
        }).start();
    }

    private static void download(final Activity a) {
        PackageManager pm = a.getPackageManager();
        if (Build.VERSION.SDK_INT >= 26 && !pm.canRequestPackageInstalls()) {
            toast(a, "Izinkan Mager Recorder memasang aplikasi, lalu tekan Update lagi");
            try {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + a.getPackageName())));
            } catch (Exception ignored) { }
            return;
        }
        busy = true;
        toast(a, "Mengunduh update…");
        new Thread(() -> {
            PackageInstaller.Session session = null;
            try {
                HttpURLConnection con = open(BASE + "MagerRecorder.apk");
                PackageInstaller pi = pm.getPackageInstaller();
                PackageInstaller.SessionParams p =
                        new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                p.setAppPackageName(a.getPackageName());
                int id = pi.createSession(p);
                session = pi.openSession(id);
                try (InputStream in = con.getInputStream();
                     OutputStream out = session.openWrite("MagerRecorder.apk", 0, -1)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    session.fsync(out);
                }
                Intent i = new Intent(a, UpdateReceiver.class);
                int flags = PendingIntent.FLAG_UPDATE_CURRENT
                        | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                PendingIntent pend = PendingIntent.getBroadcast(a, 7, i, flags);
                session.commit(pend.getIntentSender());
                session.close();
                session = null;
                toast(a, "Menyiapkan instalasi…");
            } catch (Exception e) {
                if (session != null) session.abandon();
                toast(a, "Gagal update: " + e.getMessage());
            } finally {
                busy = false;
            }
        }).start();
    }
}
