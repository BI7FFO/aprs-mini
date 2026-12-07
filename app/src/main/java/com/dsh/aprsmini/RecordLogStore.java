package com.dsh.aprsmini;

import android.content.Context;
import android.os.Build;
import android.os.Environment;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Records on disk, one file per day: {@code <root>/yyyy/MM/dd.log}.
 *
 * <p>The root is the app's external files directory, so the tree can be opened
 * from a file manager:
 * {@code /storage/emulated/0/Android/data/com.dsh.aprsmini/files/records/2026/12/07.log}.
 * Each line is one JSON record, appended in arrival order.
 *
 * <p>Keeping records out of SharedPreferences removes the old 200-entry cap and
 * keeps the settings file small.
 */
public final class RecordLogStore {

    private static final String ROOT_DIR = "aprs-mini";
    private static final String LOG_DIR = "log";
    private static final String LEGACY_DIR = "aprs-mini_log";
    private static final String SUFFIX = ".log";
    private static final Object LOCK = new Object();

    private RecordLogStore() {
    }

    /** True when the app may write into the shared Documents folder. */
    public static boolean canUseDocuments(Context context) {
        if (Build.VERSION.SDK_INT < 30) {
            return true;
        }
        try {
            return Environment.isExternalStorageManager();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Root of the log tree: {@code /sdcard/Documents/aprs-mini/log} when the
     * all-files permission is granted, otherwise the app-private external
     * directory so recording keeps working before the grant.
     */
    public static File root(Context context) {
        Context app = context.getApplicationContext();
        if (canUseDocuments(app)) {
            File documents = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOCUMENTS);
            return new File(new File(documents, ROOT_DIR), LOG_DIR);
        }
        File base = app.getExternalFilesDir(null);
        if (base == null) {
            base = app.getFilesDir();
        }
        return new File(new File(base, ROOT_DIR), LOG_DIR);
    }

    /** Moves records written before the permission was granted. */
    public static void migrateFromPrivate(Context context) {
        Context app = context.getApplicationContext();
        if (!canUseDocuments(app)) {
            return;
        }
        File target = root(app);
        if (target.exists()) {
            return;
        }
        File documents = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOCUMENTS);
        File legacyPublic = new File(documents, LEGACY_DIR);
        if (legacyPublic.isDirectory()) {
            copyTree(legacyPublic, target);
        }
        File base = app.getExternalFilesDir(null);
        if (base == null) {
            base = app.getFilesDir();
        }
        File legacyPrivate = new File(base, LEGACY_DIR);
        if (legacyPrivate.isDirectory() && !legacyPrivate.equals(target)) {
            copyTree(legacyPrivate, target);
            deleteRecursively(legacyPrivate);
        }
    }

    private static void copyTree(File from, File to) {
        File[] children = from.listFiles();
        if (children == null) {
            return;
        }
        if (!to.isDirectory() && !to.mkdirs()) {
            return;
        }
        for (File child : children) {
            File dest = new File(to, child.getName());
            if (child.isDirectory()) {
                copyTree(child, dest);
            } else {
                copyFile(child, dest);
            }
        }
    }

    private static void copyFile(File from, File to) {
        try (FileInputStream in = new FileInputStream(from);
             FileOutputStream out = new FileOutputStream(to, true)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
            }
        } catch (IOException ignored) {
        }
    }

    /** File that holds the record with the given timestamp. */
    public static File fileFor(Context context, long time) {
        Date date = new Date(time);
        String year = new SimpleDateFormat("yyyy", Locale.US).format(date);
        String month = new SimpleDateFormat("MM", Locale.US).format(date);
        String day = new SimpleDateFormat("dd", Locale.US).format(date);
        return new File(new File(new File(root(context), year), month), day + SUFFIX);
    }

    /** Appends one record; returns false when the file cannot be written. */
    public static boolean append(Context context, RecordEntry entry) {
        if (entry == null) {
            return false;
        }
        synchronized (LOCK) {
            File file = fileFor(context, entry.time);
            File parent = file.getParentFile();
            if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                return false;
            }
            try (FileOutputStream out = new FileOutputStream(file, true)) {
                out.write((entry.toJson().toString() + "\n").getBytes(StandardCharsets.UTF_8));
                return true;
            } catch (IOException e) {
                return false;
            }
        }
    }

    /** Reads every log file, newest record first. */
    public static List<RecordEntry> loadAll(Context context) {
        List<RecordEntry> out = new ArrayList<>();
        synchronized (LOCK) {
            File root = root(context);
            File[] years = root.listFiles();
            if (years == null) {
                return out;
            }
            for (File year : years) {
                if (year == null || !year.isDirectory()) {
                    continue;
                }
                File[] months = year.listFiles();
                if (months == null) {
                    continue;
                }
                for (File month : months) {
                    if (month == null || !month.isDirectory()) {
                        continue;
                    }
                    File[] files = month.listFiles();
                    if (files == null) {
                        continue;
                    }
                    for (File file : files) {
                        if (file != null && file.isFile() && file.getName().endsWith(SUFFIX)) {
                            readFile(file, out);
                        }
                    }
                }
            }
        }
        Collections.sort(out, (a, b) -> Long.compare(b.time, a.time));
        return out;
    }

    private static void readFile(File file, List<RecordEntry> out) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }
                try {
                    out.add(RecordEntry.fromJson(new JSONObject(line)));
                } catch (Exception ignored) {
                    // Skip a damaged line instead of losing the whole file.
                }
            }
        } catch (IOException ignored) {
        }
    }

    /** Deletes the whole log tree. */
    public static void clear(Context context) {
        synchronized (LOCK) {
            deleteRecursively(root(context));
        }
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                deleteRecursively(child);
            }
        }
        file.delete();
    }
}
