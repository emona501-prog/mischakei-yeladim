package com.chaiapps.yeladim;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.core.content.FileProvider;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.plugin.WebView;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.PublicKey;
import java.security.cert.CertificateFactory;

/** עדכון מתוך האפליקציה: הורדה לתיקייה הפרטית של האפליקציה (עם התקדמות), פתיחת ההתקנה, ומחיקת קבצי עדכון ישנים */
@CapacitorPlugin(name = "Updater")
public class UpdaterPlugin extends Plugin {
    private File dir() { File d = new File(getContext().getCacheDir(), "updates"); if (!d.exists()) d.mkdirs(); return d; }

    /** מחיקת כל קבצי העדכון שכבר לא צריך */
    @PluginMethod
    public void cleanup(PluginCall call) {
        int n = 0; long bytes = 0;
        try { File[] fs = dir().listFiles(); if (fs != null) for (File f : fs) { bytes += f.length(); if (f.delete()) n++; } } catch (Exception e) { }
        JSObject r = new JSObject(); r.put("deleted", n); r.put("bytes", bytes); call.resolve(r);
    }

    @PluginMethod
    public void download(PluginCall call) {
        final String url = call.getString("url", "");
        final String ver = call.getString("version", "new").replaceAll("[^0-9a-zA-Z._-]", "");
        if (url.isEmpty()) { call.reject("no url"); return; }
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                try { File[] fs = dir().listFiles(); if (fs != null) for (File f : fs) f.delete(); } catch (Exception e) { }
                File out = new File(dir(), "mischakei-yeladim-" + ver + ".apk");
                URL u = new URL(url); int hops = 0;
                while (true) {
                    c = (HttpURLConnection) u.openConnection(); c.setInstanceFollowRedirects(false); c.setConnectTimeout(20000); c.setReadTimeout(30000);
                    int code = c.getResponseCode();
                    if (code >= 300 && code < 400 && hops++ < 6) { String loc = c.getHeaderField("Location"); c.disconnect(); u = new URL(u, loc); continue; }
                    if (code != 200) throw new Exception("http " + code);
                    break;
                }
                long total = c.getContentLengthLong(), done = 0; int lastPct = -1;
                try (InputStream in = c.getInputStream(); FileOutputStream fo = new FileOutputStream(out)) {
                    byte[] buf = new byte[65536]; int k;
                    while ((k = in.read(buf)) > 0) { fo.write(buf, 0, k); done += k;
                        int pct = total > 0 ? (int) (done * 100 / total) : -1;
                        if (pct != lastPct) { lastPct = pct; JSObject p = new JSObject(); p.put("pct", pct); p.put("done", done); p.put("total", total); notifyListeners("progress", p); } }
                }
                JSObject r = new JSObject(); r.put("path", out.getAbsolutePath()); r.put("size", out.length()); call.resolve(r);
            } catch (Exception e) { call.reject("download failed: " + e.getMessage()); }
            finally { if (c != null) try { c.disconnect(); } catch (Exception e) { } }
        }).start();
    }

    // ---------- עדכון תוכן המשחק בתוך האפליקציה, בלי התקנה ----------
    /** עולה באחד רק כשמשתנה הקוד של אנדרואיד עצמו. עדכון שדורש מספר גבוה יותר מגיע כקובץ התקנה */
    static final int NATIVE = 1;
    private static final String PREFS = "yeladim_web";

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    private static SharedPreferences capPrefs(Context c) { return c.getSharedPreferences(WebView.WEBVIEW_PREFS_NAME, Context.MODE_PRIVATE); }
    private static File webRoot(Context c) { File d = new File(c.getFilesDir(), "web"); if (!d.exists()) d.mkdirs(); return d; }

    /** נקרא לפני פתיחת המשחק: אם עדכון נפתח פעם אחת ולא דיווח שהוא תקין, חוזרים לגרסה שהותקנה */
    static void guard(Context c) {
        try {
            SharedPreferences p = prefs(c);
            String pending = p.getString("pending", "");
            if (pending.isEmpty()) return;
            int tries = p.getInt("tries", 0);
            if (tries >= 1) {
                capPrefs(c).edit().putString(WebView.CAP_SERVER_PATH, "").commit();
                p.edit().putString("pending", "").putString("bad", pending).putInt("tries", 0).commit();
            } else {
                p.edit().putInt("tries", tries + 1).commit();
            }
        } catch (Exception e) { }
    }

    @PluginMethod
    public void info(PluginCall call) {
        JSObject r = new JSObject();
        r.put("native", NATIVE);
        r.put("bad", prefs(getContext()).getString("bad", ""));
        call.resolve(r);
    }

    /** המשחק עלה תקין: מאשרים את הגרסה ומוחקים גרסאות תוכן ישנות */
    @PluginMethod
    public void ready(PluginCall call) {
        try {
            Context c = getContext();
            prefs(c).edit().putString("pending", "").putInt("tries", 0).commit();
            String cur = capPrefs(c).getString(WebView.CAP_SERVER_PATH, "");
            File[] fs = webRoot(c).listFiles();
            if (fs != null) for (File f : fs) if (!f.getCanonicalPath().equals(cur)) WebBundle.delete(f);
        } catch (Exception e) { }
        call.resolve();
    }

    /** מוריד חבילת תוכן, מאמת את החתימה, ומכין אותה. now=true טוען אותה מיד */
    @PluginMethod
    public void web(PluginCall call) {
        final String url = call.getString("url", ""), sigUrl = call.getString("sig", "");
        final String ver = call.getString("version", "").replaceAll("[^0-9.]", "");
        if (url.isEmpty() || sigUrl.isEmpty() || ver.isEmpty()) { call.reject("missing"); return; }
        new Thread(() -> {
            File zip = new File(dir(), "web.zip"), sig = new File(dir(), "web.sig");
            File out = new File(webRoot(getContext()), ver + "-" + System.currentTimeMillis());
            try {
                fetch(url, zip);
                fetch(sigUrl, sig);
                if (!WebBundle.verify(zip, WebBundle.bytes(sig), appKey())) throw new Exception("bad signature");
                WebBundle.unzip(zip, out);
                if (!new File(out, "index.html").exists()) throw new Exception("no index");
                if (!ver.equals(new JSONObject(WebBundle.text(new File(out, "version.json"))).optString("version"))) throw new Exception("version mismatch");
                JSObject r = new JSObject();
                r.put("path", out.getAbsolutePath());
                call.resolve(r);
            } catch (Exception e) {
                WebBundle.delete(out);
                call.reject("web update failed: " + e.getMessage());
            } finally { zip.delete(); sig.delete(); }
        }).start();
    }

    @PluginMethod
    public void apply(PluginCall call) {
        try {
            Context c = getContext();
            final String path = new File(call.getString("path", "")).getCanonicalPath();
            boolean now = Boolean.TRUE.equals(call.getBoolean("now", false));
            if (!path.startsWith(webRoot(c).getCanonicalPath() + File.separator) || !new File(path, "index.html").exists()) { call.reject("bad path"); return; }
            prefs(c).edit().putString("pending", call.getString("version", "?")).putInt("tries", now ? 1 : 0).commit();
            capPrefs(c).edit().putString(WebView.CAP_SERVER_PATH, path).commit();
            call.resolve();
            if (now) getBridge().getActivity().runOnUiThread(() -> getBridge().setServerBasePath(path));
        } catch (Exception e) { call.reject("apply failed: " + e.getMessage()); }
    }

    private void fetch(String url, File out) throws Exception {
        URL u = new URL(url);
        for (int hops = 0; ; hops++) {
            HttpURLConnection c = (HttpURLConnection) u.openConnection();
            try {
                c.setInstanceFollowRedirects(false); c.setConnectTimeout(20000); c.setReadTimeout(30000);
                int code = c.getResponseCode();
                if (code >= 300 && code < 400 && hops < 6) { u = new URL(u, c.getHeaderField("Location")); continue; }
                if (code != 200) throw new Exception("http " + code);
                long done = 0;
                try (InputStream in = c.getInputStream(); FileOutputStream fo = new FileOutputStream(out)) {
                    byte[] b = new byte[65536]; int k;
                    while ((k = in.read(b)) > 0) { done += k; if (done > WebBundle.MAX) throw new Exception("too big"); fo.write(b, 0, k); }
                }
                return;
            } finally { c.disconnect(); }
        }
    }

    /** המפתח הציבורי שבו נחתמה האפליקציה המותקנת */
    @SuppressWarnings("deprecation")
    private PublicKey appKey() throws Exception {
        PackageManager pm = getContext().getPackageManager();
        String n = getContext().getPackageName();
        android.content.pm.Signature[] s = Build.VERSION.SDK_INT >= 28
            ? pm.getPackageInfo(n, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo.getApkContentsSigners()
            : pm.getPackageInfo(n, PackageManager.GET_SIGNATURES).signatures;
        return CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(s[0].toByteArray())).getPublicKey();
    }

    @PluginMethod
    public void install(PluginCall call) {
        try {
            Context ctx = getContext();
            if (Build.VERSION.SDK_INT >= 26 && !ctx.getPackageManager().canRequestPackageInstalls()) {
                Intent s = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.getPackageName()));
                s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); ctx.startActivity(s);
                JSObject r = new JSObject(); r.put("needPermission", true); call.resolve(r); return;
            }
            File f = new File(call.getString("path", ""));
            if (!f.exists()) { call.reject("file missing"); return; }
            Uri uri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".fileprovider", f);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            JSObject r = new JSObject(); r.put("ok", true); call.resolve(r);
        } catch (Exception e) { call.reject("install failed: " + e.getMessage()); }
    }
}
