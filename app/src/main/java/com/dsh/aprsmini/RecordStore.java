package com.dsh.aprsmini;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public final class RecordStore {

    public static final String ACTION_RECORD = "com.dsh.aprsmini.RECORD_ADDED";
    private static final String PREF = "records";
    private static final String KEY = "items";
    private static final int MAX = 200;
    private static final Object LOCK = new Object();

    private RecordStore() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static void add(Context context, RecordEntry entry) {
        if (context == null || entry == null) {
            return;
        }
        Context app = context.getApplicationContext();
        synchronized (LOCK) {
            List<RecordEntry> list = load(app);
            list.add(0, entry);
            while (list.size() > MAX) {
                list.remove(list.size() - 1);
            }
            save(app, list);
        }
        try {
            Intent intent = new Intent(ACTION_RECORD);
            intent.setPackage(app.getPackageName());
            app.sendBroadcast(intent);
        } catch (RuntimeException ignored) {
        }
    }

    public static List<RecordEntry> load(Context context) {
        List<RecordEntry> out = new ArrayList<>();
        String raw = prefs(context).getString(KEY, "");
        if (raw == null || raw.isEmpty()) {
            return out;
        }
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.optJSONObject(i);
                if (o != null) {
                    out.add(RecordEntry.fromJson(o));
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static void clear(Context context) {
        prefs(context).edit().remove(KEY).apply();
    }

    private static void save(Context context, List<RecordEntry> list) {
        JSONArray array = new JSONArray();
        for (RecordEntry entry : list) {
            array.put(entry.toJson());
        }
        prefs(context).edit().putString(KEY, array.toString()).apply();
    }
}
