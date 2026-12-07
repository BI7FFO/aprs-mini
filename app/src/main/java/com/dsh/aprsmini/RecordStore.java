package com.dsh.aprsmini;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Facade over {@link RecordLogStore} that keeps the old call sites working.
 *
 * <p>Records used to live in a SharedPreferences JSON array capped at 200
 * entries. They now live in per-day files under {@link RecordLogStore#root};
 * this class caches the parsed list for the process and migrates the old array
 * the first time it runs.
 */
public final class RecordStore {

    public static final String ACTION_RECORD = "com.dsh.aprsmini.RECORD_ADDED";
    private static final String PREF = "records";
    private static final String KEY = "items";
    private static final String MIGRATED = "migrated_to_log_files";
    private static final Object LOCK = new Object();

    private static List<RecordEntry> cache;
    private static String cacheRoot;
    private static boolean privateDirMigrated;

    private RecordStore() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    /** Folder that holds the log tree (year/month/day.log). */
    public static File rootDir(Context context) {
        return RecordLogStore.root(context);
    }

    public static void add(Context context, RecordEntry entry) {
        if (context == null || entry == null) {
            return;
        }
        Context app = context.getApplicationContext();
        synchronized (LOCK) {
            migrateIfNeeded(app);
            migratePrivateDir(app);
            String root = RecordLogStore.root(app).getAbsolutePath();
            if (!root.equals(cacheRoot)) {
                cache = null;
                cacheRoot = root;
            }
            RecordLogStore.append(app, entry);
            if (cache != null) {
                cache.add(0, entry);
            }
        }
        try {
            Intent intent = new Intent(ACTION_RECORD);
            intent.setPackage(app.getPackageName());
            app.sendBroadcast(intent);
        } catch (RuntimeException ignored) {
        }
    }

    /** All records, newest first. */
    public static List<RecordEntry> load(Context context) {
        if (context == null) {
            return new ArrayList<>();
        }
        Context app = context.getApplicationContext();
        synchronized (LOCK) {
            migrateIfNeeded(app);
            migratePrivateDir(app);
            String root = RecordLogStore.root(app).getAbsolutePath();
            if (cache == null || !root.equals(cacheRoot)) {
                // The permission may have been granted (or revoked) since the
                // last read, which moves the log root; reload from the new one.
                cache = RecordLogStore.loadAll(app);
                cacheRoot = root;
            }
            return new ArrayList<>(cache);
        }
    }

    public static void clear(Context context) {
        if (context == null) {
            return;
        }
        Context app = context.getApplicationContext();
        synchronized (LOCK) {
            RecordLogStore.clear(app);
            cache = new ArrayList<>();
            cacheRoot = RecordLogStore.root(app).getAbsolutePath();
            prefs(app).edit().putBoolean(MIGRATED, true).remove(KEY).apply();
        }
    }

    /** Moves records written before the Documents permission was granted. */
    private static void migratePrivateDir(Context app) {
        if (privateDirMigrated) {
            return;
        }
        privateDirMigrated = true;
        try {
            RecordLogStore.migrateFromPrivate(app);
        } catch (RuntimeException ignored) {
        }
    }

    /** Moves the legacy SharedPreferences array into the log tree, once. */
    private static void migrateIfNeeded(Context app) {
        if (app == null || cache != null) {
            return;
        }
        SharedPreferences sp = prefs(app);
        if (sp.getBoolean(MIGRATED, false)) {
            return;
        }
        String raw = sp.getString(KEY, "");
        if (raw != null && !raw.isEmpty()) {
            List<RecordEntry> legacy = new ArrayList<>();
            try {
                JSONArray array = new JSONArray(raw);
                for (int i = 0; i < array.length(); i++) {
                    JSONObject o = array.optJSONObject(i);
                    if (o != null) {
                        legacy.add(RecordEntry.fromJson(o));
                    }
                }
            } catch (Exception ignored) {
            }
            Collections.sort(legacy, (a, b) -> Long.compare(a.time, b.time));
            for (RecordEntry entry : legacy) {
                RecordLogStore.append(app, entry);
            }
        }
        sp.edit().putBoolean(MIGRATED, true).remove(KEY).apply();
    }
}
