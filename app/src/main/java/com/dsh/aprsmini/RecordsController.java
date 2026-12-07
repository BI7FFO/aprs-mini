package com.dsh.aprsmini;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.net.Uri;
import android.os.Handler;
import android.text.Layout;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Records page: filtering, searching, and paged rendering.
 *
 * <p>The page opens with a loading line, then loads, filters and lays out the
 * records on one low-priority worker, appending 20 entries per batch. The UI
 * thread never parses the JSON or builds the long Spannable.
 *
 * <p>Cross-page actions go through {@link Host}: replying from a record switches
 * to the compose page and fills the addressee in.
 */
final class RecordsController {

    interface Host {
        boolean isRecordsPageVisible();

        void openSendTo(String call);
    }

    private final Activity activity;
    private final SharedPreferences prefs;
    private final Handler main;
    private final Host host;

    private final ExecutorService recordsExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "aprs-records");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });

    private volatile int recordsGeneration;
    private Future<?> recordsTask;
    private ScrollView recordsScrollView;
    private RecordFilterSnapshot recordsSnapshot;
    private final List<RecordEntry> recordsFiltered = new ArrayList<>();
    private static final int DISPLAY_LIMIT = 50;

    private final List<Integer> recordStartOffsets = new ArrayList<>();
    private int recordsRendered;
    private boolean recordsUserScrolled;
    private boolean recordsResetScrollOnApply;
    private String recordsSearchQuery = "";

    private TextView recordsContainer;
    private TextView btnClearRecords;
    private TextView btnSearchRecords;
    private TextView btnOpenRecordsDir;
    private TextView tvRecordsDirHint;
    private TextView btnClearSearchRecords;
    private TextView recordsFilterStatus;
    private CheckBox cbRecordsAudio;
    private CheckBox cbRecordsNetwork;
    private CheckBox cbRecordsDirected;
    private CheckBox cbRecordsPosition;
    private CheckBox cbRecordsReceived;
    private CheckBox cbRecordsSent;

    RecordsController(Activity activity, SharedPreferences prefs, Handler main, Host host) {
        this.activity = activity;
        this.prefs = prefs;
        this.main = main;
        this.host = host;
        recordsScrollView = activity.findViewById(R.id.page_records);
        recordsContainer = activity.findViewById(R.id.records_container);
        btnClearRecords = activity.findViewById(R.id.btn_clear_records);
        btnSearchRecords = activity.findViewById(R.id.btn_search_records);
        btnOpenRecordsDir = activity.findViewById(R.id.btn_open_records_dir);
        tvRecordsDirHint = activity.findViewById(R.id.tv_records_dir_hint);
        btnClearSearchRecords = activity.findViewById(R.id.btn_clear_search_records);
        recordsFilterStatus = activity.findViewById(R.id.tv_records_filter_status);
        cbRecordsAudio = activity.findViewById(R.id.cb_records_audio);
        cbRecordsNetwork = activity.findViewById(R.id.cb_records_network);
        cbRecordsDirected = activity.findViewById(R.id.cb_records_directed);
        cbRecordsPosition = activity.findViewById(R.id.cb_records_position);
        cbRecordsReceived = activity.findViewById(R.id.cb_records_received);
        cbRecordsSent = activity.findViewById(R.id.cb_records_sent);
    }

    /** Wires the scroll listener and the page's buttons/filters. */
    void bind() {
        if (recordsScrollView != null) {
            recordsScrollView.setOnScrollChangeListener((v, scrollX, scrollY, oldX, oldY) -> {
                if (scrollY != oldY) {
                    recordsUserScrolled = true;
                }
            });
        }
        btnClearRecords.setOnClickListener(v -> new AlertDialog.Builder(activity)
                .setTitle("清空记录")
                .setMessage("确定清空所有收信记录？此操作无法撤销。")
                .setPositiveButton("清空", (d, which) -> {
                    RecordStore.clear(activity);
                    refreshRecords();
                    Toast.makeText(activity, "收信记录已清空", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("取消", null)
                .show());
        btnSearchRecords.setOnClickListener(v -> showRecordsSearchDialog());
        refreshFolderSection();
        btnClearSearchRecords.setOnClickListener(v -> {
            if (recordsSearchQuery.isEmpty()) {
                Toast.makeText(activity, "当前没有搜索条件", Toast.LENGTH_SHORT).show();
                return;
            }
            recordsSearchQuery = "";
            refreshRecords(true);
            Toast.makeText(activity, "已清空搜索", Toast.LENGTH_SHORT).show();
        });
        View.OnClickListener recordsFilterListener = v -> refreshRecords(true);
        cbRecordsAudio.setOnClickListener(recordsFilterListener);
        cbRecordsNetwork.setOnClickListener(recordsFilterListener);
        cbRecordsDirected.setOnClickListener(recordsFilterListener);
        cbRecordsPosition.setOnClickListener(recordsFilterListener);
        cbRecordsReceived.setOnClickListener(recordsFilterListener);
        cbRecordsSent.setOnClickListener(recordsFilterListener);
    }

    /** Re-renders the folder hint and decides what the button does. */
    void refreshFolderSection() {
        if (btnOpenRecordsDir == null) {
            return;
        }
        boolean canWrite = RecordLogStore.canUseDocuments(activity);
        String path = RecordStore.rootDir(activity).getAbsolutePath();
        if (tvRecordsDirHint != null) {
            tvRecordsDirHint.setText(canWrite
                    ? "记录目录：" + path + "（按年/月/日分文件，每行一条 JSON）"
                    : "记录暂存在应用目录：" + path
                    + "。授权“所有文件访问”后会改写到 Documents/aprs-mini_log。");
        }
        btnOpenRecordsDir.setText(canWrite ? "打开记录文件夹" : "授权写入 Documents");
        btnOpenRecordsDir.setOnClickListener(v -> {
            if (RecordLogStore.canUseDocuments(activity)) {
                openRecordsFolder();
            } else {
                requestDocumentsPermission();
            }
        });
    }

    /** Asks the system for the all-files access this app needs for Documents. */
    private void requestDocumentsPermission() {
        if (android.os.Build.VERSION.SDK_INT < 30) {
            refreshFolderSection();
            return;
        }
        try {
            Intent intent = new Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(intent);
        } catch (Exception e) {
            try {
                activity.startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            } catch (Exception ignored) {
                Toast.makeText(activity, "无法打开权限设置，请手动到系统设置授权",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    /** Called from the activity's onResume: permission may have changed. */
    void onResume() {
        refreshFolderSection();
        if (host.isRecordsPageVisible()) {
            refreshRecords();
        }
    }

    /** Opens the per-day log folder in a file manager, or shows its path. */
    private void openRecordsFolder() {
        File root = RecordStore.rootDir(activity);
        String absolute = root.getAbsolutePath();
        Uri uri = folderUri(absolute);
        if (uri != null) {
            // Package visibility (Android 11+) can hide the file manager from an
            // implicit VIEW intent, so try the known ones explicitly first.
            String[] managers = {
                    "com.google.android.documentsui",
                    "com.android.documentsui",
                    "com.coloros.filemanager",
                    "com.android.filemanager"
            };
            for (String manager : managers) {
                Intent explicit = new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "vnd.android.document/directory")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        .setPackage(manager);
                try {
                    activity.startActivity(explicit);
                    return;
                } catch (Exception ignored) {
                }
            }
            try {
                activity.startActivity(new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "vnd.android.document/directory")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                return;
            } catch (Exception ignored) {
            }
        }
        new AlertDialog.Builder(activity)
                .setTitle("记录目录")
                .setMessage(absolute)
                .setPositiveButton("复制路径", (d, w) -> {
                    android.content.ClipboardManager cm =
                            (android.content.ClipboardManager) activity.getSystemService(
                                    android.content.Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(android.content.ClipData.newPlainText(
                                "records", absolute));
                        Toast.makeText(activity, "路径已复制", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    /** Turns /storage/emulated/0/... into an external-storage document URI. */
    private Uri folderUri(String absolute) {
        String remainder = null;
        String[] prefixes = {"/storage/emulated/0/", "/sdcard/"};
        for (String prefix : prefixes) {
            if (absolute.startsWith(prefix)) {
                remainder = absolute.substring(prefix.length());
                break;
            }
        }
        if (remainder == null) {
            return null;
        }
        try {
            return DocumentsContract.buildDocumentUri(
                    "com.android.externalstorage.documents", "primary:" + remainder);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Jumps the records list back to the newest entry. */
    void scrollToTop() {
        if (recordsScrollView != null) {
            recordsScrollView.smoothScrollTo(0, 0);
        }
    }

    /** Leaving the page drops any pending render. */
    void cancelPending() {
        recordsGeneration++;
        if (recordsTask != null) {
            recordsTask.cancel(true);
            recordsTask = null;
        }
    }

    /** Stops the worker; called from the activity's onDestroy. */
    void shutdown() {
        cancelPending();
        recordsExecutor.shutdownNow();
    }

    /**
     * Shows the records page immediately with a loading line, then loads,
     * filters and lays out the records on one low-priority worker.  The UI
     * thread is never asked to parse the JSON or build the long Spannable.
     */
    void refreshRecords() {
        refreshRecords(false);
    }

    void refreshRecords(boolean resetScroll) {
        if (recordsContainer == null || !host.isRecordsPageVisible()) {
            return;
        }
        recordsResetScrollOnApply = resetScroll;
        final int generation = ++recordsGeneration;
        if (recordsTask != null) {
            recordsTask.cancel(true);
        }
        if (recordsRendered == 0 || recordsContainer.getText().length() == 0) {
            recordsContainer.setTextColor(activity.getColor(R.color.muted));
            recordsContainer.setText("正在加载记录…");
        }
        recordsFiltered.clear();
        recordStartOffsets.clear();
        recordsRendered = 0;
        recordsUserScrolled = false;
        if (recordsFilterStatus != null) {
            recordsFilterStatus.setText("正在加载记录…");
        }
        final RecordFilterSnapshot snapshot = new RecordFilterSnapshot(
                cbRecordsAudio.isChecked(),
                cbRecordsNetwork.isChecked(),
                cbRecordsDirected.isChecked(),
                cbRecordsPosition.isChecked(),
                cbRecordsReceived.isChecked(),
                cbRecordsSent.isChecked(),
                recordsSearchQuery.trim().toLowerCase(Locale.US),
                AprsPacket.normalizeCallsign(
                        AprsPacket.source(Prefs.callsign(prefs), Prefs.ssidText(prefs))),
                activity.getColor(R.color.ink),
                activity.getColor(R.color.muted),
                activity.getColor(R.color.green),
                activity.getColor(R.color.amber));
        recordsSnapshot = snapshot;
        recordsTask = recordsExecutor.submit(() -> {
            RecordRenderResult result = loadRecordsForDisplay(snapshot, generation);
            if (result == null) {
                return;
            }
            main.post(() -> applyRecordsResult(result, generation));
        });
    }

    private RecordRenderResult loadRecordsForDisplay(RecordFilterSnapshot snapshot,
                                                     int generation) {
        List<RecordEntry> all = RecordStore.load(activity);
        if (Thread.currentThread().isInterrupted() || generation != recordsGeneration) {
            return null;
        }
        List<RecordEntry> list = new ArrayList<>();
        if (snapshot.anySelected() && snapshot.anyDirection()) {
            int index = 0;
            for (RecordEntry entry : all) {
                if ((index++ & 15) == 0) {
                    Thread.yield();
                    if (Thread.currentThread().isInterrupted()
                            || generation != recordsGeneration) {
                        return null;
                    }
                }
                boolean own = !snapshot.ownSource.isEmpty()
                        && snapshot.ownSource.equals(
                        AprsPacket.normalizeCallsign(entry.from));
                if (own && !snapshot.sent) {
                    continue;
                }
                if (!own && !snapshot.received) {
                    continue;
                }
                if (!recordMatchesDisplay(entry, snapshot)) {
                    continue;
                }
                if (!snapshot.query.isEmpty()
                        && !recordSearchText(entry).contains(snapshot.query)) {
                    continue;
                }
                list.add(entry);
            }
        }
        if (all.isEmpty()) {
            return new RecordRenderResult(RecordRenderResult.MODE_EMPTY_ALL,
                    Collections.emptyList(), 0);
        }
        if (!snapshot.anySelected()) {
            return new RecordRenderResult(RecordRenderResult.MODE_NO_CONTENT,
                    Collections.emptyList(), all.size());
        }
        if (!snapshot.anyDirection()) {
            return new RecordRenderResult(RecordRenderResult.MODE_NO_DIRECTION,
                    Collections.emptyList(), all.size());
        }
        if (list.isEmpty()) {
            return new RecordRenderResult(RecordRenderResult.MODE_NO_MATCH,
                    Collections.emptyList(), all.size());
        }
        return new RecordRenderResult(RecordRenderResult.MODE_DATA,
                list, all.size());
    }

    private void applyRecordsResult(RecordRenderResult result, int generation) {
        if (generation != recordsGeneration || !host.isRecordsPageVisible()
                || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        int targetScroll = recordsResetScrollOnApply || recordsScrollView == null
                ? 0 : recordsScrollView.getScrollY();
        recordsFiltered.clear();
        if (result.entries != null) {
            recordsFiltered.addAll(result.entries);
        }
        recordStartOffsets.clear();
        recordsRendered = 0;
        recordsUserScrolled = false;
        updateRecordsFilterStatus(result.shown(), result.total);
        if (result.mode == RecordRenderResult.MODE_EMPTY_ALL) {
            recordsContainer.setTextColor(activity.getColor(R.color.muted));
            recordsContainer.setText("暂无记录。音频收到并解析成功的 APRS 信号，或网络收到发给本机呼号-SSID 的定向消息，会显示在这里。");
            restoreRecordsScroll(targetScroll);
            return;
        }
        if (result.mode == RecordRenderResult.MODE_NO_CONTENT) {
            recordsContainer.setTextColor(activity.getColor(R.color.muted));
            recordsContainer.setText("四个内容选项都未勾选，记录已隐藏。勾选音频、网络、定向消息或位置后再查看。");
            restoreRecordsScroll(targetScroll);
            return;
        }
        if (result.mode == RecordRenderResult.MODE_NO_DIRECTION) {
            recordsContainer.setTextColor(activity.getColor(R.color.muted));
            recordsContainer.setText("收取和发送都未勾选，记录已隐藏。勾选后再查看。");
            restoreRecordsScroll(targetScroll);
            return;
        }
        if (result.mode == RecordRenderResult.MODE_NO_MATCH) {
            recordsContainer.setTextColor(activity.getColor(R.color.muted));
            recordsContainer.setText("没有符合当前搜索或显示条件的记录。");
            restoreRecordsScroll(targetScroll);
            return;
        }
        recordsContainer.setTextColor(activity.getColor(R.color.ink));
        recordsContainer.setText("");
        recordsContainer.setMovementMethod(LinkMovementMethod.getInstance());
        appendRecordBatch();
        restoreRecordsScroll(targetScroll);
    }

    private void restoreRecordsScroll(int targetY) {
        if (recordsScrollView == null) {
            return;
        }
        recordsScrollView.post(() -> {
            int max = 0;
            if (recordsScrollView.getChildCount() > 0) {
                max = Math.max(0, recordsScrollView.getChildAt(0).getHeight()
                        - recordsScrollView.getHeight());
            }
            recordsScrollView.scrollTo(0, Math.max(0, Math.min(targetY, max)));
        });
    }

    private void appendRecordBatch() {
        if (recordsSnapshot == null || recordsRendered >= recordsFiltered.size()) {
            return;
        }
        int start = recordsRendered;
        int end = Math.min(start + DISPLAY_LIMIT, recordsFiltered.size());
        int base = recordsContainer.length();
        List<Integer> localStarts = new ArrayList<>();
        SpannableStringBuilder block = buildRecordsBlock(start, end, localStarts);
        for (int i = 0; i < localStarts.size(); i++) {
            recordStartOffsets.add(base + localStarts.get(i));
        }
        recordsContainer.append(block);
        recordsRendered = end;
    }

    private SpannableStringBuilder buildRecordsBlock(int start, int end,
                                                     List<Integer> localStarts) {
        SimpleDateFormat fmt = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA);
        SpannableStringBuilder text = new SpannableStringBuilder();
        for (int i = start; i < end; i++) {
            RecordEntry entry = recordsFiltered.get(i);
            final String replyTo = AprsPacket.normalizeCallsign(entry.from);
            boolean own = !recordsSnapshot.ownSource.isEmpty()
                    && recordsSnapshot.ownSource.equals(
                    AprsPacket.normalizeCallsign(entry.from));
            int itemStart = text.length();
            localStarts.add(itemStart);
            text.append(entry.transport).append(" · ").append(entry.type)
                    .append(" · ").append(fmt.format(new Date(entry.time)));
            text.setSpan(new ForegroundColorSpan(own
                            ? recordsSnapshot.amberColor : recordsSnapshot.greenColor),
                    itemStart, text.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.setSpan(new StyleSpan(android.graphics.Typeface.BOLD),
                    itemStart, text.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.append("\n发信：").append(entry.from);
            if (entry.to != null && !entry.to.isEmpty()) {
                text.append("   收信：").append(entry.to);
            }
            if (entry.hasPosition) {
                text.append("\n位置：")
                        .append(String.format(Locale.US, "%.6f, %.6f",
                                entry.lat, entry.lon));
            }
            if (entry.comment != null && !entry.comment.isEmpty()) {
                text.append("\n备注：").append(entry.comment);
            }
            if (entry.message != null && !entry.message.isEmpty()) {
                text.append("\n消息：").append(entry.message);
            }
            if (entry.raw != null && !entry.raw.isEmpty()) {
                text.append("\n原始：").append(entry.raw);
            }
            text.append("\n\n");
            text.setSpan(new ClickableSpan() {
                @Override
                public void onClick(View widget) {
                    host.openSendTo(replyTo);
                }

                @Override
                public void updateDrawState(TextPaint ds) {
                    ds.setUnderlineText(false);
                }
            }, itemStart, text.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return text;
    }

    private int findRecordIndex(List<Integer> starts, int charOffset) {
        int low = 0;
        int high = starts.size() - 1;
        int answer = -1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            if (starts.get(mid) <= charOffset) {
                answer = mid;
                low = mid + 1;
            } else {
                high = mid - 1;
            }
        }
        return answer;
    }

    private void showRecordsSearchDialog() {
        EditText input = new EditText(activity);
        input.setSingleLine(true);
        input.setText(recordsSearchQuery);
        input.setSelection(input.getText().length());
        input.setHint("输入任意文本");
        input.setPadding(dp(20), dp(8), dp(20), dp(8));
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("搜索记录")
                .setView(input)
                .setPositiveButton("搜索", (d, which) -> {
                    recordsSearchQuery = input.getText().toString().trim();
                    refreshRecords(true);
                })
                .setNeutralButton("清除", (d, which) -> {
                    recordsSearchQuery = "";
                    refreshRecords(true);
                })
                .setNegativeButton("取消", null)
                .create();
        dialog.setOnShowListener(d -> input.postDelayed(() -> {
            input.requestFocus();
            InputMethodManager imm = (InputMethodManager)
                    activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
            }
        }, 100));
        dialog.show();
    }

    private boolean recordMatchesDisplay(RecordEntry entry,
                                         RecordFilterSnapshot snapshot) {
        String transport = entry.transport == null
                ? "" : entry.transport.toLowerCase(Locale.US);
        String type = entry.type == null ? "" : entry.type;
        boolean audio = transport.contains("音频") || transport.contains("audio");
        boolean network = transport.contains("网络") || transport.contains("network");
        boolean directed = type.contains("定向");
        boolean position = entry.hasPosition || type.contains("位置");
        return (snapshot.audio && audio)
                || (snapshot.network && network)
                || (snapshot.directed && directed)
                || (snapshot.position && position);
    }

    private String recordSearchText(RecordEntry entry) {
        StringBuilder b = new StringBuilder();
        b.append(entry.transport).append(' ')
                .append(entry.type).append(' ')
                .append(entry.from).append(' ')
                .append(entry.to).append(' ')
                .append(entry.comment).append(' ')
                .append(entry.message).append(' ')
                .append(entry.raw);
        if (entry.time > 0) {
            b.append(' ').append(new SimpleDateFormat(
                    "MM-dd HH:mm:ss", Locale.CHINA).format(new Date(entry.time)));
        }
        if (entry.hasPosition) {
            b.append(' ').append(String.format(Locale.US, "%.6f %.6f",
                    entry.lat, entry.lon));
        }
        return b.toString().toLowerCase(Locale.US);
    }

    private void updateRecordsFilterStatus(int shown, int total) {
        if (recordsFilterStatus == null) {
            return;
        }
        StringBuilder selected = new StringBuilder();
        if (cbRecordsAudio.isChecked()) {
            selected.append("音频");
        }
        if (cbRecordsNetwork.isChecked()) {
            if (selected.length() > 0) selected.append('、');
            selected.append("网络");
        }
        if (cbRecordsDirected.isChecked()) {
            if (selected.length() > 0) selected.append('、');
            selected.append("定向消息");
        }
        if (cbRecordsPosition.isChecked()) {
            if (selected.length() > 0) selected.append('、');
            selected.append("位置");
        }
        if (cbRecordsReceived.isChecked()) {
            if (selected.length() > 0) selected.append('、');
            selected.append("收取");
        }
        if (cbRecordsSent.isChecked()) {
            if (selected.length() > 0) selected.append('、');
            selected.append("发送");
        }
        String prefix;
        if (selected.length() == 0) {
            prefix = "显示：未选择内容";
        } else if (cbRecordsAudio.isChecked() && cbRecordsNetwork.isChecked()
                && cbRecordsDirected.isChecked() && cbRecordsPosition.isChecked()
                && cbRecordsReceived.isChecked() && cbRecordsSent.isChecked()) {
            prefix = "显示：全部内容";
        } else {
            prefix = "显示：" + selected;
        }
        StringBuilder status = new StringBuilder(prefix);
        if (!recordsSearchQuery.isEmpty()) {
            status.append(" · 搜索：").append(recordsSearchQuery);
        }
        status.append(" · 共 ").append(total).append(" 条");
        if (shown < total) {
            status.append("，匹配 ").append(shown).append(" 条");
        }
        if (shown > DISPLAY_LIMIT) {
            status.append("，显示最新 ").append(DISPLAY_LIMIT).append(" 条");
        }
        recordsFilterStatus.setText(status.toString());
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static final class RecordFilterSnapshot {
        final boolean audio;
        final boolean network;
        final boolean directed;
        final boolean position;
        final boolean received;
        final boolean sent;
        final String query;
        final String ownSource;
        final int inkColor;
        final int mutedColor;
        final int greenColor;
        final int amberColor;

        RecordFilterSnapshot(boolean audio, boolean network, boolean directed,
                             boolean position, boolean received, boolean sent,
                             String query, String ownSource,
                             int inkColor, int mutedColor,
                             int greenColor, int amberColor) {
            this.audio = audio;
            this.network = network;
            this.directed = directed;
            this.position = position;
            this.received = received;
            this.sent = sent;
            this.query = query;
            this.ownSource = ownSource;
            this.inkColor = inkColor;
            this.mutedColor = mutedColor;
            this.greenColor = greenColor;
            this.amberColor = amberColor;
        }

        boolean anySelected() {
            return audio || network || directed || position;
        }

        boolean anyDirection() {
            return received || sent;
        }
    }

    private static final class RecordRenderResult {
        static final int MODE_EMPTY_ALL = 0;
        static final int MODE_NO_CONTENT = 1;
        static final int MODE_NO_DIRECTION = 2;
        static final int MODE_NO_MATCH = 3;
        static final int MODE_DATA = 4;

        final int mode;
        final List<RecordEntry> entries;
        final int total;

        RecordRenderResult(int mode, List<RecordEntry> entries, int total) {
            this.mode = mode;
            this.entries = entries;
            this.total = total;
        }

        int shown() {
            return entries == null ? 0 : entries.size();
        }
    }
}
