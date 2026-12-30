package com.chaiapps.yeladim;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.PublicKey;
import java.security.Signature;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** חבילת עדכון של תוכן המשחק: בדיקת חתימה ופתיחה. בלי תלות באנדרואיד, כדי שאפשר לבדוק אותה בנפרד */
final class WebBundle {
    static final long MAX = 80L * 1024 * 1024;

    private WebBundle() { }

    /** רק חבילה שנחתמה במפתח של האפליקציה עצמה מתקבלת */
    static boolean verify(File zip, byte[] sig, PublicKey key) throws Exception {
        Signature s = Signature.getInstance("SHA256withRSA");
        s.initVerify(key);
        try (InputStream in = new FileInputStream(zip)) {
            byte[] b = new byte[65536];
            int k;
            while ((k = in.read(b)) > 0) s.update(b, 0, k);
        }
        return s.verify(sig);
    }

    static void unzip(File zip, File dir) throws IOException {
        String root = dir.getCanonicalPath() + File.separator;
        long total = 0;
        try (ZipInputStream z = new ZipInputStream(new BufferedInputStream(new FileInputStream(zip)))) {
            ZipEntry e;
            byte[] b = new byte[65536];
            while ((e = z.getNextEntry()) != null) {
                File f = new File(dir, e.getName());
                if (!(f.getCanonicalPath() + File.separator).startsWith(root)) throw new IOException("bad path");
                if (e.isDirectory()) { f.mkdirs(); continue; }
                f.getParentFile().mkdirs();
                try (FileOutputStream o = new FileOutputStream(f)) {
                    int k;
                    while ((k = z.read(b)) > 0) {
                        total += k;
                        if (total > MAX) throw new IOException("too big");
                        o.write(b, 0, k);
                    }
                }
            }
        }
    }

    static String text(File f) throws IOException { return new String(bytes(f), "UTF-8"); }

    static byte[] bytes(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int k;
            while ((k = in.read(b)) > 0) o.write(b, 0, k);
            return o.toByteArray();
        }
    }

    static void delete(File f) {
        File[] c = f.listFiles();
        if (c != null) for (File x : c) delete(x);
        f.delete();
    }
}
