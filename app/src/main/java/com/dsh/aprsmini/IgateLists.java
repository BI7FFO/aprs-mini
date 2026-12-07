package com.dsh.aprsmini;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Whitelist/blacklist files under Documents/aprs-mini/黑白名单. */
final class IgateLists {

    private static final String ROOT = "aprs-mini";
    private static final String DIR = "黑白名单";
    private static final String WHITE = "白名单.txt";
    private static final String BLACK = "黑名单.txt";
    private static final Map<String, Cached> CACHE = new HashMap<>();

    private IgateLists() {
    }

    static File dir(Context context) {
        Context app = context.getApplicationContext();
        if (RecordLogStore.canUseDocuments(app)) {
            return new File(new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOCUMENTS), ROOT), DIR);
        }
        File base = app.getExternalFilesDir(null);
        return new File(base == null ? app.getFilesDir() : base, ROOT + "/" + DIR);
    }

    static void ensureFiles(Context context) {
        File dir = dir(context);
        if (!dir.isDirectory() && !dir.mkdirs()) {
            return;
        }
        ensure(new File(dir, WHITE), header("白名单", "只有列表内的发信台消息允许转发到 RF。"));
        ensure(new File(dir, BLACK), header("黑名单", "列表内的发信台消息不会转发到 RF。"));
    }

    private static String header(String title, String what) {
        return "# APRS iGate " + title + "\n"
                + "# " + what + "\n"
                + "# 一行一个呼号，可写 BI7FFO 或 BI7FFO-5；空行忽略。\n"
                + "# 以 # 或 ; 开头的行是注释。\n"
                + "# 白名单为空时不会转发任何消息；黑名单为空时不做排除。\n";
    }

    private static void ensure(File file, String header) {
        if (file.isFile() && file.length() > 0) {
            return;
        }
        try (FileOutputStream out = new FileOutputStream(file, false)) {
            out.write(header.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
        }
    }

    static boolean allow(Context context, String source) {
        String key = normalize(source);
        if (Prefs.igateWhitelist(Prefs.sp(context))) {
            return read(context, WHITE).contains(key);
        }
        if (Prefs.igateBlacklist(Prefs.sp(context))) {
            return !read(context, BLACK).contains(key);
        }
        return true;
    }

    static void openFolder(Context context) {
        ensureFiles(context);
        File dir = dir(context);
        if (RecordLogStore.canUseDocuments(context)) {
            Uri uri = DocumentsContract.buildDocumentUri(
                    "com.android.externalstorage.documents",
                    "primary:Documents/" + ROOT + "/" + DIR);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "vnd.android.document/directory");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try {
                context.startActivity(intent);
                return;
            } catch (Exception ignored) {
            }
        }
        Toast.makeText(context, "名单目录：" + dir.getAbsolutePath(),
                Toast.LENGTH_LONG).show();
    }

    private static Set<String> read(Context context, String name) {
        ensureFiles(context);
        File file = new File(dir(context), name);
        long modified = file.lastModified();
        synchronized (CACHE) {
            Cached cached = CACHE.get(name);
            if (cached != null && cached.modified == modified
                    && cached.length == file.length()) {
                return cached.values;
            }
        }
        Set<String> values = new HashSet<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new java.io.FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#") || line.startsWith(";")) {
                    continue;
                }
                int hash = line.indexOf('#');
                if (hash >= 0) {
                    line = line.substring(0, hash).trim();
                }
                if (!line.isEmpty()) {
                    values.add(normalize(line));
                }
            }
        } catch (Exception ignored) {
        }
        Set<String> immutable = Collections.unmodifiableSet(values);
        synchronized (CACHE) {
            CACHE.put(name, new Cached(modified, file.length(), immutable));
        }
        return immutable;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.US);
    }

    private static final class Cached {
        final long modified;
        final long length;
        final Set<String> values;

        Cached(long modified, long length, Set<String> values) {
            this.modified = modified;
            this.length = length;
            this.values = values;
        }
    }
}
