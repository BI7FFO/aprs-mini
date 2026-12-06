package com.dsh.aprsmini;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class MainActivity extends Activity {

    private static final int PAGE_HOME = 0;
    private static final int PAGE_TIMER = 1;
    private static final int PAGE_SEND = 2;
    private static final int PAGE_RECORDS = 3;
    private static final int PAGE_SETTINGS = 4;

    private static final int REQ_LOCATION = 1001;
    private static final int REQ_NOTIFICATION = 1002;
    private static final int REQ_BACKGROUND = 1003;
    private static final int REQ_MIC = 1004;

    private static final int PENDING_NONE = 0;
    private static final int PENDING_RELOCATE = 1;
    private static final int PENDING_SEND = 2;
    private static final int PENDING_START_TIMER = 3;
    private static final int PENDING_PRECISE = 4;
    private static final int PENDING_BACKGROUND = 5;

    private SharedPreferences p;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final ExecutorService recordsExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "aprs-records");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });

    private int currentPage = PAGE_HOME;
    private volatile int recordsGeneration;
    private Future<?> recordsTask;
    private ScrollView recordsScrollView;
    private RecordFilterSnapshot recordsSnapshot;
    private final java.util.List<RecordEntry> recordsFiltered = new java.util.ArrayList<>();
    private final java.util.List<Integer> recordStartOffsets = new java.util.ArrayList<>();
    private int recordsRendered;
    private boolean recordsUserScrolled;
    private boolean recordsResetScrollOnApply;
    private int pendingAction = PENDING_NONE;
    private boolean suppress;
    private boolean receiverRegistered;
    private boolean relocating;
    private boolean sending;
    private boolean testing;
    private boolean pendingStartAfterNotification;
    private boolean backgroundSettingsOpened;
    private boolean refreshingAuto;
    private boolean timerOn;

    private View pageHome;
    private View pageTimer;
    private View pageSend;
    private View pageRecords;
    private View pageSettings;
    private TextView navHome;
    private TextView navTimer;
    private TextView navSend;
    private TextView navRecords;
    private TextView navSettings;
    private EditText etMsgTo;
    private EditText etMsgText;
    private TextView btnSendMessage;
    private TextView tvMsgStatus;
    private TextView tvMsgWarning;
    private View lastMessageCard;
    private TextView tvLastMessage;
    private TextView tvLastAck;
    private Runnable lastMessageLongPress;
    private boolean lastMessageLongFired;
    private boolean lastMessageTouchCancelled;
    private float lastMessageDownX;
    private float lastMessageDownY;
    private CheckBox cbMsgNetwork;
    private CheckBox cbMsgAudio;
    private boolean messageInputValid = true;
    private boolean messageTransportInitialized;
    private boolean pendingMessageNetwork;
    private boolean pendingMessageAudio;
    private CheckBox cbMessageDelay;
    private EditText etMessageDelaySeconds;
    private CheckBox cbSendAck;
    private CheckBox cbAutoReply;
    private CheckBox cbMsgNotify;
    private CheckBox cbParseOnlyOwn;
    private CheckBox cbIgate;
    private EditText etIgateCooldown;
    private EditText etIgateComment;
    private TextView tvIgateStatus;
    private TextView tvIgateLegalNotice;
    private View inAppNotificationBanner;
    private TextView tvInAppNotificationTitle;
    private TextView tvInAppNotificationText;
    private Runnable inAppNotificationHide;
    private static volatile MainActivity foregroundActivity;
    private EditText etAutoReply;
    private EditText etAutoReplyDelay;
    private TextView tvAutoReplyWarning;
    private boolean messageSending;
    private Runnable pendingMessageSend;
    private Runnable pendingMessageCountdown;
    private int pendingMessageRemaining;
    private String pendingMessageTo;
    private String pendingMessageText;
    private String pendingMessageId;

    private EditText etLon;
    private EditText etLat;
    private EditText etAlt;
    private EditText etSpeed;
    private EditText etCourse;
    private EditText etDest;
    private EditText etPath;
    private CheckBox cbQAuto;
    private TextView tvQConstruct;
    private EditText etComment;
    private TextView tvFullHeader;
    private TextView tvCoordSource;
    private TextView tvAltMode;
    private EditText tvCompassOffset;
    private TextView btnResetCompassOffset;
    private TextView btnRelocate;
    private TextView btnRestorePath;
    private TextView tvMsgCount;
    private TextView btnSend;
    private TextView tvStatus;

    private TextView btnTimerToggle;
    private TextView tvTimerSummary;
    private EditText etInterval;
    private CheckBox cbReduce;
    private EditText etSkipCount;
    private EditText etMoveThreshold;
    private TextView tvTimerState;
    private TextView tvNextSend;
    private TextView tvTimerLast;

    private EditText etCallsign;
    private EditText etSsid;
    private TextView btnSaveSsid;
    private TextView tvSsidNote;
    private TextView tvSsidListLink;
    private TextView btnIcon;
    private TextView tvPathExamples;
    private TextView tvPasscode;
    private TextView tvIdentityPreview;
    private EditText etServer;
    private EditText etPort;
    private TextView btnTestServer;
    private TextView btnRestoreServer;
    private TextView tvTestStatus;
    private CheckBox cbSendAlt;
    private CheckBox cbSendMotion;
    private CheckBox cbAlwaysLocation;
    private CheckBox cbUseNetwork;
    private CheckBox cbUseAudio;
    private CheckBox cbAudioParse;
    private EditText etPreCarrier;
    private LevelMeterView levelMeter;
    private TextView tvMicStatus;
    private TextView tvLevelLabel;
    private View audioPrecarrierBlock;
    private View audioParseBlock;
    private TextView tvNetworkStatus;
    private TextView recordsContainer;
    private TextView btnClearRecords;
    private TextView btnSearchRecords;
    private TextView btnClearSearchRecords;
    private TextView recordsFilterStatus;
    private CheckBox cbRecordsAudio;
    private CheckBox cbRecordsNetwork;
    private CheckBox cbRecordsDirected;
    private CheckBox cbRecordsPosition;
    private CheckBox cbRecordsReceived;
    private CheckBox cbRecordsSent;
    private String recordsSearchQuery = "";
    private NetworkReceiver networkReceiver;
    private String lastNetworkSignature = "";
    private boolean audioServiceRunning;
    private CheckBox cbFuzzy;
    private EditText etFuzzyRadius;
    private CheckBox cbOnlineAlt;
    private boolean baroCalibrationAvailable;
    private EditText etBaroCalibration;
    private TextView btnBaroCalibrate;
    private TextView tvBaroCalibrationHelp;
    private CheckBox cbAutoGeoid;
    private EditText etGeoidCalibration;
    private TextView btnGeoidCalibrate;
    private TextView tvGeoidCalibrationHelp;
    private TextView btnBatteryOpt;
    private TextView btnAppBattery;
    private TextView btnLocationSettings;
    private TextView btnPrecise;
    private TextView btnBackgroundLocation;
    private TextView btnNotification;
    private TextView tvPermissionStatus;
    private TextView tvGpl;
    private TextView tvLegalNotice;

    private final BroadcastReceiver resultReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) {
                return;
            }
            String action = intent.getAction();
            if (BeaconSender.ACTION_RESULT.equals(action)) {
                refreshHomeFromPrefs();
                refreshTimerUi();
            } else if (BeaconService.ACTION_STATE.equals(action)) {
                refreshTimerUi();
            } else if (RecordStore.ACTION_RECORD.equals(action)) {
                refreshLastMessageCard();
                if (currentPage == PAGE_RECORDS) {
                    refreshRecords();
                }
            } else if (AudioReceiveService.ACTION_LEVEL.equals(action)) {
                if (levelMeter != null) {
                    levelMeter.setLevel(intent.getFloatExtra(
                            AudioReceiveService.EXTRA_LEVEL, 0f));
                }
            } else if (AudioReceiveService.ACTION_STATE.equals(action)) {
                audioServiceRunning = intent.getBooleanExtra(
                        AudioReceiveService.EXTRA_RUNNING, false);
                String message = intent.getStringExtra(AudioReceiveService.EXTRA_MESSAGE);
                if (tvMicStatus != null) {
                    tvMicStatus.setText(audioServiceRunning
                            ? "音频接收服务运行中（后台可用）"
                            : "音频接收已停止" + (message == null ? "" : "：" + message));
                }
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        p = Prefs.sp(this);
        bindViews();
        loadFieldsFromPrefs();
        setupNavigation();
        setupHomeListeners();
        setupTimerListeners();
        setupSendListeners();
        setupSettingsListeners();
        refreshAllUi();
        showPage(PAGE_HOME);
        getWindow().getDecorView().postDelayed(this::maybeAskInitialLocation, 500L);
    }

    private void bindViews() {
        pageHome = findViewById(R.id.page_home);
        pageTimer = findViewById(R.id.page_timer);
        pageSend = findViewById(R.id.page_send);
        pageRecords = findViewById(R.id.page_records);
        recordsScrollView = findViewById(R.id.page_records);
        pageSettings = findViewById(R.id.page_settings);
        navHome = findViewById(R.id.btn_nav_home);
        navTimer = findViewById(R.id.btn_nav_timer);
        navSend = findViewById(R.id.btn_nav_send);
        navRecords = findViewById(R.id.btn_nav_records);
        navSettings = findViewById(R.id.btn_nav_settings);

        etLon = findViewById(R.id.et_lon);
        etLat = findViewById(R.id.et_lat);
        etAlt = findViewById(R.id.et_alt);
        etSpeed = findViewById(R.id.et_speed);
        etCourse = findViewById(R.id.et_course);
        etDest = findViewById(R.id.et_dest);
        etPath = findViewById(R.id.et_path);
        cbQAuto = findViewById(R.id.cb_q_auto);
        tvQConstruct = findViewById(R.id.tv_q_construct);
        etComment = findViewById(R.id.et_comment);
        tvFullHeader = findViewById(R.id.tv_full_header);
        tvCoordSource = findViewById(R.id.tv_coord_source);
        tvAltMode = findViewById(R.id.tv_alt_mode);
        tvCompassOffset = findViewById(R.id.tv_compass_offset);
        btnResetCompassOffset = findViewById(R.id.btn_reset_compass_offset);
        btnRelocate = findViewById(R.id.btn_relocate);
        btnRestorePath = findViewById(R.id.btn_restore_path);
        tvMsgCount = findViewById(R.id.tv_msg_count);
        btnSend = findViewById(R.id.btn_send);
        tvStatus = findViewById(R.id.tv_status);

        btnTimerToggle = findViewById(R.id.btn_timer_toggle);
        tvTimerSummary = findViewById(R.id.tv_timer_summary);
        etInterval = findViewById(R.id.et_interval);
        cbReduce = findViewById(R.id.cb_reduce);
        etSkipCount = findViewById(R.id.et_skip_count);
        etMoveThreshold = findViewById(R.id.et_move_threshold);
        tvTimerState = findViewById(R.id.tv_timer_state);
        tvNextSend = findViewById(R.id.tv_next_send);
        tvTimerLast = findViewById(R.id.tv_timer_last);

        etCallsign = findViewById(R.id.et_callsign);
        etSsid = findViewById(R.id.et_ssid);
        btnSaveSsid = findViewById(R.id.btn_save_ssid);
        tvSsidNote = findViewById(R.id.tv_ssid_note);
        tvSsidListLink = findViewById(R.id.tv_ssid_list_link);
        btnIcon = findViewById(R.id.btn_icon);
        tvPathExamples = findViewById(R.id.tv_path_examples);
        tvPasscode = findViewById(R.id.tv_passcode);
        tvIdentityPreview = findViewById(R.id.tv_identity_preview);
        etServer = findViewById(R.id.et_server);
        etPort = findViewById(R.id.et_port);
        btnTestServer = findViewById(R.id.btn_test_server);
        btnRestoreServer = findViewById(R.id.btn_restore_server);
        tvTestStatus = findViewById(R.id.tv_test_status);
        cbSendAlt = findViewById(R.id.cb_send_alt);
        cbSendMotion = findViewById(R.id.cb_send_motion);
        cbAlwaysLocation = findViewById(R.id.cb_always_location);
        cbUseNetwork = findViewById(R.id.cb_use_network);
        cbUseAudio = findViewById(R.id.cb_use_audio);
        cbAudioParse = findViewById(R.id.cb_audio_parse);
        etPreCarrier = findViewById(R.id.et_precarrier);
        levelMeter = findViewById(R.id.level_meter);
        tvMicStatus = findViewById(R.id.tv_mic_status);
        tvLevelLabel = findViewById(R.id.tv_level_label);
        audioPrecarrierBlock = findViewById(R.id.audio_precarrier_block);
        audioParseBlock = findViewById(R.id.audio_parse_block);
        tvNetworkStatus = findViewById(R.id.tv_network_status);
        recordsContainer = findViewById(R.id.records_container);
        if (recordsScrollView != null) {
            recordsScrollView.setOnScrollChangeListener((v, scrollX, scrollY, oldX, oldY) -> {
                if (scrollY != oldY) {
                    recordsUserScrolled = true;
                }
                maybeLoadMoreRecords();
            });
        }
        btnClearRecords = findViewById(R.id.btn_clear_records);
        btnSearchRecords = findViewById(R.id.btn_search_records);
        btnClearSearchRecords = findViewById(R.id.btn_clear_search_records);
        recordsFilterStatus = findViewById(R.id.tv_records_filter_status);
        cbRecordsAudio = findViewById(R.id.cb_records_audio);
        cbRecordsNetwork = findViewById(R.id.cb_records_network);
        cbRecordsDirected = findViewById(R.id.cb_records_directed);
        cbRecordsPosition = findViewById(R.id.cb_records_position);
        cbRecordsReceived = findViewById(R.id.cb_records_received);
        cbRecordsSent = findViewById(R.id.cb_records_sent);
        etMsgTo = findViewById(R.id.et_msg_to);
        etMsgText = findViewById(R.id.et_msg_text);
        btnSendMessage = findViewById(R.id.btn_send_message);
        tvMsgStatus = findViewById(R.id.tv_msg_status);
        tvMsgWarning = findViewById(R.id.tv_msg_warning);
        lastMessageCard = findViewById(R.id.last_message_card);
        tvLastMessage = findViewById(R.id.tv_last_message);
        tvLastAck = findViewById(R.id.tv_last_ack);
        cbMsgNetwork = findViewById(R.id.cb_msg_network);
        cbMsgAudio = findViewById(R.id.cb_msg_audio);
        cbMessageDelay = findViewById(R.id.cb_message_delay);
        etMessageDelaySeconds = findViewById(R.id.et_message_delay_seconds);
        cbSendAck = findViewById(R.id.cb_send_ack);
        cbAutoReply = findViewById(R.id.cb_auto_reply);
        cbMsgNotify = findViewById(R.id.cb_msg_notify);
        cbParseOnlyOwn = findViewById(R.id.cb_parse_only_own);
        cbIgate = findViewById(R.id.cb_igate);
        etIgateCooldown = findViewById(R.id.et_igate_cooldown);
        etIgateComment = findViewById(R.id.et_igate_comment);
        tvIgateStatus = findViewById(R.id.tv_igate_status);
        tvIgateLegalNotice = findViewById(R.id.tv_igate_legal_notice);
        inAppNotificationBanner = findViewById(R.id.in_app_notification_banner);
        tvInAppNotificationTitle = findViewById(R.id.tv_in_app_notification_title);
        tvInAppNotificationText = findViewById(R.id.tv_in_app_notification_text);
        inAppNotificationHide = this::hideInAppNotification;
        if (inAppNotificationBanner != null) {
            inAppNotificationBanner.setOnClickListener(v -> {
                hideInAppNotification();
                showPage(PAGE_RECORDS);
            });
        }
        etAutoReply = findViewById(R.id.et_auto_reply);
        etAutoReplyDelay = findViewById(R.id.et_auto_reply_delay);
        tvAutoReplyWarning = findViewById(R.id.tv_auto_reply_warning);
        cbFuzzy = findViewById(R.id.cb_fuzzy);
        etFuzzyRadius = findViewById(R.id.et_fuzzy_radius);
        cbOnlineAlt = findViewById(R.id.cb_online_alt);
        etBaroCalibration = findViewById(R.id.et_baro_calibration);
        btnBaroCalibrate = findViewById(R.id.btn_baro_calibrate);
        tvBaroCalibrationHelp = findViewById(R.id.tv_baro_calibration_help);
        cbAutoGeoid = findViewById(R.id.cb_auto_geoid);
        etGeoidCalibration = findViewById(R.id.et_geoid_calibration);
        btnGeoidCalibrate = findViewById(R.id.btn_geoid_calibrate);
        tvGeoidCalibrationHelp = findViewById(R.id.tv_geoid_calibration_help);
        btnBatteryOpt = findViewById(R.id.btn_battery_opt);
        btnAppBattery = findViewById(R.id.btn_app_battery);
        btnLocationSettings = findViewById(R.id.btn_location_settings);
        btnPrecise = findViewById(R.id.btn_precise);
        btnBackgroundLocation = findViewById(R.id.btn_background_location);
        btnNotification = findViewById(R.id.btn_notification);
        tvPermissionStatus = findViewById(R.id.tv_permission_status);
        tvGpl = findViewById(R.id.tv_gpl);
        tvLegalNotice = findViewById(R.id.tv_legal_notice);
    }

    private void loadFieldsFromPrefs() {
        suppress = true;
        etLon.setText(Prefs.lonText(p));
        etLat.setText(Prefs.latText(p));
        etAlt.setText(Prefs.alt(p));
        etSpeed.setText(Prefs.speedText(p));
        etCourse.setText(Prefs.courseText(p));
        if (Prefs.speedText(p).trim().isEmpty()) {
            Prefs.putBool(p, Prefs.SPEED_MANUAL, false);
        }
        if (Prefs.courseText(p).trim().isEmpty()) {
            Prefs.putBool(p, Prefs.COURSE_MANUAL, false);
        }
        cbSendAlt.setChecked(Prefs.sendAltitude(p));
        cbSendMotion.setChecked(Prefs.sendMotion(p));
        cbAlwaysLocation.setChecked(Prefs.alwaysLocation(p));
        boolean useNetwork = Prefs.useNetwork(p);
        boolean useAudio = Prefs.useAudio(p);
        if (!useNetwork && !useAudio) {
            useAudio = true;
        }
        cbUseNetwork.setChecked(useNetwork);
        cbUseAudio.setChecked(useAudio);
        cbAudioParse.setChecked(Prefs.audioParse(p));
        etPreCarrier.setText(Prefs.preCarrier(p));
        updateAudioControls(useAudio);
        etDest.setText(Prefs.destination(p));
        etPath.setText(Prefs.path(p));
        cbQAuto.setChecked(Prefs.qAuto(p));
        updateQConstructLabel();
        setQFieldsEnabled(cbQAuto.isChecked());
        etComment.setText(Prefs.comment(p));
        etInterval.setText(Prefs.interval(p));
        cbReduce.setChecked(Prefs.reduce(p));
        etSkipCount.setText(Prefs.skipCount(p));
        etMoveThreshold.setText(Prefs.threshold(p));
        etCallsign.setText(Prefs.callsign(p));
        etSsid.setText(Prefs.ssidText(p));
        applySsidConstraints();
        cbMessageDelay.setChecked(Prefs.msgDelayEnabled(p));
        etMessageDelaySeconds.setText(String.valueOf(Prefs.msgDelaySeconds(p)));
        setMessageDelayFieldsEnabled(cbMessageDelay.isChecked());
        cbSendAck.setChecked(Prefs.sendAckEnabled(p));
        cbAutoReply.setChecked(Prefs.autoReplyEnabled(p));
        cbMsgNotify.setChecked(Prefs.msgNotifyEnabled(p));
        cbParseOnlyOwn.setChecked(Prefs.parseOnlyOwnMessagesEnabled(p));
        cbIgate.setChecked(Prefs.igateEnabled(p));
        etIgateCooldown.setText(String.valueOf(Prefs.igateCooldownSeconds(p)));
        etIgateComment.setText(Prefs.igateComment(p));
        etAutoReply.setText(Prefs.autoReplyText(p));
        etAutoReplyDelay.setText(String.valueOf(Prefs.autoReplyDelaySeconds(p)));
        btnIcon.setText(Icons.label(Prefs.icon(p)) + "   ▾");
        etServer.setText(Prefs.server(p));
        etPort.setText(Prefs.port(p));
        cbFuzzy.setChecked(Prefs.fuzzy(p));
        etFuzzyRadius.setText(Prefs.fuzzyRadius(p));
        cbOnlineAlt.setChecked(Prefs.onlineAltitude(p));
        setupBaroCalibration();
        cbAutoGeoid.setChecked(Prefs.autoGeoid(p));
        cbAutoGeoid.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!suppress) {
                Prefs.putBool(p, Prefs.AUTO_GEOID, isChecked);
                updateGeoidCalibrationAvailability();
            }
        });
        setupGeoidCalibration();
        setReduceFieldsEnabled(cbReduce.isChecked());
        setFuzzyFieldsEnabled(cbFuzzy.isChecked());
        suppress = false;
        validateAutoReplyInput();
        updateIgateUi();
    }

    private void setupNavigation() {
        navHome.setOnClickListener(v -> showPage(PAGE_HOME));
        navTimer.setOnClickListener(v -> showPage(PAGE_TIMER));
        navSend.setOnClickListener(v -> showPage(PAGE_SEND));
        navRecords.setOnClickListener(v -> showPage(PAGE_RECORDS));
        navSettings.setOnClickListener(v -> showPage(PAGE_SETTINGS));
    }

    private void showPage(int page) {
        currentPage = page;
        if (page != PAGE_RECORDS) {
            recordsGeneration++;
            if (recordsTask != null) {
                recordsTask.cancel(true);
                recordsTask = null;
            }
        }
        pageHome.setVisibility(page == PAGE_HOME ? View.VISIBLE : View.GONE);
        pageTimer.setVisibility(page == PAGE_TIMER ? View.VISIBLE : View.GONE);
        pageSend.setVisibility(page == PAGE_SEND ? View.VISIBLE : View.GONE);
        pageRecords.setVisibility(page == PAGE_RECORDS ? View.VISIBLE : View.GONE);
        pageSettings.setVisibility(page == PAGE_SETTINGS ? View.VISIBLE : View.GONE);
        styleNav(navHome, page == PAGE_HOME);
        styleNav(navTimer, page == PAGE_TIMER);
        styleNav(navSend, page == PAGE_SEND);
        styleNav(navRecords, page == PAGE_RECORDS);
        styleNav(navSettings, page == PAGE_SETTINGS);
        hideKeyboard();
        if (page == PAGE_HOME) {
            refreshHomeFromPrefs();
        } else if (page == PAGE_TIMER) {
            refreshTimerUi();
        } else if (page == PAGE_SEND) {
            refreshMessageTransportUi();
            refreshLastMessageCard();
            validateMessageInput();
            if (tvMsgStatus != null && tvMsgStatus.getText().length() == 0) {
                tvMsgStatus.setText(Prefs.msgDelayEnabled(p)
                        ? "发送后可在 " + Prefs.msgDelaySeconds(p) + " 秒内撤回。"
                        : "已关闭延迟，点击发送会立即发出。");
            }
        } else if (page == PAGE_RECORDS) {
            refreshRecords();
        } else {
            updateIdentityPreview();
            refreshPermissionStatus();
        }
        updateIgateUi();
        startLiveMotionIfNeeded();
    }

    static MainActivity foregroundActivity() {
        MainActivity activity = foregroundActivity;
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return null;
        }
        return activity;
    }

    void showInAppMessage(String from, String text) {
        if (isFinishing() || isDestroyed()
                || inAppNotificationBanner == null
                || tvInAppNotificationTitle == null
                || tvInAppNotificationText == null) {
            return;
        }
        String sender = from == null || from.trim().isEmpty() ? "未知发件人" : from.trim();
        tvInAppNotificationTitle.setText(sender);
        tvInAppNotificationText.setText(text == null ? "" : text.trim());
        inAppNotificationBanner.animate().cancel();
        inAppNotificationBanner.setVisibility(View.VISIBLE);
        inAppNotificationBanner.setAlpha(0f);
        inAppNotificationBanner.setTranslationY(-dp(12));
        inAppNotificationBanner.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(180)
                .start();
        if (inAppNotificationHide != null) {
            inAppNotificationBanner.removeCallbacks(inAppNotificationHide);
            inAppNotificationBanner.postDelayed(inAppNotificationHide, 4000L);
        }
    }

    private void hideInAppNotification() {
        if (inAppNotificationBanner == null
                || inAppNotificationBanner.getVisibility() != View.VISIBLE) {
            return;
        }
        inAppNotificationBanner.animate().cancel();
        inAppNotificationBanner.animate()
                .alpha(0f)
                .translationY(-dp(12))
                .setDuration(180)
                .withEndAction(() -> inAppNotificationBanner.setVisibility(View.GONE))
                .start();
    }

    private void styleNav(TextView view, boolean selected) {
        if (selected) {
            view.setBackgroundResource(R.drawable.bg_nav_selected);
            view.setTextColor(getColor(R.color.green));
        } else {
            view.setBackground(null);
            view.setTextColor(getColor(R.color.muted));
        }
    }

    private void setupHomeListeners() {
        SimpleWatcher positionWatcher = new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    lockPositionFromField();
                }
            }
        };
        etLon.addTextChangedListener(positionWatcher);
        etLat.addTextChangedListener(positionWatcher);
        etLon.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus && !suppress) {
                lockPositionFromField();
            } else if (!hasFocus && !suppress) {
                savePositionTexts();
            }
        });
        etLat.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus && !suppress) {
                lockPositionFromField();
            } else if (!hasFocus && !suppress) {
                savePositionTexts();
            }
        });

        etAlt.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    lockAltitudeFromField();
                }
            }
        });
        etAlt.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus && !suppress) {
                lockAltitudeFromField();
            } else if (!hasFocus && !suppress) {
                saveAltitudeText();
            }
        });

        etSpeed.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    lockSpeedFromField();
                }
            }
        });
        etSpeed.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus && !suppress) {
                lockSpeedFromField();
            } else if (!hasFocus && !suppress) {
                Prefs.put(p, Prefs.SPEED_TEXT, etSpeed.getText().toString().trim());
            }
        });
        etCourse.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    lockCourseFromField();
                }
            }
        });
        etCourse.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus && !suppress) {
                lockCourseFromField();
            } else if (!hasFocus && !suppress) {
                Prefs.put(p, Prefs.COURSE_TEXT, etCourse.getText().toString().trim());
            }
        });

        tvCompassOffset.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    persistCompassOffsetFromText();
                }
            }
        });
        tvCompassOffset.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && !suppress) {
                normalizeCompassOffsetField();
            }
        });

        etDest.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.DESTINATION,
                            s.toString().trim().toUpperCase(Locale.US));
                    updateFullHeader();
                }
            }
        });
        etDest.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && !suppress) {
                String dest = AprsPacket.normalizeDestination(etDest.getText().toString());
                suppress = true;
                etDest.setText(dest);
                suppress = false;
                Prefs.put(p, Prefs.DESTINATION, dest);
                updateFullHeader();
                updateIdentityPreview();
            }
        });
        etPath.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.PATH, s.toString().trim());
                    updateFullHeader();
                }
            }
        });
        etPath.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && !suppress) {
                String normalized = AprsPacket.normalizePath(etPath.getText().toString());
                if (normalized != null) {
                    suppress = true;
                    etPath.setText(normalized);
                    suppress = false;
                    Prefs.put(p, Prefs.PATH, normalized);
                }
                updateFullHeader();
                updateIdentityPreview();
            }
        });
        cbQAuto.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppress) {
                return;
            }
            Prefs.putBool(p, Prefs.Q_AUTO, isChecked);
            setQFieldsEnabled(isChecked);
            updateFullHeader();
            updateIdentityPreview();
        });
        tvQConstruct.setOnClickListener(v -> showQConstructPicker());
        cbSendAlt.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!suppress) {
                Prefs.putBool(p, Prefs.SEND_ALT, isChecked);
            }
        });
        cbSendMotion.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!suppress) {
                Prefs.putBool(p, Prefs.SEND_MOTION, isChecked);
                startLiveMotionIfNeeded();
            }
        });
        cbAlwaysLocation.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!suppress) {
                Prefs.putBool(p, Prefs.ALWAYS_LOCATION, isChecked);
                if (isChecked && !LocationHelper.hasAny(this)) {
                    requestLocationPermissions();
                }
                startLiveMotionIfNeeded();
            }
        });
        etComment.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.COMMENT, s.toString());
                }
                updateMessageCount();
            }
        });

        btnRelocate.setOnClickListener(v -> {
            saveHomeFields();
            beginRelocate();
        });
        btnRestorePath.setOnClickListener(v -> confirmRestorePath());
        tvFullHeader.setOnClickListener(v -> showHeaderExamples());
        tvCoordSource.setOnClickListener(v -> togglePositionMode());
        tvAltMode.setOnClickListener(v -> toggleAltitudeMode());
        btnResetCompassOffset.setOnClickListener(v -> {
            double offset = Prefs.getDouble(p, Prefs.COMPASS_OFFSET, Double.NaN);
            if (!HeadingMath.isValid(offset) || roundedSignedOffset(offset) == 0) {
                Toast.makeText(this, "当前没有偏移量", Toast.LENGTH_SHORT).show();
                return;
            }
            HeadingHelper.resetMountOffset(this);
            refreshCompassOffsetUi();
            Toast.makeText(this, "方向偏移量已重置，将重新累计", Toast.LENGTH_SHORT).show();
        });
        btnSend.setOnClickListener(v -> beginSend());
        updateFullHeader();
    }

    private void togglePositionMode() {
        if (Prefs.posManual(p)) {
            Prefs.putBool(p, Prefs.POS_MANUAL, false);
            updateHomeBadges();
            Toast.makeText(this, "坐标已切到自动，正在刷新", Toast.LENGTH_SHORT).show();
            refreshAutoFields();
        } else {
            Prefs.putBool(p, Prefs.POS_MANUAL, true);
            savePositionTexts();
            updateHomeBadges();
            Toast.makeText(this, "坐标已切到手动，当前值已锁定", Toast.LENGTH_SHORT).show();
        }
    }

    private void toggleAltitudeMode() {
        boolean anyManual = Prefs.altManual(p)
                || speedManualEffective() || courseManualEffective();
        boolean makeAuto = anyManual;
        Prefs.putBool(p, Prefs.ALT_MANUAL, !makeAuto);
        Prefs.putBool(p, Prefs.SPEED_MANUAL, !makeAuto);
        Prefs.putBool(p, Prefs.COURSE_MANUAL, !makeAuto);
        if (makeAuto) {
            updateHomeBadges();
            Toast.makeText(this, "海拔、速度、方向已切到自动，正在刷新", Toast.LENGTH_SHORT).show();
            refreshAutoFields();
            refreshCompassOffsetUi();
            startLiveMotionIfNeeded();
        } else {
            saveAltitudeText();
            Prefs.put(p, Prefs.SPEED_TEXT, etSpeed.getText().toString().trim());
            Prefs.put(p, Prefs.COURSE_TEXT, etCourse.getText().toString().trim());
            updateHomeBadges();
            refreshCompassOffsetUi();
            startLiveMotionIfNeeded();
            Toast.makeText(this, "海拔、速度、方向已切到手动，当前值已锁定",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private boolean speedManualEffective() {
        return Prefs.speedManual(p) && !Prefs.speedText(p).trim().isEmpty();
    }

    private boolean courseManualEffective() {
        return Prefs.courseManual(p) && !Prefs.courseText(p).trim().isEmpty();
    }

    private void startLiveMotionIfNeeded() {
        if ((currentPage != PAGE_HOME && currentPage != PAGE_TIMER)
                || (!cbSendMotion.isChecked() && !cbAlwaysLocation.isChecked())
                || !LocationHelper.hasAny(this)
                || !LocationHelper.isLocationEnabled(this)
                || (!cbAlwaysLocation.isChecked()
                && speedManualEffective() && courseManualEffective())) {
            LocationHelper.stopLive();
            CompassHelper.stop();
            return;
        }
        CompassHelper.start(this);
        LocationHelper.startLive(this, fix -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (!speedManualEffective() && fix.hasSpeed() && !etSpeed.hasFocus()) {
                String speed = formatSpeedKmh(fix.speedMps);
                if (!speed.equals(etSpeed.getText().toString())) {
                    Prefs.put(p, Prefs.SPEED_TEXT, speed);
                    suppress = true;
                    etSpeed.setText(speed);
                    suppress = false;
                }
            }
            if (!courseManualEffective() && fix.hasBearing() && !etCourse.hasFocus()) {
                String course = formatCourse(fix.bearing);
                if (!course.equals(etCourse.getText().toString())) {
                    Prefs.put(p, Prefs.COURSE_TEXT, course);
                    suppress = true;
                    etCourse.setText(course);
                    suppress = false;
                }
            }
            refreshCompassOffsetUi();
        });
    }

    private void refreshAutoFields() {
        if (refreshingAuto) {
            return;
        }
        final boolean wantAltitude = cbSendAlt.isChecked();
        final boolean wantMotion = cbSendMotion.isChecked();
        boolean needCoords = !Prefs.posManual(p);
        if (!needCoords && !wantAltitude && !wantMotion) {
            Toast.makeText(this, "对应发送项未勾选，不主动获取数据", Toast.LENGTH_SHORT).show();
            return;
        }
        if (BeaconSender.isBusy()) {
            Toast.makeText(this, "正在发送，稍后自动更新", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!LocationHelper.hasAny(this)) {
            Toast.makeText(this, "自动已开启；未授予定位权限，将在下次发送前更新",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (!LocationHelper.isLocationEnabled(this)) {
            Toast.makeText(this, "自动已开启；系统定位未开，将在下次发送前更新",
                    Toast.LENGTH_LONG).show();
            return;
        }
        refreshingAuto = true;
        LocationHelper.requestOnce(this, LocationHelper.DEFAULT_TIMEOUT_MS,
                wantAltitude, wantMotion, new LocationHelper.Callback() {
                    @Override
                    public void onFix(LocationHelper.Fix fix) {
                        refreshingAuto = false;
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        boolean changed = false;
                        suppress = true;
                        if (!Prefs.posManual(p)) {
                            String lon = AprsPacket.formatLonDms(fix.lon);
                            String lat = AprsPacket.formatLatDms(fix.lat);
                            Prefs.put(p, Prefs.LON_TEXT, lon);
                            Prefs.put(p, Prefs.LAT_TEXT, lat);
                            etLon.setText(lon);
                            etLat.setText(lat);
                            changed = true;
                        }
                        if (wantAltitude && !Prefs.altManual(p) && fix.hasAltitude()) {
                            String alt = formatAltitude(Math.max(0, fix.altitude));
                            Prefs.put(p, Prefs.ALT, alt);
                            etAlt.setText(alt);
                            changed = true;
                        }
                        if (wantMotion && !speedManualEffective() && fix.hasSpeed()) {
                            String speed = formatSpeedKmh(fix.speedMps);
                            Prefs.put(p, Prefs.SPEED_TEXT, speed);
                            etSpeed.setText(speed);
                            changed = true;
                        }
                        if (wantMotion && !courseManualEffective() && fix.hasBearing()) {
                            String course = formatCourse(fix.bearing);
                            Prefs.put(p, Prefs.COURSE_TEXT, course);
                            etCourse.setText(course);
                            changed = true;
                        }
                        suppress = false;
                        updateHomeBadges();
                        startLiveMotionIfNeeded();
                        Toast.makeText(MainActivity.this, changed
                                        ? "已按勾选项更新自动字段"
                                        : "已切到自动，但勾选项本次没有新数据",
                                Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onError(String message) {
                        refreshingAuto = false;
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        Toast.makeText(MainActivity.this,
                                "自动已开启，本次刷新失败：" + message, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void setupTimerListeners() {
        btnTimerToggle.setOnClickListener(v -> {
            if (Prefs.timerEnabled(p)) {
                stopTimer();
            } else {
                beginStartTimer();
            }
        });
        etInterval.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.INTERVAL, s.toString().trim());
                }
            }
        });
        etInterval.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && !suppress) {
                Prefs.put(p, Prefs.INTERVAL, etInterval.getText().toString().trim());
                if (Prefs.timerEnabled(p)) {
                    startBeaconService(BeaconService.ACTION_RELOAD);
                }
            }
        });
        cbReduce.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppress) {
                return;
            }
            Prefs.putBool(p, Prefs.REDUCE, isChecked);
            setReduceFieldsEnabled(isChecked);
        });
        etSkipCount.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.SKIP_COUNT, s.toString().trim());
                }
            }
        });
        etMoveThreshold.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.THRESHOLD, s.toString().trim());
                }
            }
        });
    }

    private void showMsgWarning(String message) {
        tvMsgWarning.setText(message);
        tvMsgWarning.setVisibility(View.VISIBLE);
    }

    private void hideMsgWarning() {
        if (tvMsgWarning != null) {
            tvMsgWarning.setVisibility(View.GONE);
        }
    }

    private void updateMessageSendState() {
        if (pendingMessageSend != null) {
            btnSendMessage.setEnabled(true);
            btnSendMessage.setAlpha(1f);
            return;
        }
        boolean transportSelected = cbMsgNetwork.isChecked() || cbMsgAudio.isChecked();
        boolean enabled = messageInputValid && transportSelected;
        btnSendMessage.setEnabled(enabled);
        btnSendMessage.setAlpha(enabled ? 1f : 0.4f);
    }

    private void validateMessageInput() {
        String value = etMsgText.getText().toString();
        boolean bad = false;
        int count = 0;
        for (int i = 0; i < value.length(); ) {
            int cp = Character.codePointAt(value, i);
            i += Character.charCount(cp);
            count++;
            if (cp < 0x20 || cp > 0x7E || cp == '|' || cp == '~' || cp == '{') {
                bad = true;
            }
        }
        boolean overflow = count > 67;
        messageInputValid = !bad && !overflow;
        if (!messageInputValid) {
            String warning;
            if (bad && overflow) {
                warning = "仅允许可打印 ASCII（不含 | ~ {），且消息最多 67 个字符。";
            } else if (bad) {
                warning = "仅允许可打印 ASCII（不含 | ~ {）。";
            } else {
                warning = "消息最多 67 个 ASCII 字符。";
            }
            showMsgWarning(warning);
        } else {
            hideMsgWarning();
        }
        updateMessageSendState();
    }

    private void setupSendListeners() {
        btnSendMessage.setOnClickListener(v -> onSendMessageClicked());
        lastMessageCard.setOnClickListener(v -> fillLastMessage(false));
        lastMessageCard.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    lastMessageLongFired = false;
                    lastMessageTouchCancelled = false;
                    lastMessageDownX = event.getX();
                    lastMessageDownY = event.getY();
                    if (lastMessageLongPress != null) {
                        main.removeCallbacks(lastMessageLongPress);
                    }
                    lastMessageLongPress = () -> {
                        if (!lastMessageTouchCancelled) {
                            lastMessageLongFired = true;
                            fillLastMessage(true);
                            v.performHapticFeedback(
                                    android.view.HapticFeedbackConstants.LONG_PRESS);
                        }
                    };
                    main.postDelayed(lastMessageLongPress, 500L);
                    return true;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (!lastMessageLongFired
                            && (Math.abs(event.getX() - lastMessageDownX)
                            > android.view.ViewConfiguration.get(this).getScaledTouchSlop()
                            || Math.abs(event.getY() - lastMessageDownY)
                            > android.view.ViewConfiguration.get(this).getScaledTouchSlop())) {
                        lastMessageTouchCancelled = true;
                        if (lastMessageLongPress != null) {
                            main.removeCallbacks(lastMessageLongPress);
                        }
                    }
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                    if (lastMessageLongPress != null) {
                        main.removeCallbacks(lastMessageLongPress);
                    }
                    if (!lastMessageLongFired && !lastMessageTouchCancelled) {
                        v.performClick();
                    }
                    return true;
                case android.view.MotionEvent.ACTION_CANCEL:
                    lastMessageTouchCancelled = true;
                    if (lastMessageLongPress != null) {
                        main.removeCallbacks(lastMessageLongPress);
                    }
                    return true;
                default:
                    return false;
            }
        });
        refreshLastMessageCard();
        etMsgText.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                validateMessageInput();
            }
        });
        cbMsgNetwork.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppress) {
                return;
            }
            if (!Prefs.useNetwork(p)) {
                if (isChecked) {
                    suppress = true;
                    cbMsgNetwork.setChecked(false);
                    suppress = false;
                }
                Toast.makeText(this, "在设置中开启网络方式才能勾选",
                        Toast.LENGTH_SHORT).show();
                updateMessageSendState();
                return;
            }
            updateMessageSendState();
        });
        cbMsgAudio.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppress) {
                return;
            }
            updateMessageSendState();
        });
        tvMsgStatus.setText(Prefs.msgDelayEnabled(p)
                ? "发送后可在 " + Prefs.msgDelaySeconds(p) + " 秒内撤回。"
                : "已关闭延迟，点击发送会立即发出。");
    }

    private void setMessageTransportOption(CheckBox box, boolean allowed) {
        box.setEnabled(allowed);
        box.setAlpha(allowed ? 1f : 0.4f);
        box.setTextColor(getColor(allowed ? R.color.ink : R.color.muted));
    }

    private void refreshMessageTransportUi() {
        boolean networkAllowed = Prefs.useNetwork(p);
        boolean audioAllowed = AprsPacket.isAudioCompatibleSsid(Prefs.ssidText(p));
        // Network stays clickable even when unavailable; a click explains why.
        cbMsgNetwork.setEnabled(true);
        cbMsgNetwork.setAlpha(networkAllowed ? 1f : 0.4f);
        cbMsgNetwork.setTextColor(getColor(networkAllowed ? R.color.ink : R.color.muted));
        setMessageTransportOption(cbMsgAudio, audioAllowed);
        boolean previousSuppress = suppress;
        suppress = true;
        if (!networkAllowed) {
            cbMsgNetwork.setChecked(false);
        }
        if (!audioAllowed) {
            cbMsgAudio.setChecked(false);
        }
        if (!messageTransportInitialized) {
            cbMsgNetwork.setChecked(networkAllowed);
            cbMsgAudio.setChecked(audioAllowed);
            messageTransportInitialized = true;
        }
        suppress = previousSuppress;
        updateMessageSendState();
    }

    private int currentMessageDelaySeconds() {
        try {
            int value = Integer.parseInt(etMessageDelaySeconds.getText().toString().trim());
            return Math.max(1, value);
        } catch (NumberFormatException e) {
            return Prefs.msgDelaySeconds(p);
        }
    }
    private int currentAutoReplyDelaySeconds() {
        try {
            int value = Integer.parseInt(etAutoReplyDelay.getText().toString().trim());
            return Math.max(0, Math.min(60, value));
        } catch (NumberFormatException e) {
            return Prefs.autoReplyDelaySeconds(p);
        }
    }

    private void normalizeAutoReplyDelayField() {
        int value = currentAutoReplyDelaySeconds();
        suppress = true;
        etAutoReplyDelay.setText(String.valueOf(value));
        suppress = false;
        Prefs.put(p, Prefs.AUTO_REPLY_DELAY_SECONDS, String.valueOf(value));
    }

    private void validateAutoReplyInput() {
        if (etAutoReply == null || tvAutoReplyWarning == null) {
            return;
        }
        String text = etAutoReply.getText().toString();
        boolean valid = AprsPacket.isValidMessageText(text);
        boolean show = !valid && (!text.isEmpty() || cbAutoReply.isChecked());
        if (!show) {
            tvAutoReplyWarning.setVisibility(View.GONE);
            return;
        }
        tvAutoReplyWarning.setText(text.isEmpty()
                ? "自动回复内容为空，不会自动回复。"
                : "字符不规范：自动回复只允许可打印 ASCII，最多 67 个字符，且不能包含 | ~ {；不会自动回复。");
        tvAutoReplyWarning.setVisibility(View.VISIBLE);
    }


    private void enableIgateNow() {
        if (!igateEligible()) {
            return;
        }
        Prefs.putBool(p, Prefs.IGATE_ENABLED, true);
        if (!cbAudioParse.isChecked()) {
            suppress = true;
            cbAudioParse.setChecked(true);
            suppress = false;
            Prefs.putBool(p, Prefs.AUDIO_PARSE, true);
        }
        Prefs.putBool(p, Prefs.REDUCE, false);
        suppress = true;
        cbReduce.setChecked(false);
        suppress = false;
        forceIgateAutoPosition();
        ensureMicPermission(true);
        updateIgateUi();
        startReceiversIfNeeded();
        sendIgateBeaconNow(3);
    }

    private void forceIgateAutoPosition() {
        boolean changed = Prefs.posManual(p);
        if (changed) {
            Prefs.putBool(p, Prefs.POS_MANUAL, false);
        }
        if (etLon != null) {
            etLon.clearFocus();
        }
        if (etLat != null) {
            etLat.clearFocus();
        }
        updateHomeBadges();
        if (changed) {
            refreshAutoFields();
        }
    }

    private void stopTimerForIgateExit() {
        if (Prefs.timerEnabled(p)) {
            stopTimer();
        }
    }

    private int currentIgateCooldownSeconds() {
        try {
            int value = Integer.parseInt(etIgateCooldown.getText().toString().trim());
            return Math.max(0, Math.min(300, value));
        } catch (NumberFormatException e) {
            return Prefs.igateCooldownSeconds(p);
        }
    }

    private void normalizeIgateCooldownField() {
        int value = currentIgateCooldownSeconds();
        suppress = true;
        etIgateCooldown.setText(String.valueOf(value));
        suppress = false;
        Prefs.put(p, Prefs.IGATE_COOLDOWN_SECONDS, String.valueOf(value));
    }

    private boolean igateEligible() {
        return !Prefs.callsign(p).trim().isEmpty()
                && "10".equals(AprsPacket.normalizeSsid(Prefs.ssidText(p)))
                && "/r".equals(Prefs.icon(p))
                && cbUseNetwork.isChecked()
                && !cbUseAudio.isChecked()
                && !cbFuzzy.isChecked()
                && LocationHelper.hasFine(this);
    }

    private boolean igateActive() {
        return Prefs.igateEnabled(p) && igateEligible();
    }

    private void updateIgateUi() {
        if (cbIgate == null || tvIgateStatus == null || etIgateCooldown == null) {
            return;
        }
        boolean eligible = igateEligible();
        if (!eligible) {
            if (cbIgate.isChecked()) {
                suppress = true;
                cbIgate.setChecked(false);
                suppress = false;
                Prefs.putBool(p, Prefs.IGATE_ENABLED, false);
                stopTimerForIgateExit();
            }
            cbIgate.setEnabled(false);
            cbIgate.setAlpha(0.4f);
            etIgateCooldown.setEnabled(false);
            String reason;
            if (Prefs.callsign(p).trim().isEmpty()) {
                reason = "iGate 需要先填写呼号。";
            } else if (!"10".equals(AprsPacket.normalizeSsid(Prefs.ssidText(p)))) {
                reason = "iGate 需要 SSID=10。";
            } else if (!"/r".equals(Prefs.icon(p))) {
                reason = "iGate 需要信号塔图标（/r Antenna）。";
            } else if (!LocationHelper.hasAny(this)) {
                reason = "iGate 需要位置权限。";
            } else if (!LocationHelper.hasFine(this)) {
                reason = "iGate 需要精确位置权限（仅粗略定位不够）。";
            } else if (!cbUseNetwork.isChecked()) {
                reason = "iGate 需要开启网络方式。";
            } else if (cbUseAudio.isChecked()) {
                reason = "iGate 需要关闭音频发送方式。";
            } else {
                reason = "iGate 需要关闭位置模糊。";
            }
            tvIgateStatus.setText(reason);
        } else {
            cbIgate.setEnabled(true);
            cbIgate.setAlpha(1f);
            etIgateCooldown.setEnabled(true);
            if (cbIgate.isChecked()) {
                if (!cbAudioParse.isChecked()) {
                    suppress = true;
                    cbAudioParse.setChecked(true);
                    suppress = false;
                    Prefs.putBool(p, Prefs.AUDIO_PARSE, true);
                }
                tvIgateStatus.setText("iGate 已启用：仅上传，不下发；网络接收关闭，音频发送关闭，音频解析接收中。");
            } else {
                tvIgateStatus.setText("条件满足，可启用。仅上传，不下发。");
            }
        }
        updateAudioControls(cbUseAudio.isChecked());
        boolean active = eligible && cbIgate.isChecked();
        if (active) {
            if (Prefs.posManual(p)) {
                Prefs.putBool(p, Prefs.POS_MANUAL, false);
                updateHomeBadges();
                refreshAutoFields();
            }
            if (Prefs.reduce(p)) {
                Prefs.putBool(p, Prefs.REDUCE, false);
            }
            if (cbReduce.isChecked()) {
                suppress = true;
                cbReduce.setChecked(false);
                suppress = false;
            }
            if (!Prefs.timerEnabled(p)) {
                startTimerNow();
            }
        }
        applyIgateLocks(active);
    }

    private void setIgateLocked(View view, boolean locked) {
        if (view == null) {
            return;
        }
        view.setEnabled(!locked);
        view.setAlpha(locked ? 0.4f : 1f);
    }

    private void applyIgateLocks(boolean active) {
        setIgateLocked(etSsid, active);
        setIgateLocked(btnSaveSsid, active);
        setIgateLocked(btnIcon, active);
        setIgateLocked(cbUseNetwork, active);
        setIgateLocked(cbUseAudio, active);
        if (active) {
            setIgateLocked(cbAudioParse, true);
        }
        setIgateLocked(btnTimerToggle, active);
        setIgateLocked(cbReduce, active);
        setIgateLocked(etSkipCount, active);
        setIgateLocked(etMoveThreshold, active);
        setIgateLocked(tvCoordSource, active);
        setIgateLocked(etLon, active);
        setIgateLocked(etLat, active);
        setIgateLocked(cbFuzzy, active);
        if (active) {
            setIgateLocked(etFuzzyRadius, true);
        } else {
            cbFuzzy.setEnabled(true);
            cbFuzzy.setAlpha(1f);
            setFuzzyFieldsEnabled(cbFuzzy.isChecked());
        }
        if (active && cbAudioParse != null && !cbAudioParse.isChecked()) {
            suppress = true;
            cbAudioParse.setChecked(true);
            suppress = false;
            Prefs.putBool(p, Prefs.AUDIO_PARSE, true);
        }
    }

    private void sendIgateBeaconNow(int attemptsLeft) {
        if (!igateActive() || attemptsLeft <= 0) {
            return;
        }
        if (BeaconSender.isBusy()) {
            getWindow().getDecorView().postDelayed(
                    () -> sendIgateBeaconNow(attemptsLeft - 1), 1000L);
            return;
        }
        BeaconSender.send(this, false, result -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            Toast.makeText(this, result.ok
                            ? "iGate 已上传本机位置"
                            : "iGate 位置上传失败：" + result.message,
                    Toast.LENGTH_LONG).show();
            refreshHomeFromPrefs();
            refreshTimerUi();
            applyIgateLocks(igateActive());
        });
    }

    private void setMessageDelayFieldsEnabled(boolean enabled) {
        etMessageDelaySeconds.setEnabled(enabled);
        etMessageDelaySeconds.setAlpha(enabled ? 1f : 0.4f);
        etMessageDelaySeconds.setTextColor(getColor(enabled ? R.color.ink : R.color.muted));
    }

    private void setMessageFieldsEnabled(boolean enabled, String waitingHint) {
        etMsgTo.setEnabled(enabled);
        etMsgText.setEnabled(enabled);
        float alpha = enabled ? 1f : 0.4f;
        etMsgTo.setAlpha(alpha);
        etMsgText.setAlpha(alpha);
        etMsgTo.setTextColor(getColor(enabled ? R.color.ink : R.color.muted));
        etMsgText.setTextColor(getColor(enabled ? R.color.ink : R.color.muted));
        etMsgTo.setHint("呼号或呼号-SSID");
        etMsgText.setHint(enabled ? "" : waitingHint);
    }

    private void setSendButtonWithdrawing(boolean withdrawing) {
        btnSendMessage.setBackgroundResource(withdrawing
                ? R.drawable.bg_danger_btn
                : R.drawable.bg_primary_btn);
        btnSendMessage.setTextColor(getColor(R.color.white));
    }

    private void updatePendingMessageUi() {
        btnSendMessage.setText("撤回（" + pendingMessageRemaining + "）");
        setSendButtonWithdrawing(true);
        etMsgText.setHint("等待倒计时结束");
        tvMsgStatus.setText("等待发送；点“撤回”可取消。");
    }

    private void openSendTo(String call) {
        if (pendingMessageSend != null) {
            showPage(PAGE_SEND);
            tvMsgStatus.setText("当前消息正在等待发送，请先撤回或等待完成。");
            return;
        }
        showPage(PAGE_SEND);
        hideMsgWarning();
        etMsgTo.setText(AprsPacket.normalizeCallsign(call));
        etMsgText.setText("");
        setMessageFieldsEnabled(true, "");
        etMsgTo.setSelection(etMsgTo.getText().length());
        etMsgText.requestFocus();
        tvMsgStatus.setText("已填入收信人，输入消息后点发送。");
    }

    private String newMessageId() {
        return String.format(Locale.US, "%05d", System.currentTimeMillis() % 100000);
    }

    private boolean hasAckFor(String to, String id) {
        if (to.isEmpty() || id.isEmpty()) {
            return false;
        }
        String expected = "ack" + id;
        for (RecordEntry entry : RecordStore.load(this)) {
            if (entry.message == null) {
                continue;
            }
            if (entry.message.trim().equalsIgnoreCase(expected)
                    && AprsPacket.normalizeCallsign(entry.from)
                    .equals(AprsPacket.normalizeCallsign(to))) {
                return true;
            }
        }
        return false;
    }

    private void refreshLastMessageCard() {
        if (lastMessageCard == null || tvLastMessage == null || tvLastAck == null) {
            return;
        }
        String to = Prefs.lastMessageTo(p);
        String text = Prefs.lastMessageText(p);
        if (to.isEmpty() && text.isEmpty()) {
            lastMessageCard.setVisibility(View.GONE);
            return;
        }
        String id = Prefs.lastMessageId(p);
        boolean acked = Prefs.lastMessageAcked(p);
        if (!acked && hasAckFor(to, id)) {
            Prefs.setLastMessageAcked(p);
            acked = true;
        }
        lastMessageCard.setVisibility(View.VISIBLE);
        tvLastMessage.setText("收信人：" + to + "\n消息：" + text);
        if (acked) {
            tvLastAck.setText("对方确认收到");
            tvLastAck.setTextColor(getColor(R.color.green));
        } else {
            tvLastAck.setText("对方未确认收到（不代表对方未收到）");
            tvLastAck.setTextColor(getColor(R.color.amber));
        }
    }

    private void fillLastMessage(boolean includeText) {
        String to = Prefs.lastMessageTo(p);
        String text = Prefs.lastMessageText(p);
        if (to.isEmpty() && text.isEmpty()) {
            return;
        }
        if (pendingMessageSend != null) {
            tvMsgStatus.setText("当前消息正在等待发送，请先撤回或等待完成。");
            return;
        }
        etMsgTo.setText(to);
        if (includeText) {
            etMsgText.setText(text);
        }
        hideMsgWarning();
        validateMessageInput();
        etMsgTo.setSelection(etMsgTo.getText().length());
        etMsgText.requestFocus();
        tvMsgStatus.setText("已填入上一条收信人");
    }

    private void onSendMessageClicked() {
        if (pendingMessageSend != null) {
            undoPendingMessage();
            return;
        }
        if (messageSending) {
            tvMsgStatus.setText("上一条消息还在发送，请稍候");
            return;
        }
        String to = AprsPacket.normalizeCallsign(etMsgTo.getText().toString());
        String body = etMsgText.getText().toString().trim();
        if (!AprsPacket.isValidAddressee(to)) {
            tvMsgStatus.setText("收信人格式不正确：最多 9 个字母/数字，可带 -SSID");
            return;
        }
        if (body.isEmpty()) {
            tvMsgStatus.setText("请先填写消息内容");
            return;
        }
        if (!AprsPacket.isValidMessageText(body)) {
            tvMsgStatus.setText("消息只允许可打印 ASCII（不含 | ~ {），最多 67 个字符");
            return;
        }
        boolean useNetwork = cbMsgNetwork.isChecked();
        boolean useAudio = cbMsgAudio.isChecked();
        if (!useNetwork && !useAudio) {
            tvMsgStatus.setText("请至少选择一种发送方式");
            return;
        }

        etMsgTo.setText("");
        etMsgText.setText("");
        hideMsgWarning();
        final String messageId = newMessageId();
        boolean delayed = cbMessageDelay.isChecked();
        if (delayed) {
            final String toSnapshot = to;
            final String bodySnapshot = body;
            final int seconds = currentMessageDelaySeconds();
            pendingMessageTo = toSnapshot;
            pendingMessageText = bodySnapshot;
            pendingMessageId = messageId;
            pendingMessageNetwork = useNetwork;
            pendingMessageAudio = useAudio;
            pendingMessageRemaining = seconds;
            setMessageFieldsEnabled(false, "等待倒计时结束");
            pendingMessageSend = () -> {
                if (pendingMessageSend == null) {
                    return;
                }
                String pendingTo = pendingMessageTo;
                String pendingText = pendingMessageText;
                String pendingId = pendingMessageId;
                Runnable countdown = pendingMessageCountdown;
                pendingMessageSend = null;
                pendingMessageCountdown = null;
                pendingMessageTo = null;
                pendingMessageText = null;
                pendingMessageId = null;
                if (countdown != null) {
                    main.removeCallbacks(countdown);
                }
                setMessageFieldsEnabled(true, "");
                btnSendMessage.setText("发送");
                setSendButtonWithdrawing(false);
                sendMessageNow(pendingTo, pendingText,
                        pendingMessageNetwork, pendingMessageAudio, pendingId);
            };
            pendingMessageCountdown = new Runnable() {
                @Override
                public void run() {
                    if (pendingMessageSend == null) {
                        return;
                    }
                    if (pendingMessageRemaining > 0) {
                        pendingMessageRemaining--;
                        updatePendingMessageUi();
                        if (pendingMessageRemaining > 0) {
                            main.postDelayed(this, 1000L);
                        }
                    }
                }
            };
            updatePendingMessageUi();
            main.postDelayed(pendingMessageSend, seconds * 1000L);
            main.postDelayed(pendingMessageCountdown, 1000L);
        } else {
            btnSendMessage.setText("发送");
            setSendButtonWithdrawing(false);
            sendMessageNow(to, body, useNetwork, useAudio, messageId);
        }
    }

    private void undoPendingMessage() {
        if (pendingMessageSend == null) {
            return;
        }
        main.removeCallbacks(pendingMessageSend);
        main.removeCallbacks(pendingMessageCountdown);
        pendingMessageSend = null;
        pendingMessageCountdown = null;
        String to = pendingMessageTo;
        String body = pendingMessageText;
        pendingMessageTo = null;
        pendingMessageText = null;
        pendingMessageId = null;
        pendingMessageNetwork = false;
        pendingMessageAudio = false;
        setMessageFieldsEnabled(true, "");
        hideMsgWarning();
        etMsgTo.setText(to == null ? "" : to);
        etMsgText.setText(body == null ? "" : body);
        btnSendMessage.setText("发送");
        setSendButtonWithdrawing(false);
        tvMsgStatus.setText("已撤回，未发送。");
    }

    private void sendMessageNow(String to, String body, boolean useNetwork,
                                boolean useAudio, String messageId) {
        if (messageSending) {
            tvMsgStatus.setText("上一条消息还在发送，请稍候");
            return;
        }
        messageSending = true;
        tvMsgStatus.setText("正在发送…");
        io.execute(() -> {
            MessageSender.Result result = MessageSender.send(this, to, body,
                    useNetwork, useAudio, messageId);
            main.post(() -> {
                messageSending = false;
                if (result.ok) {
                    Prefs.setLastMessage(p, to, body, messageId);
                    refreshLastMessageCard();
                }
                tvMsgStatus.setText(result.message);
            });
        });
    }

    private void setupSettingsListeners() {
        cbMessageDelay.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!suppress) {
                Prefs.putBool(p, Prefs.MSG_DELAY_ENABLED, isChecked);
                setMessageDelayFieldsEnabled(isChecked);
            }
        });
        etMessageDelaySeconds.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    try {
                        int value = Integer.parseInt(s.toString().trim());
                        if (value >= 1) {
                            Prefs.put(p, Prefs.MSG_DELAY_SECONDS, String.valueOf(value));
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        });
        etMessageDelaySeconds.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && !suppress) {
                int value = currentMessageDelaySeconds();
                etMessageDelaySeconds.setText(String.valueOf(value));
                Prefs.put(p, Prefs.MSG_DELAY_SECONDS, String.valueOf(value));
            }
        });

        cbSendAck.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!suppress) {
                Prefs.putBool(p, Prefs.SEND_ACK_ENABLED, isChecked);
            }
        });
        cbAutoReply.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!suppress) {
                Prefs.putBool(p, Prefs.AUTO_REPLY_ENABLED, isChecked);
                validateAutoReplyInput();
            }
        });
        cbMsgNotify.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!suppress) {
                Prefs.putBool(p, Prefs.MSG_NOTIFY_ENABLED, isChecked);
            }
        });
        cbParseOnlyOwn.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!suppress) {
                Prefs.putBool(p, Prefs.PARSE_ONLY_OWN_MESSAGES, isChecked);
            }
        });
        etAutoReply.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.AUTO_REPLY_TEXT, s.toString());
                    validateAutoReplyInput();
                }
            }
        });
        etAutoReplyDelay.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    try {
                        int value = Integer.parseInt(s.toString().trim());
                        if (value >= 0 && value <= 60) {
                            Prefs.put(p, Prefs.AUTO_REPLY_DELAY_SECONDS,
                                    String.valueOf(value));
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        });
        etAutoReplyDelay.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && !suppress) {
                normalizeAutoReplyDelayField();
            }
        });

        cbUseNetwork.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppress) {
                return;
            }
            if (!AprsPacket.isAudioCompatibleSsid(Prefs.ssidText(p))) {
                if (!isChecked) {
                    suppress = true;
                    cbUseNetwork.setChecked(true);
                    suppress = false;
                }
                return;
            }
            if (!cbUseNetwork.isChecked() && !cbUseAudio.isChecked()) {
                suppress = true;
                cbUseAudio.setChecked(true);
                suppress = false;
                Toast.makeText(this, "网络和音频至少保留一个，默认音频", Toast.LENGTH_SHORT).show();
            }
            updateAudioControls(cbUseAudio.isChecked());
            persistUsage();
            startReceiversIfNeeded();
        });
        cbUseAudio.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppress) {
                return;
            }
            if (isChecked && !AprsPacket.isAudioCompatibleSsid(Prefs.ssidText(p))) {
                suppress = true;
                cbUseAudio.setChecked(false);
                suppress = false;
                Toast.makeText(this, "当前 SSID 仅支持网络方式，不能启用音频",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            if (!cbUseNetwork.isChecked() && !cbUseAudio.isChecked()) {
                suppress = true;
                cbUseAudio.setChecked(true);
                suppress = false;
                Toast.makeText(this, "网络和音频至少保留一个，默认音频", Toast.LENGTH_SHORT).show();
            }
            updateAudioControls(cbUseAudio.isChecked());
            if (cbUseAudio.isChecked() && cbAudioParse.isChecked()) {
                ensureMicPermission(true);
            }
            persistUsage();
            startReceiversIfNeeded();
        });
        cbAudioParse.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!suppress) {
                if (!isChecked && igateActive()) {
                    suppress = true;
                    cbAudioParse.setChecked(true);
                    suppress = false;
                    Toast.makeText(this, "iGate 需要音频解析接收", Toast.LENGTH_SHORT).show();
                    return;
                }
                Prefs.putBool(p, Prefs.AUDIO_PARSE, isChecked);
                startReceiversIfNeeded();
                if (isChecked && cbUseAudio.isChecked()) {
                    ensureMicPermission(true);
                }
            }
        });
        cbIgate.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppress) {
                return;
            }
            if (isChecked && !igateEligible()) {
                suppress = true;
                cbIgate.setChecked(false);
                suppress = false;
                updateIgateUi();
                Toast.makeText(this, "iGate 需要 SSID=10、信号塔图标、网络开启、音频发送关闭",
                        Toast.LENGTH_LONG).show();
                return;
            }
            if (isChecked && !Prefs.igateLegalConfirmed(p)) {
                suppress = true;
                cbIgate.setChecked(false);
                suppress = false;
                updateIgateUi();
                showIgateLegalGateDialog();
                return;
            }
            if (isChecked) {
                enableIgateNow();
            } else {
                Prefs.putBool(p, Prefs.IGATE_ENABLED, false);
                stopTimerForIgateExit();
                updateIgateUi();
                startReceiversIfNeeded();
            }
        });
        etIgateCooldown.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    try {
                        int value = Integer.parseInt(s.toString().trim());
                        if (value >= 0 && value <= 300) {
                            Prefs.put(p, Prefs.IGATE_COOLDOWN_SECONDS,
                                    String.valueOf(value));
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        });
        etIgateCooldown.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && !suppress) {
                normalizeIgateCooldownField();
            }
        });
        etIgateComment.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.IGATE_COMMENT, s.toString());
                }
            }
        });
        etPreCarrier.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.PRE_CARRIER, s.toString().trim());
                }
            }
        });
        etPreCarrier.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && !suppress) {
                normalizePreCarrier();
            }
        });
        tvGpl.setOnClickListener(v -> showGplDialog());
        setupLegalNotice();
        setupIgateLegalNotice();
        btnClearRecords.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("清空记录")
                .setMessage("确定清空所有收信记录？此操作无法撤销。")
                .setPositiveButton("清空", (d, which) -> {
                    RecordStore.clear(this);
                    refreshRecords();
                    Toast.makeText(this, "收信记录已清空", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("取消", null)
                .show());
        btnSearchRecords.setOnClickListener(v -> showRecordsSearchDialog());
        btnClearSearchRecords.setOnClickListener(v -> {
            if (recordsSearchQuery.isEmpty()) {
                Toast.makeText(this, "当前没有搜索条件", Toast.LENGTH_SHORT).show();
                return;
            }
            recordsSearchQuery = "";
            refreshRecords(true);
            Toast.makeText(this, "已清空搜索", Toast.LENGTH_SHORT).show();
        });
        View.OnClickListener recordsFilterListener = v -> refreshRecords(true);
        cbRecordsAudio.setOnClickListener(recordsFilterListener);
        cbRecordsNetwork.setOnClickListener(recordsFilterListener);
        cbRecordsDirected.setOnClickListener(recordsFilterListener);
        cbRecordsPosition.setOnClickListener(recordsFilterListener);
        cbRecordsReceived.setOnClickListener(recordsFilterListener);
        cbRecordsSent.setOnClickListener(recordsFilterListener);

        InputFilter callsignFilter = (source, start, end, dest, dstart, dend) -> {
            if (source == null) {
                return null;
            }
            StringBuilder out = new StringBuilder();
            for (int i = start; i < end; i++) {
                char c = Character.toUpperCase(source.charAt(i));
                if ((c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) {
                    out.append(c);
                }
            }
            return out.toString();
        };
        etCallsign.setFilters(new InputFilter[]{
                new InputFilter.LengthFilter(7), callsignFilter
        });
        etCallsign.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.CALLSIGN,
                            s.toString().trim().toUpperCase(Locale.US));
                    updateIdentityPreview();
                }
            }
        });
        etCallsign.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && !suppress) {
                String value = etCallsign.getText().toString().trim().toUpperCase(Locale.US);
                Prefs.put(p, Prefs.CALLSIGN, value);
                updateIdentityPreview();
            }
        });

        btnSaveSsid.setOnClickListener(v -> saveSsidFromField());

        btnIcon.setOnClickListener(v -> showIconPicker());
        tvPathExamples.setOnClickListener(v -> showPathPresets());
        tvSsidListLink.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("规范 SSID 列表")
                .setMessage(Icons.ssidDialogText())
                .setPositiveButton("关闭", null)
                .show());

        etServer.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.SERVER, s.toString().trim());
                    tvTestStatus.setText("设置已修改，尚未测试。");
                }
            }
        });
        etPort.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.PORT, s.toString().trim());
                    tvTestStatus.setText("设置已修改，尚未测试。");
                }
            }
        });
        btnTestServer.setOnClickListener(v -> testServer());
        btnRestoreServer.setOnClickListener(v -> {
            suppress = true;
            etServer.setText(Prefs.DEF_SERVER);
            etPort.setText(Prefs.DEF_PORT);
            suppress = false;
            Prefs.put(p, Prefs.SERVER, Prefs.DEF_SERVER);
            Prefs.put(p, Prefs.PORT, Prefs.DEF_PORT);
            tvTestStatus.setText("已恢复默认服务器，尚未测试。");
            Toast.makeText(this, "已恢复默认服务器", Toast.LENGTH_SHORT).show();
        });

        cbFuzzy.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppress) {
                return;
            }
            Prefs.putBool(p, Prefs.FUZZY, isChecked);
            setFuzzyFieldsEnabled(isChecked);
        });
        etFuzzyRadius.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.FUZZY_RADIUS, s.toString().trim());
                }
            }
        });
        etFuzzyRadius.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && !suppress) {
                normalizeFuzzyRadius();
            }
        });
        cbOnlineAlt.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!suppress) {
                Prefs.putBool(p, Prefs.ONLINE_ALT, isChecked);
            }
        });

        btnBatteryOpt.setOnClickListener(v -> requestIgnoreBatteryOptimizations());
        btnAppBattery.setOnClickListener(v -> openAppDetails());
        btnLocationSettings.setOnClickListener(v -> openLocationSettings());
        btnPrecise.setOnClickListener(v -> requestPreciseLocation());
        btnBackgroundLocation.setOnClickListener(v -> requestBackgroundFromSettings());
        btnNotification.setOnClickListener(v -> requestNotificationPermission(false));
    }

    private void persistUsage() {
        Prefs.putBool(p, Prefs.USE_NETWORK, cbUseNetwork.isChecked());
        Prefs.putBool(p, Prefs.USE_AUDIO, cbUseAudio.isChecked());
    }

    private void normalizePreCarrier() {
        int value;
        try {
            value = Integer.parseInt(etPreCarrier.getText().toString().trim());
        } catch (NumberFormatException e) {
            value = 300;
        }
        value = Math.max(0, Math.min(900, value));
        suppress = true;
        etPreCarrier.setText(String.valueOf(value));
        suppress = false;
        Prefs.put(p, Prefs.PRE_CARRIER, String.valueOf(value));
    }

    private void ensureMicPermission(boolean request) {
        if (!cbUseAudio.isChecked() || !cbAudioParse.isChecked()) {
            updateMicStatus();
            return;
        }
        boolean granted = Build.VERSION.SDK_INT < 23
                || checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
        if (granted) {
            updateMicStatus();
            startReceiversIfNeeded();
            return;
        }
        updateMicStatus();
        if (request) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
        }
    }

    private void updateAudioControls(boolean audioEnabled) {
        if (audioPrecarrierBlock == null || audioParseBlock == null) {
            return;
        }
        boolean igateOn = igateActive();
        boolean receiveEnabled = audioEnabled || igateOn;
        float alpha = audioEnabled ? 1f : 0.38f;
        audioPrecarrierBlock.setAlpha(alpha);
        audioParseBlock.setAlpha(receiveEnabled ? 1f : 0.38f);
        etPreCarrier.setEnabled(audioEnabled);
        etPreCarrier.setFocusable(audioEnabled);
        etPreCarrier.setClickable(audioEnabled);
        cbAudioParse.setEnabled(receiveEnabled);
        levelMeter.setEnabled(receiveEnabled);
        tvLevelLabel.setTextColor(getColor(receiveEnabled ? R.color.ink : R.color.muted));
        cbAudioParse.setTextColor(getColor(receiveEnabled ? R.color.ink : R.color.muted));
        if (!audioEnabled) {
            etPreCarrier.clearFocus();
        }
        updateMicStatus();
    }

    private void updateMicStatus() {
        if (tvMicStatus == null) {
            return;
        }
        boolean igateOn = igateActive();
        if (!cbUseAudio.isChecked() && !igateOn) {
            tvMicStatus.setText("音频接收未启用；勾选音频后才会请求麦克风权限。");
            return;
        }
        if (!cbAudioParse.isChecked()) {
            tvMicStatus.setText(igateOn
                    ? "iGate 需要开启音频解析才能接收射频。"
                    : "音频解析已关闭，麦克风未占用；音频发送仍可用。");
            return;
        }
        boolean granted = Build.VERSION.SDK_INT < 23
                || checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
        if (!granted) {
            tvMicStatus.setText("麦克风未授权；音频仍可发送，只是无法解析接收。");
        } else if (audioServiceRunning) {
            tvMicStatus.setText("音频接收服务运行中（后台可用，通知栏可停）。");
        } else {
            tvMicStatus.setText("麦克风已授权，音频后台服务准备中…");
        }
    }

    private void startReceiversIfNeeded() {
        boolean igateOn = igateActive();
        boolean audioReceiveWanted = cbAudioParse.isChecked()
                && (cbUseAudio.isChecked() || igateOn);
        if (!audioReceiveWanted) {
            stopAudioService();
        } else if (Build.VERSION.SDK_INT < 23
                || checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            startAudioService();
        } else {
            stopAudioService();
        }

        boolean networkWanted = cbUseNetwork.isChecked()
                && !igateOn
                && !Prefs.callsign(p).trim().isEmpty();
        if (!networkWanted) {
            if (networkReceiver != null) {
                stopNetworkReceiver();
            }
            if (tvNetworkStatus != null) {
                if (igateOn) {
                    tvNetworkStatus.setText("iGate 仅上传，网络接收已关闭。");
                } else {
                    tvNetworkStatus.setText(cbUseNetwork.isChecked()
                            ? "网络接收等待呼号。" : "网络接收未启用。");
                }
            }
        } else {
            String signature = networkSignature();
            if (networkReceiver == null || !networkReceiver.isRunning()
                    || !signature.equals(lastNetworkSignature)) {
                stopNetworkReceiver();
                lastNetworkSignature = signature;
                if (tvNetworkStatus != null) {
                    tvNetworkStatus.setText("网络接收连接中…");
                }
                networkReceiver = new NetworkReceiver(this, new NetworkReceiver.Listener() {
                    @Override
                    public void onRecord(RecordEntry entry) {
                        if (currentPage == PAGE_RECORDS) {
                            refreshRecords();
                        }
                    }

                    @Override
                    public void onStatus(String status) {
                        if (tvNetworkStatus != null) {
                            main.post(() -> tvNetworkStatus.setText(status));
                        }
                    }
                });
                networkReceiver.start();
            }
        }
        updateMicStatus();
        updateIgateUi();
    }

    private String networkSignature() {
        return Prefs.callsign(p) + "|" + Prefs.ssidText(p) + "|"
                + Prefs.server(p) + "|" + Prefs.port(p);
    }

    private void startAudioService() {
        if (audioServiceRunning) {
            return;
        }
        Intent intent = new Intent(this, AudioReceiveService.class)
                .setAction(AudioReceiveService.ACTION_START);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(intent);
            } else {
                startService(intent);
            }
            audioServiceRunning = true;
            updateMicStatus();
        } catch (RuntimeException e) {
            audioServiceRunning = false;
            if (tvMicStatus != null) {
                tvMicStatus.setText("音频后台服务启动失败：" + e.getMessage());
            }
        }
    }

    private void stopAudioService() {
        audioServiceRunning = false;
        try {
            stopService(new Intent(this, AudioReceiveService.class));
        } catch (RuntimeException ignored) {
        }
        if (levelMeter != null) {
            levelMeter.setLevel(0);
        }
        updateMicStatus();
    }

    private void stopNetworkReceiver() {
        if (networkReceiver != null) {
            networkReceiver.stop();
            networkReceiver = null;
        }
        lastNetworkSignature = "";
        if (tvNetworkStatus != null) {
            tvNetworkStatus.setText("网络接收已停止。");
        }
    }

    private void showRecordsSearchDialog() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(recordsSearchQuery);
        input.setSelection(input.getText().length());
        input.setHint("输入任意文本");
        input.setPadding(dp(20), dp(8), dp(20), dp(8));
        AlertDialog dialog = new AlertDialog.Builder(this)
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
                    getSystemService(INPUT_METHOD_SERVICE);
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
        status.append(" · ").append(shown).append('/').append(total).append(" 条");
        recordsFilterStatus.setText(status.toString());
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
        final java.util.List<RecordEntry> entries;
        final int total;

        RecordRenderResult(int mode, java.util.List<RecordEntry> entries, int total) {
            this.mode = mode;
            this.entries = entries;
            this.total = total;
        }

        int shown() {
            return entries == null ? 0 : entries.size();
        }
    }

    /**
     * Shows the records page immediately with a loading line, then loads,
     * filters and lays out the records on one low-priority worker.  The UI
     * thread is never asked to parse the JSON or build the long Spannable.
     */
    private void refreshRecords() {
        refreshRecords(false);
    }

    private void refreshRecords(boolean resetScroll) {
        if (recordsContainer == null || currentPage != PAGE_RECORDS) {
            return;
        }
        recordsResetScrollOnApply = resetScroll;
        final int generation = ++recordsGeneration;
        if (recordsTask != null) {
            recordsTask.cancel(true);
        }
        if (recordsRendered == 0 || recordsContainer.getText().length() == 0) {
            recordsContainer.setTextColor(getColor(R.color.muted));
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
                        AprsPacket.source(Prefs.callsign(p), Prefs.ssidText(p))),
                getColor(R.color.ink),
                getColor(R.color.muted),
                getColor(R.color.green),
                getColor(R.color.amber));
        recordsSnapshot = snapshot;
        recordsTask = recordsExecutor.submit(() -> {
            RecordRenderResult result = loadRecordsForDisplay(snapshot, generation);
            if (result == null) {
                return;
            }
            runOnUiThread(() -> applyRecordsResult(result, generation));
        });
    }

    private RecordRenderResult loadRecordsForDisplay(RecordFilterSnapshot snapshot,
                                                      int generation) {
        java.util.List<RecordEntry> all = RecordStore.load(this);
        if (Thread.currentThread().isInterrupted() || generation != recordsGeneration) {
            return null;
        }
        java.util.List<RecordEntry> list = new java.util.ArrayList<>();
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
                    java.util.Collections.emptyList(), 0);
        }
        if (!snapshot.anySelected()) {
            return new RecordRenderResult(RecordRenderResult.MODE_NO_CONTENT,
                    java.util.Collections.emptyList(), all.size());
        }
        if (!snapshot.anyDirection()) {
            return new RecordRenderResult(RecordRenderResult.MODE_NO_DIRECTION,
                    java.util.Collections.emptyList(), all.size());
        }
        if (list.isEmpty()) {
            return new RecordRenderResult(RecordRenderResult.MODE_NO_MATCH,
                    java.util.Collections.emptyList(), all.size());
        }
        return new RecordRenderResult(RecordRenderResult.MODE_DATA,
                list, all.size());
    }

    private void applyRecordsResult(RecordRenderResult result, int generation) {
        if (generation != recordsGeneration || currentPage != PAGE_RECORDS
                || isFinishing() || isDestroyed()) {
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
            recordsContainer.setTextColor(getColor(R.color.muted));
            recordsContainer.setText("暂无记录。音频收到并解析成功的 APRS 信号，或网络收到发给本机呼号-SSID 的定向消息，会显示在这里。");
            restoreRecordsScroll(targetScroll);
            return;
        }
        if (result.mode == RecordRenderResult.MODE_NO_CONTENT) {
            recordsContainer.setTextColor(getColor(R.color.muted));
            recordsContainer.setText("四个内容选项都未勾选，记录已隐藏。勾选音频、网络、定向消息或位置后再查看。");
            restoreRecordsScroll(targetScroll);
            return;
        }
        if (result.mode == RecordRenderResult.MODE_NO_DIRECTION) {
            recordsContainer.setTextColor(getColor(R.color.muted));
            recordsContainer.setText("收取和发送都未勾选，记录已隐藏。勾选后再查看。");
            restoreRecordsScroll(targetScroll);
            return;
        }
        if (result.mode == RecordRenderResult.MODE_NO_MATCH) {
            recordsContainer.setTextColor(getColor(R.color.muted));
            recordsContainer.setText("没有符合当前搜索或显示条件的记录。");
            restoreRecordsScroll(targetScroll);
            return;
        }
        recordsContainer.setTextColor(getColor(R.color.ink));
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
        int end = Math.min(start + 20, recordsFiltered.size());
        int base = recordsContainer.length();
        java.util.List<Integer> localStarts = new java.util.ArrayList<>();
        SpannableStringBuilder block = buildRecordsBlock(start, end, localStarts);
        for (int i = 0; i < localStarts.size(); i++) {
            recordStartOffsets.add(base + localStarts.get(i));
        }
        recordsContainer.append(block);
        recordsRendered = end;
    }

    private SpannableStringBuilder buildRecordsBlock(int start, int end,
                                                      java.util.List<Integer> localStarts) {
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
                    openSendTo(replyTo);
                }

                @Override
                public void updateDrawState(TextPaint ds) {
                    ds.setUnderlineText(false);
                }
            }, itemStart, text.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return text;
    }

    private void maybeLoadMoreRecords() {
        if (!recordsUserScrolled || recordsScrollView == null
                || recordsContainer == null || recordsSnapshot == null
                || recordsRendered >= recordsFiltered.size()) {
            return;
        }
        Layout layout = recordsContainer.getLayout();
        if (layout == null) {
            return;
        }
        int bottom = recordsScrollView.getScrollY() + recordsScrollView.getHeight()
                - recordsScrollView.getPaddingBottom();
        int line = layout.getLineForVertical(Math.max(0, bottom));
        int charOffset = layout.getLineStart(line);
        int index = findRecordIndex(recordStartOffsets, charOffset);
        if (index < 0) {
            return;
        }
        int remainingInLoadedPage = recordsRendered - (index + 1);
        if (remainingInLoadedPage <= 10) {
            appendRecordBatch();
        }
    }

    private int findRecordIndex(java.util.List<Integer> starts, int charOffset) {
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

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void showGplDialog() {
        String summary = "GPL-3.0 中文要点（非法律文本，以英文原文为准）：\n\n"
                + "1. 可以自由运行、研究、修改、复制和分发本软件。\n"
                + "2. 分发修改版或衍生作品时，必须继续使用 GPL-3.0，并向接收者提供完整对应源代码。\n"
                + "3. 分发二进制时必须同时提供对应源代码，或提供有效的书面获取方式。\n"
                + "4. 修改版必须显著标注修改内容和日期，保留版权、许可与无担保声明。\n"
                + "5. 不得对 GPL 授予的权利附加额外限制；不得用专利或技术措施限制用户修改、运行。\n"
                + "6. 适用时须提供安装信息（Anti-Tivoization），保证用户能安装修改版。\n"
                + "7. 贡献者授予专利许可；不得对下游接收者追加歧视性专利限制。\n"
                + "8. 违反许可会终止授权；停止违规后可按规定恢复。\n"
                + "9. 本软件不提供担保，作者/分发者责任受限。\n"
                + "10. 完整法律条款以英文原文为准。\n\n"
                + "—— 以下为 GPL-3.0 英文完整原文 ——\n\n";
        String english = "";
        try (InputStream in = getResources().openRawResource(R.raw.gpl3)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
            }
            english = new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            english = "GPL-3.0 英文原文读取失败：" + e.getMessage();
        }
        TextView content = new TextView(this);
        content.setText(summary + english);
        content.setTextColor(getColor(R.color.ink));
        content.setTextSize(11);
        content.setLineSpacing(dp(2), 1f);
        content.setTextIsSelectable(true);
        content.setPadding(dp(18), dp(4), dp(18), dp(10));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        int height = (int) (getResources().getDisplayMetrics().heightPixels * 0.62f);
        scroll.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, height));
        new AlertDialog.Builder(this)
                .setTitle("GPL-3.0 主要要求")
                .setView(scroll)
                .setPositiveButton("关闭", null)
                .show();
    }

    private void setupLegalNotice() {
        String text = "APRS 是业余无线电服务。请使用自己的合法呼号，并遵守当地无线电管理与 APRS-IS 使用规范。";
        SpannableString span = new SpannableString(text);
        addLegalSpan(span, "合法呼号", this::showCallsignLegalDialog);
        addLegalSpan(span, "无线电管理", this::showRadioLegalDialog);
        addLegalSpan(span, "APRS-IS 使用规范", this::showAprsisLegalDialog);
        tvLegalNotice.setText(span);
        tvLegalNotice.setMovementMethod(LinkMovementMethod.getInstance());
        tvLegalNotice.setHighlightColor(Color.TRANSPARENT);
    }

    private void setupIgateLegalNotice() {
        if (tvIgateLegalNotice == null) {
            return;
        }
        String text = "iGate 是把收到的射频 APRS 数据单向转发到 APRS-IS 的接收网关，不发射射频，也不向 RF 下发。使用 iGate 功能需遵守业余无线电台管理、个人信息与数据保护及 APRS-IS iGate 规范。";
        SpannableString span = new SpannableString(text);
        addLegalSpan(span, "业余无线电台管理", this::showIgateRadioLegalDialog);
        addLegalSpan(span, "个人信息与数据保护", this::showIgateDataLegalDialog);
        addLegalSpan(span, "APRS-IS iGate 规范", this::showIgateSpecDialog);
        tvIgateLegalNotice.setText(span);
        tvIgateLegalNotice.setMovementMethod(LinkMovementMethod.getInstance());
        tvIgateLegalNotice.setHighlightColor(Color.TRANSPARENT);
    }

    private String igateTermTitle(int index) {
        if (index == 0) {
            return "业余无线电台与 iGate（摘要）";
        }
        if (index == 1) {
            return "iGate 数据与隐私（摘要）";
        }
        return "APRS-IS iGate 规范（摘要）";
    }

    private String igateTermBody(int index) {
        if (index == 0) {
            return "业余无线电台与 iGate（摘要）\n\n"
                    + "1. iGate 的接收型上传不发射射频，但接收机、业余电台的设置和使用仍可能受当地业余无线电管理规定约束。\n"
                    + "2. 应使用本人合法呼号和有效操作资格；不得冒用他人呼号，不得接收、传播依法禁止接收的内容。\n"
                    + "3. 不同国家和地区对收信机、业余电台和网络网关的管理口径可能不同；如有疑问，应先咨询当地无线电管理机构。\n"
                    + "4. 相关依据包括《中华人民共和国无线电管理条例》《业余无线电台管理办法》等。\n\n"
                    + "本摘要仅供理解，不构成法律意见；具体以现行法规和当地无线电管理机构要求为准。";
        }
        if (index == 1) {
            return "iGate 数据与隐私（摘要）\n\n"
                    + "1. APRS 呼号、位置、路径、短信和状态可能与其他信息结合识别到个人；把射频数据上传到公开 APRS-IS 属于收集、传输和公开处理。\n"
                    + "2. 应遵循合法、正当、必要和诚信原则，只上传实现 iGate 目的所需的数据，不额外收集、拼接或公开敏感信息。\n"
                    + "3. 接收和上传他人数据时，应尊重通信秘密、个人信息权益和当地数据保护规定；不得用于跟踪、骚扰或其他违法用途。\n"
                    + "4. 使用境外 APRS-IS 服务器时，可能涉及数据出境；应按适用法律和服务器政策评估。\n"
                    + "5. 相关依据包括《个人信息保护法》《数据安全法》《网络安全法》等。\n\n"
                    + "本摘要仅供理解，不构成法律意见；具体以现行法规和专业意见为准。";
        }
        return "APRS-IS iGate 规范（摘要）\n\n"
                + "1. iGate 只上传从射频收到、校验有效的 APRS 分组；不上传来自 APRS-IS 的分组。\n"
                + "2. 接收型 iGate 不发射、不下发，上传路径使用 qAO,呼号-10；不修改数据部分。\n"
                + "3. 不转发 TCPIP、TCPXX、NOGATE、RFONLY、已有 q 构造、第三方 } 包和通用查询 ?。\n"
                + "4. 应做重复包抑制和同呼号速率限制，避免重复上传和 flooding。\n"
                + "5. 使用真实、合法的呼号和 APRS-IS 登录；遵守所连服务器政策和 APRS-IS 文档。\n"
                + "6. 参考 APRS-IS IGate Design / IGate Details 和 APRS Protocol Reference。\n\n"
                + "本摘要仅供理解，具体以 APRS-IS 官方文档和服务器政策为准。";
    }

    private TextView makeGateButton(String text, int background, int color) {
        TextView button = new TextView(this);
        button.setText(text);
        button.setTextSize(14);
        button.setTextColor(getColor(color));
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER);
        button.setBackgroundResource(background);
        button.setClickable(true);
        button.setFocusable(true);
        button.setMinHeight(dp(46));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, dp(46), 1f);
        params.setMargins(dp(4), 0, dp(4), 0);
        button.setLayoutParams(params);
        return button;
    }

    private void configureGateWindow(Dialog dialog) {
        Window window = dialog.getWindow();
        if (window == null) {
            return;
        }
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.92f);
        window.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
    }

    private void showIgateLegalGateDialog() {
        final boolean[] confirmed = new boolean[]{false, false, false};
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(16), dp(18), dp(14));
        root.setBackgroundResource(R.drawable.bg_card);

        TextView title = new TextView(this);
        title.setText("开启 iGate 前请确认");
        title.setTextColor(getColor(R.color.ink));
        title.setTextSize(18);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        ScrollView scroll = new ScrollView(this);
        TextView body = new TextView(this);
        body.setTextSize(13);
        body.setTextColor(getColor(R.color.ink));
        body.setLineSpacing(dp(2), 1f);
        body.setPadding(0, dp(8), 0, 0);
        scroll.addView(body, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(330)));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(0, dp(10), 0, 0);
        TextView left = makeGateButton("请点击蓝色文本",
                R.drawable.bg_light_btn, R.color.muted);
        TextView right = makeGateButton("取消",
                R.drawable.bg_primary_btn, R.color.white);
        buttons.addView(left);
        buttons.addView(right);
        root.addView(buttons);
        dialog.setContentView(root);
        dialog.show();
        configureGateWindow(dialog);

        final Runnable[] refresh = new Runnable[1];
        refresh[0] = () -> refreshIgateGateDialog(body, left, confirmed, refresh[0]);
        refresh[0].run();
        right.setOnClickListener(v -> dialog.dismiss());
        left.setOnClickListener(v -> {
            if (!allIgateTermsConfirmed(confirmed)) {
                return;
            }
            Prefs.putBool(p, Prefs.IGATE_LEGAL_CONFIRMED, true);
            dialog.dismiss();
            suppress = true;
            cbIgate.setChecked(true);
            suppress = false;
            enableIgateNow();
        });
    }

    private boolean allIgateTermsConfirmed(boolean[] confirmed) {
        return confirmed[0] && confirmed[1] && confirmed[2];
    }

    private SpannableStringBuilder buildIgateGateBody(boolean[] confirmed,
                                                       Runnable refresh) {
        String text = "iGate 是把收到的射频 APRS 数据单向转发到 APRS-IS 的接收网关，不发射射频，也不向 RF 下发。使用 iGate 功能需遵守业余无线电台管理、个人信息与数据保护及 APRS-IS iGate 规范。";
        SpannableStringBuilder builder = new SpannableStringBuilder(text);
        String[] terms = {"业余无线电台管理", "个人信息与数据保护", "APRS-IS iGate 规范"};
        for (int i = 0; i < terms.length; i++) {
            final int index = i;
            final String term = terms[i];
            int start = text.indexOf(term);
            if (start < 0) {
                continue;
            }
            ClickableSpan span = new ClickableSpan() {
                @Override
                public void onClick(View widget) {
                    showIgateTermDialog(index, confirmed, refresh);
                }

                @Override
                public void updateDrawState(TextPaint ds) {
                    ds.setColor(getColor(confirmed[index]
                            ? R.color.purple : R.color.link_blue));
                    ds.setUnderlineText(false);
                    ds.setTypeface(Typeface.DEFAULT_BOLD);
                }
            };
            builder.setSpan(span, start, start + term.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return builder;
    }

    private void refreshIgateGateDialog(TextView body, TextView left,
                                        boolean[] confirmed, Runnable refresh) {
        body.setText(buildIgateGateBody(confirmed, refresh));
        body.setMovementMethod(LinkMovementMethod.getInstance());
        body.setHighlightColor(Color.TRANSPARENT);
        boolean all = allIgateTermsConfirmed(confirmed);
        if (all) {
            left.setText("确认开启");
            left.setBackgroundResource(R.drawable.bg_danger_btn);
            left.setTextColor(getColor(R.color.white));
            left.setAlpha(1f);
            left.setEnabled(true);
        } else {
            left.setText("请点击蓝色文本");
            left.setBackgroundResource(R.drawable.bg_light_btn);
            left.setTextColor(getColor(R.color.muted));
            left.setAlpha(0.6f);
            left.setEnabled(false);
        }
    }

    private void showIgateTermDialog(int index, boolean[] confirmed, Runnable refresh) {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(16), dp(18), dp(14));
        root.setBackgroundResource(R.drawable.bg_card);

        TextView title = new TextView(this);
        title.setText(igateTermTitle(index));
        title.setTextColor(getColor(R.color.ink));
        title.setTextSize(17);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        ScrollView scroll = new ScrollView(this);
        TextView body = new TextView(this);
        body.setText(igateTermBody(index));
        body.setTextSize(13);
        body.setTextColor(getColor(R.color.ink));
        body.setLineSpacing(dp(2), 1f);
        body.setTextIsSelectable(true);
        body.setPadding(0, dp(8), 0, 0);
        scroll.addView(body, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(360)));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(0, dp(10), 0, 0);
        final TextView confirm = makeGateButton("确认（10）",
                R.drawable.bg_danger_light_btn, R.color.red);
        TextView cancel = makeGateButton("取消",
                R.drawable.bg_primary_btn, R.color.white);
        confirm.setEnabled(false);
        confirm.setAlpha(0.45f);
        buttons.addView(confirm);
        buttons.addView(cancel);
        root.addView(buttons);
        dialog.setContentView(root);
        dialog.show();
        configureGateWindow(dialog);

        Handler handler = new Handler(Looper.getMainLooper());
        final int[] remaining = {10};
        final Runnable[] tick = new Runnable[1];
        tick[0] = () -> {
            if (remaining[0] > 1) {
                remaining[0]--;
                confirm.setText("确认（" + remaining[0] + "）");
                handler.postDelayed(tick[0], 1000L);
            } else {
                confirm.setText("确认");
                confirm.setEnabled(true);
                confirm.setAlpha(1f);
            }
        };
        handler.postDelayed(tick[0], 1000L);
        dialog.setOnDismissListener(d -> handler.removeCallbacks(tick[0]));
        cancel.setOnClickListener(v -> dialog.dismiss());
        confirm.setOnClickListener(v -> {
            if (!confirm.isEnabled()) {
                return;
            }
            confirmed[index] = true;
            refresh.run();
            dialog.dismiss();
        });
    }

    private void showIgateRadioLegalDialog() {
        showLegalDialog("业余无线电台与 iGate（摘要）",
                "业余无线电台与 iGate（摘要）\n\n"
                        + "1. iGate 的接收型上传不发射射频，但接收机、业余电台的设置和使用仍可能受当地业余无线电管理规定约束。\n"
                        + "2. 应使用本人合法呼号和有效操作资格；不得冒用他人呼号，不得接收、传播依法禁止接收的内容。\n"
                        + "3. 不同国家和地区对收信机、业余电台和网络网关的管理口径可能不同；如有疑问，应先咨询当地无线电管理机构。\n"
                        + "4. 相关依据包括《中华人民共和国无线电管理条例》《业余无线电台管理办法》等。\n\n"
                        + "本摘要仅供理解，不构成法律意见；具体以现行法规和当地无线电管理机构要求为准。");
    }

    private void showIgateDataLegalDialog() {
        showLegalDialog("iGate 数据与隐私（摘要）",
                "iGate 数据与隐私（摘要）\n\n"
                        + "1. APRS 呼号、位置、路径、短信和状态可能与其他信息结合识别到个人；把射频数据上传到公开 APRS-IS 属于收集、传输和公开处理。\n"
                        + "2. 应遵循合法、正当、必要和诚信原则，只上传实现 iGate 目的所需的数据，不额外收集、拼接或公开敏感信息。\n"
                        + "3. 接收和上传他人数据时，应尊重通信秘密、个人信息权益和当地数据保护规定；不得用于跟踪、骚扰或其他违法用途。\n"
                        + "4. 使用境外 APRS-IS 服务器时，可能涉及数据出境；应按适用法律和服务器政策评估。\n"
                        + "5. 相关依据包括《个人信息保护法》《数据安全法》《网络安全法》等。\n\n"
                        + "本摘要仅供理解，不构成法律意见；具体以现行法规和专业意见为准。");
    }

    private void showIgateSpecDialog() {
        showLegalDialog("APRS-IS iGate 规范（摘要）",
                "APRS-IS iGate 规范（摘要）\n\n"
                        + "1. iGate 只上传从射频收到、校验有效的 APRS 分组；不上传来自 APRS-IS 的分组。\n"
                        + "2. 接收型 iGate 不发射、不下发，上传路径使用 qAO,呼号-10；不修改数据部分。\n"
                        + "3. 不转发 TCPIP、TCPXX、NOGATE、RFONLY、已有 q 构造、第三方 } 包和通用查询 ?。\n"
                        + "4. 应做重复包抑制和同呼号速率限制，避免重复上传和 flooding。\n"
                        + "5. 使用真实、合法的呼号和 APRS-IS 登录；遵守所连服务器政策和 APRS-IS 文档。\n"
                        + "6. 参考 APRS-IS IGate Design / IGate Details 和 APRS Protocol Reference。\n\n"
                        + "本摘要仅供理解，具体以 APRS-IS 官方文档和服务器政策为准。");
    }

    private void addLegalSpan(SpannableString text, String term, Runnable action) {
        int start = text.toString().indexOf(term);
        if (start < 0) {
            return;
        }
        ClickableSpan span = new ClickableSpan() {
            @Override
            public void onClick(View widget) {
                action.run();
            }

            @Override
            public void updateDrawState(TextPaint ds) {
                ds.setColor(getColor(R.color.link_blue));
                ds.setUnderlineText(false);
                ds.setTypeface(Typeface.DEFAULT_BOLD);
            }
        };
        text.setSpan(span, start, start + term.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private void showCallsignLegalDialog() {
        showLegalDialog("合法呼号相关要求",
                "合法呼号与使用要求（摘要）\n\n"
                        + "1. 业余无线电台呼号由无线电管理机构指配，不得冒用、转借、伪造或擅自更改。\n"
                        + "2. 使用呼号应与本人操作证书、电台执照及许可类别相符，并在许可的频段、功率和操作范围内使用。\n"
                        + "3. APRS 的 SSID（如 -1、-5）只是分组标识，不改变呼号归属，也不等同于操作证书或电台执照。\n"
                        + "4. 发送信标或消息时应使用本人合法呼号，不得使用他人呼号或虚假呼号。\n"
                        + "5. 不得利用业余无线电台从事违法活动、干扰合法通信或发送与业余业务无关的内容。\n"
                        + "6. 相关依据包括《中华人民共和国无线电管理条例》《业余无线电台管理办法》等。\n\n"
                        + "本摘要仅供理解，具体以现行法规、官方文本及当地无线电管理机构要求为准。");
    }

    private void showRadioLegalDialog() {
        showLegalDialog("无线电管理相关法规",
                "无线电管理相关要求（摘要）\n\n"
                        + "1. 无线电频谱资源属于国家所有；使用无线电频率、设置无线电台（站）应依法办理许可或相关手续。\n"
                        + "2. 无线电发射设备应符合国家规定的技术标准，不得擅自改变频率、功率、天线等参数。\n"
                        + "3. 不得对合法无线电业务造成有害干扰；发现干扰应停止发射并按要求报告。\n"
                        + "4. 本软件只生成音频数据和 APRS-IS 网络数据，本身不直接发射射频。\n"
                        + "5. 如果通过音频线或声耦合把音频接入手台/发射机并实际发射射频，操作者必须具备相应资格，并遵守执照、频段、功率、内容和干扰管理要求。\n"
                        + "6. APRS-IS 是互联网数据网络，不属于无线电发射。\n"
                        + "7. 相关依据包括《中华人民共和国无线电管理条例》《业余无线电台管理办法》等。\n\n"
                        + "本摘要仅供理解，具体以现行法规、官方文本及当地无线电管理机构要求为准。");
    }

    private void showAprsisLegalDialog() {
        showLegalDialog("APRS-IS 使用规范",
                "APRS-IS 使用规范（摘要）\n\n"
                        + "1. 使用真实、合法的业余呼号登录 APRS-IS，不得冒用他人呼号。\n"
                        + "2. 不发送垃圾信息、重复报文、误导信息或与 APRS 无关的内容；不进行广域 flooding。\n"
                        + "3. 路径和 q 构造应遵循 APRS-IS 规则。普通客户端建议使用 TCPIP* 并让服务器自动追加 q 构造，不要伪造网关或服务器标识。\n"
                        + "4. 定向消息只发送给目标电台；尊重服务器使用政策、速率限制和数据公开性。\n"
                        + "5. APRS-IS 上的位置和消息会进入公开网络，应注意隐私；可使用本机的坐标模糊功能。\n"
                        + "6. 不得利用 APRS-IS 从事违法、干扰或未经授权的活动。\n"
                        + "7. 具体以 APRS-IS 文档、所连服务器政策及当地法规为准。\n\n"
                        + "本摘要仅供理解，具体以官方文本和服务器政策为准。");
    }

    private void showLegalDialog(String title, String body) {
        TextView content = new TextView(this);
        content.setText(body);
        content.setTextColor(getColor(R.color.ink));
        content.setTextSize(13);
        content.setLineSpacing(dp(2), 1f);
        content.setTextIsSelectable(true);
        content.setPadding(dp(18), dp(4), dp(18), dp(10));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        int height = (int) (getResources().getDisplayMetrics().heightPixels * 0.62f);
        scroll.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, height));
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(scroll)
                .setPositiveButton("关闭", null)
                .show();
    }

    private void beginRelocate() {
        if (relocating) {
            return;
        }
        if (!LocationHelper.hasAny(this)) {
            pendingAction = PENDING_RELOCATE;
            requestLocationPermissions();
            return;
        }
        if (!LocationHelper.isLocationEnabled(this)) {
            showLocationDisabledDialog();
            return;
        }
        relocating = true;
        btnRelocate.setText("定位中…");
        btnRelocate.setAlpha(0.65f);
        btnRelocate.setEnabled(false);
        tvStatus.setText("正在获取一次性定位…");
        tvStatus.setTextColor(getColor(R.color.muted));
        final boolean wantAltitude = cbSendAlt.isChecked();
        final boolean wantMotion = cbSendMotion.isChecked();
        LocationHelper.requestOnce(this, LocationHelper.DEFAULT_TIMEOUT_MS,
                wantAltitude, wantMotion, new LocationHelper.Callback() {
                    @Override
                    public void onFix(LocationHelper.Fix fix) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        relocating = false;
                        btnRelocate.setText("重新定位");
                        btnRelocate.setAlpha(1f);
                        btnRelocate.setEnabled(true);
                        applyRelocatedFix(fix, wantAltitude, wantMotion);
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        relocating = false;
                        btnRelocate.setText("重新定位");
                        btnRelocate.setAlpha(1f);
                        btnRelocate.setEnabled(true);
                        tvStatus.setText("定位失败：" + message);
                        tvStatus.setTextColor(getColor(R.color.red));
                        Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void applyRelocatedFix(LocationHelper.Fix fix,
                                  boolean wantAltitude, boolean wantMotion) {
        String lonDms = AprsPacket.formatLonDms(fix.lon);
        String latDms = AprsPacket.formatLatDms(fix.lat);
        String speedText = fix.hasSpeed() ? formatSpeedKmh(fix.speedMps) : "";
        String courseText = fix.hasBearing() ? formatCourse(fix.bearing) : "";
        suppress = true;
        Prefs.put(p, Prefs.LON_TEXT, lonDms);
        Prefs.put(p, Prefs.LAT_TEXT, latDms);
        Prefs.putBool(p, Prefs.POS_MANUAL, false);
        etLon.setText(lonDms);
        etLat.setText(latDms);
        if (wantAltitude) {
            String alt = formatAltitude(Math.max(0, fix.altitude));
            Prefs.put(p, Prefs.ALT, alt);
            Prefs.putBool(p, Prefs.ALT_MANUAL, false);
            etAlt.setText(alt);
        }
        if (wantMotion) {
            Prefs.put(p, Prefs.SPEED_TEXT, speedText);
            Prefs.put(p, Prefs.COURSE_TEXT, courseText);
            Prefs.putBool(p, Prefs.SPEED_MANUAL, false);
            Prefs.putBool(p, Prefs.COURSE_MANUAL, false);
            etSpeed.setText(speedText);
            etCourse.setText(courseText);
        }
        etLon.clearFocus();
        etLat.clearFocus();
        etAlt.clearFocus();
        etSpeed.clearFocus();
        etCourse.clearFocus();
        suppress = false;
        updateHomeBadges();
        updateMessageCount();
        startLiveMotionIfNeeded();
        String cached = fix.cached ? "（最近缓存）" : "";
        StringBuilder msg = new StringBuilder("定位成功").append(cached).append("：")
                .append(lonDms).append("  ").append(latDms);
        if (wantAltitude) {
            if (fix.hasAltitude()) {
                msg.append("，海拔 ")
                        .append(formatAltitude(Math.max(0, fix.altitude))).append(" m");
                if (fix.altitudeSource != null) {
                    msg.append("（").append(fix.altitudeSource).append("）");
                }
            } else {
                msg.append("，未取得海拔");
            }
        }
        if (wantMotion) {
            if (fix.hasSpeed() && fix.hasBearing()) {
                msg.append("，").append(speedText).append(" km/h，方向 ")
                        .append(courseText).append("°");
            } else {
                msg.append("，未取得速度/方向");
            }
        }
        final String finalMsg = msg.toString();
        if (wantAltitude && !fix.hasAltitude() && cbOnlineAlt.isChecked()) {
            tvStatus.setText(finalMsg + "\nGPS/NMEA 未提供海拔，正在在线查询…");
            tvStatus.setTextColor(getColor(R.color.green));
            final double[] query = privacyLookupCoords(fix.lat, fix.lon);
            io.execute(() -> {
                Double online = ElevationClient.lookup(query[0], query[1]);
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    if (online != null && !Prefs.altManual(p)) {
                        String alt = formatAltitude(Math.max(0, online));
                        Prefs.put(p, Prefs.ALT, alt);
                        suppress = true;
                        etAlt.setText(alt);
                        suppress = false;
                        tvStatus.setText(finalMsg + "，海拔 " + alt + " m（在线）\n"
                                + "已按勾选项更新自动字段。");
                        Toast.makeText(MainActivity.this, "在线海拔：" + alt + " m",
                                Toast.LENGTH_LONG).show();
                    } else {
                        tvStatus.setText(finalMsg + "\nGPS/NMEA/在线服务都未取得海拔，可手动填写。");
                        Toast.makeText(MainActivity.this, "未取得海拔，可手动填写",
                                Toast.LENGTH_LONG).show();
                    }
                });
            });
        } else {
            tvStatus.setText(finalMsg + "\n已按勾选项更新自动字段。");
            tvStatus.setTextColor(getColor(R.color.green));
            Toast.makeText(this, finalMsg, Toast.LENGTH_LONG).show();
        }
    }

    private double[] privacyLookupCoords(double lat, double lon) {
        if (!cbFuzzy.isChecked()) {
            return new double[]{lat, lon};
        }
        double radius;
        try {
            radius = Double.parseDouble(etFuzzyRadius.getText().toString().trim());
        } catch (NumberFormatException e) {
            radius = 500;
        }
        return AprsPacket.jitter(lat, lon, Math.max(1, radius));
    }

    private static String formatSpeedKmh(double metersPerSecond) {
        double kmh = metersPerSecond * 3.6;
        if (Math.abs(kmh - Math.rint(kmh)) < 0.05) {
            return String.valueOf(Math.round(kmh));
        }
        return String.format(Locale.US, "%.1f", kmh);
    }

    private static String formatCourse(double bearing) {
        int course = Math.round((float) bearing) % 360;
        if (course < 0) {
            course += 360;
        }
        return String.valueOf(course);
    }

    private static String formatAltitude(double altitude) {
        if (Math.abs(altitude - Math.rint(altitude)) < 0.05) {
            return String.valueOf(Math.round(altitude));
        }
        return String.format(Locale.US, "%.1f", altitude);
    }

    private void beginSend() {
        if (sending) {
            return;
        }
        hideKeyboard();
        saveHomeFields();
        BeaconSender.Config cfg = BeaconSender.Config.load(this);
        String error = cfg.validateForSend();
        if (error != null) {
            tvStatus.setText("无法发送：" + error);
            tvStatus.setTextColor(getColor(R.color.red));
            Toast.makeText(this, error, Toast.LENGTH_LONG).show();
            if (cfg.identityError != null) {
                showPage(PAGE_SETTINGS);
            }
            return;
        }
        boolean needsLocation = !cfg.posManual || !cfg.altManual;
        if (needsLocation && !LocationHelper.hasAny(this)) {
            pendingAction = PENDING_SEND;
            requestLocationPermissions();
            return;
        }
        if (needsLocation && !LocationHelper.isLocationEnabled(this)) {
            showLocationDisabledDialog();
            return;
        }
        performSend();
    }

    private void performSend() {
        if (sending) {
            return;
        }
        sending = true;
        btnSend.setEnabled(false);
        btnSend.setAlpha(0.7f);
        btnSend.setText("发送中…");
        tvStatus.setText("正在获取定位并连接 APRS-IS，请稍候…");
        tvStatus.setTextColor(getColor(R.color.muted));
        BeaconSender.send(this, false, result -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            sending = false;
            btnSend.setEnabled(true);
            btnSend.setAlpha(1f);
            btnSend.setText("发送信标");
            refreshHomeFromPrefs();
            if (result.ok) {
                Toast.makeText(MainActivity.this, "信标已发送", Toast.LENGTH_SHORT).show();
            } else if (!result.skipped) {
                Toast.makeText(MainActivity.this, firstLine(result.message),
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    private void lockPositionFromField() {
        if (suppress) {
            return;
        }
        Prefs.putBool(p, Prefs.POS_MANUAL, true);
        savePositionTexts();
        updateHomeBadges();
    }

    private void lockAltitudeFromField() {
        if (suppress) {
            return;
        }
        Prefs.putBool(p, Prefs.ALT_MANUAL, true);
        Prefs.put(p, Prefs.ALT, etAlt.getText().toString().trim());
        updateHomeBadges();
    }

    private void savePositionTexts() {
        Prefs.put(p, Prefs.LON_TEXT, etLon.getText().toString().trim());
        Prefs.put(p, Prefs.LAT_TEXT, etLat.getText().toString().trim());
    }

    private void saveAltitudeText() {
        Prefs.put(p, Prefs.ALT, etAlt.getText().toString().trim());
    }

    private void lockSpeedFromField() {
        if (suppress) {
            return;
        }
        String text = etSpeed.getText().toString().trim();
        Prefs.putBool(p, Prefs.SPEED_MANUAL, !text.isEmpty());
        Prefs.put(p, Prefs.SPEED_TEXT, text);
        updateHomeBadges();
        startLiveMotionIfNeeded();
    }

    private void lockCourseFromField() {
        if (suppress) {
            return;
        }
        String text = etCourse.getText().toString().trim();
        Prefs.putBool(p, Prefs.COURSE_MANUAL, !text.isEmpty());
        Prefs.put(p, Prefs.COURSE_TEXT, text);
        updateHomeBadges();
        startLiveMotionIfNeeded();
    }

    private int roundedSignedOffset(double offset) {
        if (!HeadingMath.isValid(offset)) {
            return Integer.MIN_VALUE;
        }
        double signed = offset > 180.0 ? offset - 360.0 : offset;
        return (int) Math.round(signed);
    }

    private String formatCompassOffset(int signed) {
        if (signed == Integer.MIN_VALUE || signed == 0) {
            return "0";
        }
        if (Math.abs(signed) == 180) {
            return "180";
        }
        return String.format(Locale.US, "%+d", signed);
    }

    private void setCompassResetState(boolean active) {
        if (btnResetCompassOffset == null) {
            return;
        }
        btnResetCompassOffset.setEnabled(true);
        btnResetCompassOffset.setAlpha(active ? 1f : 0.4f);
        btnResetCompassOffset.setTextColor(getColor(
                active ? R.color.green : R.color.muted));
    }

    private int parseCompassOffsetText() {
        String text = tvCompassOffset.getText().toString().trim();
        if (text.isEmpty()) {
            return 0;
        }
        try {
            int value = Integer.parseInt(text);
            return Math.max(-180, Math.min(180, value));
        } catch (NumberFormatException e) {
            return Integer.MIN_VALUE;
        }
    }

    private void persistCompassOffsetFromText() {
        int value = parseCompassOffsetText();
        if (value == Integer.MIN_VALUE) {
            setCompassResetState(false);
            return;
        }
        if (value == 0) {
            p.edit().remove(Prefs.COMPASS_OFFSET).apply();
        } else {
            double stored = value < 0 ? value + 360.0 : value;
            Prefs.putDouble(p, Prefs.COMPASS_OFFSET, stored);
        }
        setCompassResetState(value != 0);
    }

    private void normalizeCompassOffsetField() {
        int value = parseCompassOffsetText();
        if (value == Integer.MIN_VALUE) {
            value = 0;
        }
        suppress = true;
        tvCompassOffset.setText(formatCompassOffset(value));
        suppress = false;
        persistCompassOffsetFromText();
    }

    private void refreshCompassOffsetUi() {
        if (tvCompassOffset == null || p == null) {
            return;
        }
        tvCompassOffset.setEnabled(true);
        tvCompassOffset.setAlpha(1f);
        if (tvCompassOffset.hasFocus()) {
            int value = parseCompassOffsetText();
            setCompassResetState(value != Integer.MIN_VALUE && value != 0);
            return;
        }
        double offset = Prefs.getDouble(p, Prefs.COMPASS_OFFSET, Double.NaN);
        boolean hasOffset = HeadingMath.isValid(offset);
        int signed = roundedSignedOffset(offset);
        int display = hasOffset ? signed : 0;
        if (display == Integer.MIN_VALUE) {
            display = 0;
        }
        suppress = true;
        tvCompassOffset.setText(formatCompassOffset(display));
        suppress = false;
        setCompassResetState(hasOffset && display != 0);
    }

    private void updateHomeBadges() {
        boolean posManual = Prefs.posManual(p);
        String lon = etLon.getText().toString().trim();
        String lat = etLat.getText().toString().trim();
        boolean validCoord = AprsPacket.parsePositionDms(lon, lat) != null;
        if (posManual) {
            setBadge(tvCoordSource, "手动", R.drawable.bg_badge_manual, R.color.amber);
        } else if (validCoord) {
            setBadge(tvCoordSource, "自动", R.drawable.bg_badge, R.color.green);
        } else {
            setBadge(tvCoordSource, "未定位", R.drawable.bg_badge_gray, R.color.muted);
        }
        boolean altSpeedCourseManual = Prefs.altManual(p)
                || speedManualEffective() || courseManualEffective();
        if (altSpeedCourseManual) {
            setBadge(tvAltMode, "手动", R.drawable.bg_badge_manual, R.color.amber);
        } else {
            setBadge(tvAltMode, "自动", R.drawable.bg_badge, R.color.green);
        }
    }

    private void setBadge(TextView view, String text, int bgRes, int colorRes) {
        view.setText(text + "  ⇄");
        view.setBackgroundResource(bgRes);
        view.setTextColor(getColor(colorRes));
        view.setContentDescription("当前" + text + "，点按切换自动或手动");
    }

    private void refreshHomeFromPrefs() {
        if (suppress) {
            return;
        }
        suppress = true;
        if (!etLon.hasFocus()) {
            etLon.setText(Prefs.lonText(p));
        }
        if (!etLat.hasFocus()) {
            etLat.setText(Prefs.latText(p));
        }
        if (!etAlt.hasFocus()) {
            etAlt.setText(Prefs.alt(p));
        }
        if (!etSpeed.hasFocus()) {
            etSpeed.setText(Prefs.speedText(p));
        }
        if (!etCourse.hasFocus()) {
            etCourse.setText(Prefs.courseText(p));
        }
        if (!etDest.hasFocus()) {
            etDest.setText(Prefs.destination(p));
        }
        if (!etPath.hasFocus()) {
            etPath.setText(Prefs.path(p));
        }
        cbQAuto.setChecked(Prefs.qAuto(p));
        updateQConstructLabel();
        setQFieldsEnabled(Prefs.qAuto(p));
        if (!etComment.hasFocus()) {
            etComment.setText(Prefs.comment(p));
        }
        suppress = false;
        updateHomeBadges();
        refreshCompassOffsetUi();
        updateMessageCount();
        updateFullHeader();
        updateStatusText(Prefs.lastStatus(p));
    }

    private void updateMessageCount() {
        int bytes = AprsPacket.utf8Length(etComment.getText().toString());
        tvMsgCount.setText(bytes + " B");
        tvMsgCount.setTextColor(getColor(bytes > 120 ? R.color.red : R.color.muted));
    }

    private void updateStatusText(String status) {
        if (status == null || status.trim().isEmpty()) {
            status = Prefs.DEF_STATUS;
        }
        tvStatus.setText(status);
        String first = firstLine(status);
        if (first.startsWith("发送成功")) {
            tvStatus.setTextColor(getColor(R.color.green));
        } else if (first.contains("失败") || first.startsWith("发送取消")
                || first.startsWith("无法发送") || first.startsWith("定位失败")) {
            tvStatus.setTextColor(getColor(R.color.red));
        } else if (first.contains("跳过")) {
            tvStatus.setTextColor(getColor(R.color.amber));
        } else {
            tvStatus.setTextColor(getColor(R.color.muted));
        }
    }

    private void saveHomeFields() {
        if (p == null) {
            return;
        }
        Prefs.put(p, Prefs.LON_TEXT, etLon.getText().toString().trim());
        Prefs.put(p, Prefs.LAT_TEXT, etLat.getText().toString().trim());
        Prefs.put(p, Prefs.ALT, etAlt.getText().toString().trim());
        String speed = etSpeed.getText().toString().trim();
        String course = etCourse.getText().toString().trim();
        Prefs.put(p, Prefs.SPEED_TEXT, speed);
        Prefs.put(p, Prefs.COURSE_TEXT, course);
        if (speed.isEmpty()) {
            Prefs.putBool(p, Prefs.SPEED_MANUAL, false);
        }
        if (course.isEmpty()) {
            Prefs.putBool(p, Prefs.COURSE_MANUAL, false);
        }
        Prefs.put(p, Prefs.DESTINATION,
                AprsPacket.normalizeDestination(etDest.getText().toString()));
        Prefs.put(p, Prefs.PATH, etPath.getText().toString().trim());
        Prefs.putBool(p, Prefs.Q_AUTO, cbQAuto.isChecked());
        Prefs.put(p, Prefs.Q_CONSTRUCT, selectedQConstruct());
        Prefs.putBool(p, Prefs.SEND_ALT, cbSendAlt.isChecked());
        Prefs.putBool(p, Prefs.SEND_MOTION, cbSendMotion.isChecked());
        Prefs.putBool(p, Prefs.ALWAYS_LOCATION, cbAlwaysLocation.isChecked());
        Prefs.put(p, Prefs.COMMENT, etComment.getText().toString());
    }

    private void saveTimerFields() {
        if (p == null) {
            return;
        }
        Prefs.put(p, Prefs.INTERVAL, etInterval.getText().toString().trim());
        Prefs.putBool(p, Prefs.REDUCE, cbReduce.isChecked());
        Prefs.put(p, Prefs.SKIP_COUNT, etSkipCount.getText().toString().trim());
        Prefs.put(p, Prefs.THRESHOLD, etMoveThreshold.getText().toString().trim());
    }

    private void saveSettingsFields() {
        if (p == null) {
            return;
        }
        Prefs.put(p, Prefs.CALLSIGN,
                etCallsign.getText().toString().trim().toUpperCase(Locale.US));
        Prefs.put(p, Prefs.SERVER, etServer.getText().toString().trim());
        Prefs.put(p, Prefs.PORT, etPort.getText().toString().trim());
        Prefs.putBool(p, Prefs.FUZZY, cbFuzzy.isChecked());
        Prefs.put(p, Prefs.FUZZY_RADIUS, etFuzzyRadius.getText().toString().trim());
        Prefs.putBool(p, Prefs.ONLINE_ALT, cbOnlineAlt.isChecked());
        Prefs.putBool(p, Prefs.AUDIO_PARSE, cbAudioParse.isChecked());
        Prefs.putBool(p, Prefs.MSG_DELAY_ENABLED, cbMessageDelay.isChecked());
        int delay = currentMessageDelaySeconds();
        Prefs.put(p, Prefs.MSG_DELAY_SECONDS, String.valueOf(delay));
        Prefs.putBool(p, Prefs.SEND_ACK_ENABLED, cbSendAck.isChecked());
        Prefs.putBool(p, Prefs.AUTO_REPLY_ENABLED, cbAutoReply.isChecked());
        Prefs.putBool(p, Prefs.MSG_NOTIFY_ENABLED, cbMsgNotify.isChecked());
        Prefs.putBool(p, Prefs.PARSE_ONLY_OWN_MESSAGES, cbParseOnlyOwn.isChecked());
        Prefs.putBool(p, Prefs.IGATE_ENABLED, cbIgate.isChecked());
        Prefs.put(p, Prefs.IGATE_COOLDOWN_SECONDS,
                String.valueOf(currentIgateCooldownSeconds()));
        Prefs.put(p, Prefs.IGATE_COMMENT, etIgateComment.getText().toString());
        Prefs.put(p, Prefs.AUTO_REPLY_TEXT, etAutoReply.getText().toString());
        Prefs.put(p, Prefs.AUTO_REPLY_DELAY_SECONDS,
                String.valueOf(currentAutoReplyDelaySeconds()));
        persistUsage();
        Prefs.put(p, Prefs.PRE_CARRIER, etPreCarrier.getText().toString().trim());
    }

    private void setReduceFieldsEnabled(boolean enabled) {
        etSkipCount.setEnabled(enabled);
        etMoveThreshold.setEnabled(enabled);
        int color = getColor(enabled ? R.color.ink : R.color.muted);
        etSkipCount.setTextColor(color);
        etMoveThreshold.setTextColor(color);
    }

    private void setFuzzyFieldsEnabled(boolean enabled) {
        etFuzzyRadius.setEnabled(enabled);
        etFuzzyRadius.setTextColor(getColor(enabled ? R.color.ink : R.color.muted));
    }

    private void setQFieldsEnabled(boolean auto) {
        tvQConstruct.setEnabled(!auto);
        tvQConstruct.setTextColor(getColor(auto ? R.color.muted : R.color.ink));
    }

    private String selectedQConstruct() {
        String value = AprsPacket.normalizeQConstruct(Prefs.qConstruct(p));
        return value == null ? "qAC" : value;
    }

    private void updateQConstructLabel() {
        String selected = selectedQConstruct();
        int index = 0;
        for (int i = 0; i < Icons.Q_CONSTRUCT_VALUES.length; i++) {
            if (Icons.Q_CONSTRUCT_VALUES[i].equals(selected)) {
                index = i;
                break;
            }
        }
        tvQConstruct.setText(Icons.Q_CONSTRUCT_LABELS[index] + "   ▾");
        tvQConstruct.setContentDescription("选择 q 构造：" + Icons.Q_CONSTRUCT_LABELS[index]);
    }

    private void showQConstructPicker() {
        if (cbQAuto.isChecked()) {
            Toast.makeText(this, "请先取消“q 构造自动”", Toast.LENGTH_SHORT).show();
            return;
        }
        String selected = selectedQConstruct();
        int checked = 0;
        for (int i = 0; i < Icons.Q_CONSTRUCT_VALUES.length; i++) {
            if (Icons.Q_CONSTRUCT_VALUES[i].equals(selected)) {
                checked = i;
                break;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("选择 q 构造")
                .setSingleChoiceItems(Icons.Q_CONSTRUCT_LABELS, checked, (dialog, which) -> {
                    String value = Icons.Q_CONSTRUCT_VALUES[which];
                    Prefs.put(p, Prefs.Q_CONSTRUCT, value);
                    updateQConstructLabel();
                    updateFullHeader();
                    updateIdentityPreview();
                    dialog.dismiss();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void normalizeFuzzyRadius() {
        String raw = etFuzzyRadius.getText().toString().trim();
        int value;
        try {
            value = Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            value = 500;
        }
        if (value < 1) {
            value = 1;
        }
        if (value > 100000) {
            value = 100000;
        }
        suppress = true;
        etFuzzyRadius.setText(String.valueOf(value));
        suppress = false;
        Prefs.put(p, Prefs.FUZZY_RADIUS, String.valueOf(value));
    }

    private void confirmRestorePath() {
        new AlertDialog.Builder(this)
                .setTitle("恢复默认目标与路径？")
                .setMessage("目标将恢复为 RSMINI，路径恢复为 TCPIP*，q 构造恢复自动。")
                .setNegativeButton("取消", null)
                .setPositiveButton("恢复", (dialog, which) -> {
                    suppress = true;
                    etDest.setText(Prefs.DEF_DESTINATION);
                    etPath.setText(Prefs.DEF_PATH);
                    cbQAuto.setChecked(true);
                    setQFieldsEnabled(true);
                    Prefs.put(p, Prefs.Q_CONSTRUCT, "qAC");
                    updateQConstructLabel();
                    suppress = false;
                    Prefs.put(p, Prefs.DESTINATION, Prefs.DEF_DESTINATION);
                    Prefs.put(p, Prefs.PATH, Prefs.DEF_PATH);
                    Prefs.putBool(p, Prefs.Q_AUTO, true);
                    Prefs.put(p, Prefs.Q_CONSTRUCT, "qAC");
                    updateFullHeader();
                    updateIdentityPreview();
                    Toast.makeText(this, "已恢复 RSMINI / TCPIP* / q 自动",
                            Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void setupBaroCalibration() {
        if (etBaroCalibration == null || btnBaroCalibrate == null
                || tvBaroCalibrationHelp == null) {
            return;
        }
        SensorManager sm = (SensorManager) getSystemService(SENSOR_SERVICE);
        baroCalibrationAvailable = sm != null
                && sm.getDefaultSensor(Sensor.TYPE_PRESSURE) != null;
        if (!baroCalibrationAvailable) {
            etBaroCalibration.setEnabled(false);
            etBaroCalibration.setAlpha(0.4f);
            btnBaroCalibrate.setEnabled(false);
            btnBaroCalibrate.setAlpha(0.4f);
            tvBaroCalibrationHelp.setText("本机没有气压计，校准不可用。");
            etBaroCalibration.setEnabled(false);
            updateBaroCalibrationButton();
            return;
        }
        etBaroCalibration.setText(p.getString(Prefs.BARO_KNOWN_ALT, ""));
        etBaroCalibration.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                updateBaroCalibrationButton();
            }
        });
        btnBaroCalibrate.setOnClickListener(v -> calibrateBarometerFromField());
        updateBaroCalibrationButton();
    }

    private void setupGeoidCalibration() {
        if (etGeoidCalibration == null || btnGeoidCalibrate == null
                || tvGeoidCalibrationHelp == null) {
            return;
        }
        etGeoidCalibration.setText(p.getString(Prefs.GPS_GEOID_KNOWN_ALT, ""));
        etGeoidCalibration.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                updateGeoidCalibrationButton();
            }
        });
        btnGeoidCalibrate.setOnClickListener(v -> calibrateGeoidFromField());
        updateGeoidCalibrationButton();
        updateGeoidCalibrationAvailability();
    }

    private void calibrateGeoidFromField() {
        if (etGeoidCalibration == null || btnGeoidCalibrate == null) {
            return;
        }
        if (cbAutoGeoid != null && cbAutoGeoid.isChecked()) {
            return;
        }
        String raw = etGeoidCalibration.getText().toString().trim();
        if (raw.isEmpty()) {
            resetGeoidCalibration();
            return;
        }
        double known;
        try {
            known = Double.parseDouble(raw);
        } catch (NumberFormatException e) {
            Toast.makeText(this, "请先输入已知海拔（m）", Toast.LENGTH_SHORT).show();
            return;
        }
        if (Double.isNaN(known) || Double.isInfinite(known)
                || known < -500 || known > 30000) {
            Toast.makeText(this, "已知海拔范围 -500–30000 m", Toast.LENGTH_SHORT).show();
            return;
        }
        btnGeoidCalibrate.setEnabled(false);
        btnGeoidCalibrate.setAlpha(0.6f);
        btnGeoidCalibrate.setText("校准中");
        LocationHelper.calibrateGeoid(this, known, new LocationHelper.CalibrationCallback() {
            @Override
            public void onCalibrated(double offsetMeters) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                btnGeoidCalibrate.setEnabled(true);
                btnGeoidCalibrate.setAlpha(1f);
                btnGeoidCalibrate.setText("校准");
                Prefs.put(p, Prefs.GPS_GEOID_KNOWN_ALT, raw);
                tvGeoidCalibrationHelp.setText("已校准，GPS 高度偏移 "
                        + formatAltitude(offsetMeters) + " m；NMEA 不重复修正。");
                Toast.makeText(MainActivity.this,
                        "GPS 大地水准面校准完成", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                btnGeoidCalibrate.setEnabled(true);
                btnGeoidCalibrate.setAlpha(1f);
                btnGeoidCalibrate.setText("校准");
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void updateBaroCalibrationButton() {
        if (btnBaroCalibrate == null || etBaroCalibration == null) {
            return;
        }
        boolean hasText = !etBaroCalibration.getText().toString().trim().isEmpty();
        btnBaroCalibrate.setText(hasText ? "校准" : "清除校准");
        btnBaroCalibrate.setEnabled(baroCalibrationAvailable);
        btnBaroCalibrate.setAlpha(baroCalibrationAvailable ? 1f : 0.4f);
        if (!baroCalibrationAvailable) {
            btnBaroCalibrate.setBackgroundResource(R.drawable.bg_light_btn);
            btnBaroCalibrate.setTextColor(getColor(R.color.muted));
        } else if (hasText) {
            btnBaroCalibrate.setBackgroundResource(R.drawable.bg_primary_btn);
            btnBaroCalibrate.setTextColor(getColor(R.color.white));
        } else {
            btnBaroCalibrate.setBackgroundResource(R.drawable.bg_danger_btn);
            btnBaroCalibrate.setTextColor(getColor(R.color.white));
        }
    }

    private void updateGeoidCalibrationAvailability() {
        if (cbAutoGeoid == null || etGeoidCalibration == null
                || btnGeoidCalibrate == null || tvGeoidCalibrationHelp == null) {
            return;
        }
        boolean auto = cbAutoGeoid.isChecked();
        etGeoidCalibration.setEnabled(!auto);
        etGeoidCalibration.setAlpha(auto ? 0.4f : 1f);
        if (auto) {
            tvGeoidCalibrationHelp.setText(
                    "已启用全球 EGM96 geoid 自动校准；手动 GPS geoid 校准已禁用，气压计校准不受影响。");
        } else {
            tvGeoidCalibrationHelp.setText(
                    "用当前 GPS 原始高度和已知海拔计算本地偏移，只修正 GPS 源；NMEA 已是平均海平面高度，不会重复修正。");
        }
        updateGeoidCalibrationButton();
    }

    private void updateGeoidCalibrationButton() {
        if (btnGeoidCalibrate == null || etGeoidCalibration == null) {
            return;
        }
        if (cbAutoGeoid != null && cbAutoGeoid.isChecked()) {
            btnGeoidCalibrate.setEnabled(false);
            btnGeoidCalibrate.setAlpha(0.4f);
            btnGeoidCalibrate.setText("校准");
            btnGeoidCalibrate.setBackgroundResource(R.drawable.bg_light_btn);
            btnGeoidCalibrate.setTextColor(getColor(R.color.muted));
            return;
        }
        boolean hasText = !etGeoidCalibration.getText().toString().trim().isEmpty();
        btnGeoidCalibrate.setText(hasText ? "校准" : "清除校准");
        btnGeoidCalibrate.setEnabled(true);
        btnGeoidCalibrate.setAlpha(1f);
        if (hasText) {
            btnGeoidCalibrate.setBackgroundResource(R.drawable.bg_primary_btn);
            btnGeoidCalibrate.setTextColor(getColor(R.color.white));
        } else {
            btnGeoidCalibrate.setBackgroundResource(R.drawable.bg_danger_btn);
            btnGeoidCalibrate.setTextColor(getColor(R.color.white));
        }
    }

    private void resetBaroCalibration() {
        p.edit().remove(Prefs.BARO_ALT_OFFSET)
                .remove(Prefs.BARO_KNOWN_ALT).apply();
        if (etBaroCalibration != null) {
            etBaroCalibration.setText("");
        }
        updateBaroCalibrationButton();
        if (tvBaroCalibrationHelp != null) {
            tvBaroCalibrationHelp.setText(
                    "输入当前已知海拔后点击校准，只校准一次；用于 GPS/NMEA 都没有海拔时让气压计补高。无气压计的机型不可用。");
        }
        Toast.makeText(this, "已取消气压计校准", Toast.LENGTH_SHORT).show();
    }

    private void resetGeoidCalibration() {
        p.edit().remove(Prefs.GPS_GEOID_OFFSET)
                .remove(Prefs.GPS_GEOID_KNOWN_ALT).apply();
        if (etGeoidCalibration != null) {
            etGeoidCalibration.setText("");
        }
        updateGeoidCalibrationButton();
        if (tvGeoidCalibrationHelp != null) {
            tvGeoidCalibrationHelp.setText(
                    "用当前 GPS 原始高度和已知海拔计算本地偏移，只修正 GPS 源；NMEA 已是平均海平面高度，不会重复修正。");
        }
        Toast.makeText(this, "已取消 GPS 大地水准面校准", Toast.LENGTH_SHORT).show();
    }

    private void calibrateBarometerFromField() {
        if (etBaroCalibration == null || btnBaroCalibrate == null) {
            return;
        }
        String raw = etBaroCalibration.getText().toString().trim();
        if (raw.isEmpty()) {
            resetBaroCalibration();
            return;
        }
        double known;
        try {
            known = Double.parseDouble(raw);
        } catch (NumberFormatException e) {
            Toast.makeText(this, "请先输入已知海拔（m）", Toast.LENGTH_SHORT).show();
            return;
        }
        if (Double.isNaN(known) || Double.isInfinite(known)
                || known < -500 || known > 30000) {
            Toast.makeText(this, "已知海拔范围 -500–30000 m", Toast.LENGTH_SHORT).show();
            return;
        }
        btnBaroCalibrate.setEnabled(false);
        btnBaroCalibrate.setAlpha(0.6f);
        btnBaroCalibrate.setText("校准中");
        LocationHelper.calibrateBarometer(this, known, new LocationHelper.CalibrationCallback() {
            @Override
            public void onCalibrated(double offsetMeters) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                btnBaroCalibrate.setEnabled(true);
                btnBaroCalibrate.setAlpha(1f);
                btnBaroCalibrate.setText("校准");
                Prefs.put(p, Prefs.BARO_KNOWN_ALT, raw);
                tvBaroCalibrationHelp.setText("已校准，气压高度偏移 "
                        + formatAltitude(offsetMeters) + " m。");
                Toast.makeText(MainActivity.this,
                        "气压计校准完成", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                btnBaroCalibrate.setEnabled(true);
                btnBaroCalibrate.setAlpha(1f);
                btnBaroCalibrate.setText("校准");
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void beginStartTimer() {
        saveTimerFields();
        saveHomeFields();
        BeaconSender.Config cfg = BeaconSender.Config.load(this);
        String identityError = cfg.validateForSend();
        if (identityError != null) {
            Toast.makeText(this, identityError, Toast.LENGTH_LONG).show();
            if (cfg.identityError != null) {
                showPage(PAGE_SETTINGS);
            }
            return;
        }
        try {
            TimeInterval.parseSeconds(etInterval.getText().toString());
        } catch (IllegalArgumentException e) {
            etInterval.requestFocus();
            Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }
        if (cbReduce.isChecked()) {
            String error = validateReduceFields();
            if (error != null) {
                Toast.makeText(this, error, Toast.LENGTH_LONG).show();
                return;
            }
        }
        boolean needsLocation = !cfg.posManual || !cfg.altManual;
        if (needsLocation && !LocationHelper.hasAny(this)) {
            pendingAction = PENDING_START_TIMER;
            requestLocationPermissions();
            return;
        }
        continueStartTimer();
    }

    private String validateReduceFields() {
        int skip;
        try {
            skip = Integer.parseInt(etSkipCount.getText().toString().trim());
        } catch (NumberFormatException e) {
            etSkipCount.requestFocus();
            return "跳过信标数必须是 0–999 的整数";
        }
        if (skip < 0 || skip > 999) {
            etSkipCount.requestFocus();
            return "跳过信标数必须是 0–999 的整数";
        }
        double threshold;
        try {
            threshold = Double.parseDouble(etMoveThreshold.getText().toString().trim());
        } catch (NumberFormatException e) {
            etMoveThreshold.requestFocus();
            return "移动检测阈值必须是 1–500 m 的数字";
        }
        if (Double.isNaN(threshold) || threshold < 1 || threshold > 500) {
            etMoveThreshold.requestFocus();
            return "移动检测阈值必须是 1–500 m 的数字";
        }
        return null;
    }

    private void continueStartTimer() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            pendingStartAfterNotification = true;
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    REQ_NOTIFICATION);
            return;
        }
        startTimerNow();
    }

    private void startTimerNow() {
        saveTimerFields();
        p.edit().putBoolean(Prefs.TIMER_ENABLED, true)
                .putLong(Prefs.NEXT_SEND_AT, 0L).apply();
        timerOn = true;
        startBeaconService(BeaconService.ACTION_START);
        refreshTimerUi();
        Toast.makeText(this, "定时发送已开启", Toast.LENGTH_SHORT).show();
    }

    private void stopTimer() {
        if (igateActive()) {
            Toast.makeText(this, "iGate 已启用，定时发送不能停止", Toast.LENGTH_SHORT).show();
            refreshTimerUi();
            return;
        }
        p.edit().putBoolean(Prefs.TIMER_ENABLED, false)
                .putLong(Prefs.NEXT_SEND_AT, 0L).apply();
        timerOn = false;
        try {
            stopService(new Intent(this, BeaconService.class));
        } catch (RuntimeException ignored) {
        }
        refreshTimerUi();
        Toast.makeText(this, "定时发送已停止", Toast.LENGTH_SHORT).show();
    }

    private void startBeaconService(String action) {
        Intent i = new Intent(this, BeaconService.class).setAction(action);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(i);
            } else {
                startService(i);
            }
        } catch (RuntimeException e) {
            p.edit().putBoolean(Prefs.TIMER_ENABLED, false)
                    .putLong(Prefs.NEXT_SEND_AT, 0L).apply();
            timerOn = false;
            refreshTimerUi();
            Toast.makeText(this, "无法启动定时服务：" + e.getClass().getSimpleName(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void refreshTimerUi() {
        timerOn = Prefs.timerEnabled(p);
        if (timerOn) {
            btnTimerToggle.setBackgroundResource(R.drawable.bg_timer_on);
            btnTimerToggle.setText("定时发送开");
            tvTimerSummary.setText("定时发送运行中。通知栏会常驻一条状态通知，点通知里的“停止”可随时结束。");
            tvTimerState.setText("运行中");
            tvTimerState.setTextColor(getColor(R.color.green));
        } else {
            btnTimerToggle.setBackgroundResource(R.drawable.bg_timer_off);
            btnTimerToggle.setText("定时发送关");
            tvTimerSummary.setText("当前未运行。开启后会按照设定间隔发送位置信标。");
            tvTimerState.setText("未运行");
            tvTimerState.setTextColor(getColor(R.color.muted));
        }
        long next = prefsLong(Prefs.NEXT_SEND_AT);
        if (timerOn && next > 0) {
            tvNextSend.setText("下次发送：" + formatDateTime(next));
        } else {
            tvNextSend.setText("下次发送：—");
        }
        String last = Prefs.lastStatus(p);
        tvTimerLast.setText("上次结果：" + firstLine(last));
        setReduceFieldsEnabled(cbReduce.isChecked());
        setFuzzyFieldsEnabled(cbFuzzy.isChecked());
    }

    private long prefsLong(String key) {
        return p.getLong(key, 0L);
    }

    private void refreshAllUi() {
        updateHomeBadges();
        updateMessageCount();
        updateFullHeader();
        updateStatusText(Prefs.lastStatus(p));
        updateIdentityPreview();
        refreshTimerUi();
        refreshPermissionStatus();
        if (Prefs.callsign(p).isEmpty()) {
            tvStatus.setText("尚未发送。首次使用请先在“设置”中填写呼号。");
            tvStatus.setTextColor(getColor(R.color.muted));
        }
    }

    private String currentSsidText() {
        return AprsPacket.normalizeSsid(etSsid.getText().toString());
    }

    private static final String SSID_NOTE_DEFAULT =
            "最多 2 位字母或数字，自动转大写。0–15 数字可用音频；带字母、16–99 或留空均仅网络发送。留空表示不带SSID，仅显示呼号。";

    private void setAudioOptionAvailable(boolean available) {
        cbUseAudio.setEnabled(available);
        cbUseAudio.setAlpha(available ? 1f : 0.4f);
        cbUseAudio.setTextColor(getColor(available ? R.color.ink : R.color.muted));
    }

    private void setNetworkOptionLocked(boolean locked) {
        // Keep it visually normal (enabled, full color) but make the checkbox
        // effectively unclickable when audio is not an option.
        cbUseNetwork.setEnabled(true);
        cbUseNetwork.setAlpha(1f);
        cbUseNetwork.setTextColor(getColor(R.color.ink));
        cbUseNetwork.setClickable(!locked);
        cbUseNetwork.setFocusable(!locked);
    }

    private void applySsidConstraints() {
        String ssid = Prefs.ssidText(p);
        boolean audioCompatible = AprsPacket.isAudioCompatibleSsid(ssid);
        boolean previousSuppress = suppress;
        suppress = true;
        if (!audioCompatible) {
            cbUseAudio.setChecked(false);
            cbUseNetwork.setChecked(true);
            Prefs.putBool(p, Prefs.USE_AUDIO, false);
            Prefs.putBool(p, Prefs.USE_NETWORK, true);
            setAudioOptionAvailable(false);
            setNetworkOptionLocked(true);
            updateAudioControls(false);
            tvSsidNote.setText(ssid.isEmpty()
                    ? "空 SSID 表示不带SSID，仅显示呼号，仅支持网络方式；已自动关闭音频并开启网络。"
                    : "字母或非 0–15 的 SSID 仅支持网络方式；已自动关闭音频并开启网络。");
            tvSsidNote.setTextColor(getColor(R.color.amber));
        } else {
            setAudioOptionAvailable(true);
            setNetworkOptionLocked(false);
            tvSsidNote.setText(SSID_NOTE_DEFAULT);
            tvSsidNote.setTextColor(getColor(R.color.muted));
        }
        suppress = previousSuppress;
    }

    private void saveSsidFromField() {
        if (igateActive()) {
            Toast.makeText(this, "iGate 启用时不能修改 SSID", Toast.LENGTH_SHORT).show();
            return;
        }
        String raw = currentSsidText();
        if (raw.matches("\\d{1,2}")) {
            raw = String.valueOf(Integer.parseInt(raw));
        }
        if (!AprsPacket.isValidSsid(raw)) {
            Toast.makeText(this, "SSID 最多 2 位，只能包含字母或数字", Toast.LENGTH_SHORT).show();
            etSsid.setText(Prefs.ssidText(p));
            return;
        }
        String callsign = AprsPacket.normalizeCallsign(etCallsign.getText().toString());
        if (AprsPacket.isValidCallsign(callsign)
                && !AprsPacket.isValidSource(callsign, raw)) {
            Toast.makeText(this, "呼号 + SSID 总长不能超过 9 个字符", Toast.LENGTH_SHORT).show();
            return;
        }
        Prefs.put(p, Prefs.SSID_TEXT, raw);
        applySsidConstraints();
        etSsid.setText(raw);
        etSsid.clearFocus();
        persistUsage();
        startReceiversIfNeeded();
        updateIdentityPreview();
        if (raw.isEmpty()) {
            Toast.makeText(this, "空 SSID 表示不带SSID、仅显示呼号，仅支持网络方式；已关闭音频并开启网络",
                    Toast.LENGTH_LONG).show();
        } else if (!AprsPacket.isAudioCompatibleSsid(raw)) {
            Toast.makeText(this, "字母或非 0–15 的 SSID 仅支持网络方式，已关闭音频并开启网络",
                    Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this, "SSID 已保存", Toast.LENGTH_SHORT).show();
        }
    }

    private String effectivePathForUi(String normalizedPath) {
        if (normalizedPath == null) {
            return null;
        }
        if (cbQAuto.isChecked()) {
            return normalizedPath;
        }
        String callsign = AprsPacket.normalizeCallsign(etCallsign.getText().toString());
        String ssid = currentSsidText();
        if (!AprsPacket.isValidSource(callsign, ssid)) {
            return normalizedPath;
        }
        return AprsPacket.applyQConstruct(normalizedPath, selectedQConstruct(),
                AprsPacket.source(callsign, ssid));
    }

    private void updateIdentityPreview() {
        String callsign = AprsPacket.normalizeCallsign(etCallsign.getText().toString());
        String dest = AprsPacket.normalizeDestination(etDest.getText().toString());
        String path = effectivePathForUi(AprsPacket.normalizePath(
                etPath.getText().toString()));
        boolean validCall = AprsPacket.isValidCallsign(callsign);
        String ssid = currentSsidText();
        boolean validSource = validCall && AprsPacket.isValidSource(callsign, ssid);
        boolean validDest = AprsPacket.isValidDestination(dest);
        boolean validPath = path != null;
        if (validSource) {
            int pass = AprsPacket.passcode(callsign);
            tvPasscode.setText("APRS-IS 验证码：" + pass + "（按呼号自动计算）");
            String header = AprsPacket.source(callsign, ssid) + ">"
                    + (validDest ? dest : "<目标无效>")
                    + (validPath ? (path.isEmpty() ? "" : "," + path)
                    : ",<路径或手动q无效>");
            tvIdentityPreview.setText("完整头部：" + header);
            tvIdentityPreview.setTextColor(getColor(
                    validDest && validPath ? R.color.green : R.color.red));
        } else {
            tvPasscode.setText("APRS-IS 验证码：—（按呼号自动计算）");
            tvIdentityPreview.setText(validCall
                    ? "呼号或 SSID 格式不正确（总长不超过 9）"
                    : "尚未设置有效呼号");
            tvIdentityPreview.setTextColor(getColor(R.color.muted));
        }
        updateFullHeader();
        updatePathExamplesBox();
    }

    private void updatePathExamplesBox() {
        if (tvPathExamples == null) {
            return;
        }
        String callsign = AprsPacket.normalizeCallsign(etCallsign.getText().toString());
        String ssid = currentSsidText();
        String source = AprsPacket.isValidSource(callsign, ssid)
                ? AprsPacket.source(callsign, ssid)
                : "BG4MXH-5";
        String app = Prefs.DEF_DESTINATION;
        tvPathExamples.setText(source + ">" + app + ",TCPIP*,qAC,T2PANAMA\n"
                + source + ">" + app + ",TCPIP*,qAC,T2FUKUOKA\n"
                + source + ">" + app + ",WIDE1-1,WIDE2-1,qAO,IGATE-10");
    }

    private void showPathPresets() {
        final String[][] presets = {
                {Prefs.DEF_DESTINATION, "TCPIP*", "qAC"},
                {Prefs.DEF_DESTINATION, "TCPIP*", "qAC"},
                {Prefs.DEF_DESTINATION, "WIDE1-1,WIDE2-1", "qAO"}
        };
        String[] items = new String[presets.length];
        for (int i = 0; i < presets.length; i++) {
            items[i] = "目标 " + presets[i][0] + "  ·  路径 " + presets[i][1]
                    + "  ·  q " + presets[i][2];
        }
        new AlertDialog.Builder(this)
                .setTitle("完整路径示例")
                .setMessage("选择后填入目标、普通路径和手动 q 构造；源呼号始终取自设置。\n"
                        + "手动 q 可能被服务器覆盖或丢弃，建议平时保持自动。")
                .setItems(items, (dialog, which) -> {
                    suppress = true;
                    etDest.setText(presets[which][0]);
                    etPath.setText(presets[which][1]);
                    cbQAuto.setChecked(false);
                    setQFieldsEnabled(false);
                    Prefs.put(p, Prefs.Q_CONSTRUCT, presets[which][2]);
                    updateQConstructLabel();
                    suppress = false;
                    Prefs.put(p, Prefs.DESTINATION, presets[which][0]);
                    Prefs.put(p, Prefs.PATH, presets[which][1]);
                    Prefs.putBool(p, Prefs.Q_AUTO, false);
                    Prefs.put(p, Prefs.Q_CONSTRUCT, presets[which][2]);
                    updateFullHeader();
                    updateIdentityPreview();
                    Toast.makeText(this, "已填入目标、路径和手动 q 构造",
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void updateFullHeader() {
        if (tvFullHeader == null) {
            return;
        }
        String callsign = AprsPacket.normalizeCallsign(etCallsign.getText().toString());
        String ssid = currentSsidText();
        boolean validSource = AprsPacket.isValidCallsign(callsign)
                && AprsPacket.isValidSource(callsign, ssid);
        if (!validSource) {
            tvFullHeader.setText("完整头部：—（请先在“设置”中填写有效呼号）");
            tvFullHeader.setTextColor(getColor(R.color.muted));
            return;
        }
        String dest = AprsPacket.normalizeDestination(etDest.getText().toString());
        String path = effectivePathForUi(AprsPacket.normalizePath(
                etPath.getText().toString()));
        boolean validDest = AprsPacket.isValidDestination(dest);
        boolean validPath = path != null;
        String header = AprsPacket.source(callsign, ssid) + ">"
                + (validDest ? dest : "<目标无效>")
                + (validPath ? (path.isEmpty() ? "" : "," + path)
                : ",<路径或手动q无效>");
        tvFullHeader.setText("完整头部：" + header + "  ⓘ");
        tvFullHeader.setTextColor(getColor(
                validDest && validPath ? R.color.green : R.color.red));
    }

    private void showHeaderExamples() {
        String text = "目标呼号（TOCALL）和路径是两段信息，TOCALL 最多 6 位，源呼号来自设置：\n\n"
                + "你的呼号-5>RSMINI,TCPIP*,qAC,T2PANAMA\n"
                + "  目标 RSMINI，路径 TCPIP*,qAC,T2PANAMA\n\n"
                + "你的呼号-5>RSMINI,WIDE1-1,WIDE2-1,qAO,IGATE-10\n"
                + "  目标 RSMINI，路径 WIDE1-1,WIDE2-1,qAO,IGATE-10\n\n"
                + "q 构造是 APRS-IS 的来源标记，通常由服务器追加：\n"
                + "· qAC：已验证的普通 TCP 客户端（服务器自动加）\n"
                + "· qAO：只发 / 不通消息网关，或接收型 IGate 从 RF 上传\n"
                + "· qAR：双向 IGate 从 RF 上传\n\n"
                + "q 构造大小写敏感，如 qAC、qAO、qAr。普通客户端建议路径只填 TCPIP*，"
                + "让服务器自动追加正确的 q 构造。";
        new AlertDialog.Builder(this)
                .setTitle("完整头部示例")
                .setMessage(text)
                .setPositiveButton("关闭", null)
                .show();
    }

    private void showIconPicker() {
        if (igateActive()) {
            Toast.makeText(this, "iGate 启用时不能修改图标", Toast.LENGTH_SHORT).show();
            return;
        }
        String current = Prefs.icon(p);
        String[] labels = Icons.labels();
        int checked = 0;
        for (int i = 0; i < Icons.ALL.size(); i++) {
            if (Icons.ALL.get(i).symbol.equals(current)) {
                checked = i;
                break;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("选择 APRS 图标")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    Icons.Icon icon = Icons.ALL.get(which);
                    Prefs.put(p, Prefs.ICON, icon.symbol);
                    btnIcon.setText(icon.label() + "   ▾");
                    dialog.dismiss();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void testServer() {
        if (testing) {
            return;
        }
        saveSettingsFields();
        BeaconSender.Config cfg = BeaconSender.Config.load(this);
        String error = cfg.validateForTest();
        if (error != null) {
            tvTestStatus.setText(error);
            tvTestStatus.setTextColor(getColor(R.color.red));
            Toast.makeText(this, error, Toast.LENGTH_LONG).show();
            return;
        }
        testing = true;
        btnTestServer.setEnabled(false);
        btnTestServer.setAlpha(0.65f);
        btnTestServer.setText("测试中…");
        tvTestStatus.setText("正在连接 " + cfg.server + ":" + cfg.port + " …");
        tvTestStatus.setTextColor(getColor(R.color.muted));
        BeaconSender.testConnection(this, (ok, message) -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            testing = false;
            btnTestServer.setEnabled(true);
            btnTestServer.setAlpha(1f);
            btnTestServer.setText("测试连接");
            tvTestStatus.setText(message);
            tvTestStatus.setTextColor(getColor(ok ? R.color.green : R.color.red));
            Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
        });
    }

    private void requestIgnoreBatteryOptimizations() {
        if (Build.VERSION.SDK_INT < 23) {
            Toast.makeText(this, "当前系统不需要此设置", Toast.LENGTH_SHORT).show();
            return;
        }
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null && pm.isIgnoringBatteryOptimizations(getPackageName())) {
            Toast.makeText(this, "电池优化已关闭", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (RuntimeException e) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (RuntimeException e2) {
                openAppDetails();
            }
        }
    }

    private void openAppDetails() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        } catch (RuntimeException e) {
            Toast.makeText(this, "无法打开应用设置", Toast.LENGTH_SHORT).show();
        }
    }

    private void openLocationSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        } catch (RuntimeException e) {
            Toast.makeText(this, "无法打开定位设置", Toast.LENGTH_SHORT).show();
        }
    }

    private void requestPreciseLocation() {
        if (LocationHelper.hasFine(this)) {
            Toast.makeText(this, "已授权精确定位", Toast.LENGTH_SHORT).show();
            return;
        }
        pendingAction = PENDING_PRECISE;
        requestLocationPermissions();
    }

    private void requestLocationPermissions() {
        if (LocationHelper.hasFine(this)) {
            requestBackgroundLocation(false);
            return;
        }
        requestPermissions(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
        }, REQ_LOCATION);
    }

    private void requestBackgroundFromSettings() {
        if (Build.VERSION.SDK_INT < 29) {
            Toast.makeText(this, "Android 9 及以下无需单独允许后台定位",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (LocationHelper.hasBackground(this)) {
            Toast.makeText(this, "已允许始终定位", Toast.LENGTH_SHORT).show();
            return;
        }
        pendingAction = PENDING_BACKGROUND;
        if (!LocationHelper.hasFine(this)) {
            requestLocationPermissions();
            return;
        }
        requestBackgroundLocation(true);
    }

    private void requestBackgroundLocation(boolean force) {
        if (Build.VERSION.SDK_INT < 29 || LocationHelper.hasBackground(this)) {
            int action = pendingAction;
            pendingAction = PENDING_NONE;
            dispatchPendingAction(action);
            return;
        }
        boolean asked = p.getBoolean(Prefs.BG_ASKED, false);
        if (!force && asked) {
            int action = pendingAction;
            pendingAction = PENDING_NONE;
            Toast.makeText(this,
                    "未允许始终定位；后台定时可能受限，可点“始终允许定位”修改",
                    Toast.LENGTH_LONG).show();
            dispatchPendingAction(action);
            return;
        }
        p.edit().putBoolean(Prefs.BG_ASKED, true).apply();
        if (Build.VERSION.SDK_INT == 29) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_BACKGROUND_LOCATION},
                    REQ_BACKGROUND);
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("允许始终定位")
                .setMessage("定时发送需要在应用退到后台时获取位置。\n\n"
                        + "请在应用信息 → 权限 → 位置中，把定位改为“始终允许”。")
                .setNegativeButton("暂不", (dialog, which) -> {
                    int action = pendingAction;
                    pendingAction = PENDING_NONE;
                    dispatchPendingAction(action);
                })
                .setPositiveButton("去设置", (dialog, which) -> {
                    backgroundSettingsOpened = true;
                    openAppDetails();
                })
                .show();
    }

    private void dispatchPendingAction(int action) {
        if (action == PENDING_RELOCATE) {
            beginRelocate();
        } else if (action == PENDING_SEND) {
            performSend();
        } else if (action == PENDING_START_TIMER) {
            continueStartTimer();
        } else if (action == PENDING_PRECISE) {
            if (LocationHelper.hasFine(this)) {
                Toast.makeText(this, "已授权精确定位", Toast.LENGTH_SHORT).show();
            } else {
                showPreciseLocationHelp();
            }
        } else if (action == PENDING_BACKGROUND) {
            refreshPermissionStatus();
        } else {
            loadCachedLocationIfNeeded();
        }
    }

    private void requestNotificationPermission(boolean forTimer) {
        if (Build.VERSION.SDK_INT < 33) {
            Toast.makeText(this, "当前系统无需单独授予通知权限", Toast.LENGTH_SHORT).show();
            return;
        }
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "通知权限已授予", Toast.LENGTH_SHORT).show();
            if (forTimer) {
                continueStartTimer();
            }
            return;
        }
        pendingStartAfterNotification = forTimer;
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATION);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOCATION) {
            boolean any = LocationHelper.hasAny(this);
            boolean fine = LocationHelper.hasFine(this);
            int action = pendingAction;
            pendingAction = PENDING_NONE;
            refreshPermissionStatus();
            if (!any) {
                Toast.makeText(this, "未授予定位权限，无法获取新坐标", Toast.LENGTH_LONG).show();
                return;
            }
            if (!fine) {
                Toast.makeText(this, "当前为粗略定位；建议在设置中改为精确位置",
                        Toast.LENGTH_LONG).show();
                dispatchPendingAction(action);
                return;
            }
            if (!LocationHelper.hasBackground(this) && Build.VERSION.SDK_INT >= 29) {
                pendingAction = action;
                requestBackgroundLocation(false);
                return;
            }
            dispatchPendingAction(action);
        } else if (requestCode == REQ_BACKGROUND) {
            boolean granted = LocationHelper.hasBackground(this);
            refreshPermissionStatus();
            Toast.makeText(this, granted
                            ? "已允许始终定位"
                            : "未允许始终定位；后台定时可能受限，可稍后在设置中修改",
                    Toast.LENGTH_LONG).show();
            int action = pendingAction;
            pendingAction = PENDING_NONE;
            dispatchPendingAction(action);
        } else if (requestCode == REQ_MIC) {
            boolean granted = checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED;
            Toast.makeText(this, granted
                            ? "麦克风已授权，开始解析 APRS 音频"
                            : "未授权麦克风；音频仍可发送，但无法解析接收",
                    Toast.LENGTH_LONG).show();
            updateMicStatus();
            startReceiversIfNeeded();
        } else if (requestCode == REQ_NOTIFICATION) {
            refreshPermissionStatus();
            boolean granted = Build.VERSION.SDK_INT < 33
                    || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
            if (pendingStartAfterNotification) {
                pendingStartAfterNotification = false;
                if (!granted) {
                    Toast.makeText(this, "通知权限未授予；服务仍会运行，但通知可能不显示",
                            Toast.LENGTH_LONG).show();
                }
                startTimerNow();
            }
        }
    }

    private void showPreciseLocationHelp() {
        new AlertDialog.Builder(this)
                .setTitle("需要精确位置")
                .setMessage("请在应用权限中把“位置”设为“精确”。粗略定位可能偏差数百米甚至数公里。")
                .setNegativeButton("取消", null)
                .setPositiveButton("打开应用设置", (dialog, which) -> openAppDetails())
                .show();
    }

    private void showLocationDisabledDialog() {
        new AlertDialog.Builder(this)
                .setTitle("系统定位未开启")
                .setMessage("发送信标前需要获取一次当前位置。请先打开系统定位。")
                .setNegativeButton("取消", null)
                .setPositiveButton("去设置", (dialog, which) -> openLocationSettings())
                .show();
    }

    private void maybeAskInitialLocation() {
        if (LocationHelper.hasAny(this)) {
            loadCachedLocationIfNeeded();
            if (Build.VERSION.SDK_INT >= 29
                    && !LocationHelper.hasBackground(this)
                    && !p.getBoolean(Prefs.BG_ASKED, false)) {
                pendingAction = PENDING_BACKGROUND;
                requestBackgroundLocation(false);
            }
            return;
        }
        if (p.getBoolean(Prefs.ASKED_LOCATION, false)) {
            return;
        }
        p.edit().putBoolean(Prefs.ASKED_LOCATION, true).apply();
        pendingAction = PENDING_NONE;
        requestLocationPermissions();
    }

    private void loadCachedLocationIfNeeded() {
        if (BeaconSender.isBusy()) {
            return;
        }
        final boolean wantAltitude = cbSendAlt.isChecked();
        final boolean wantMotion = cbSendMotion.isChecked();
        boolean needPos = !Prefs.posManual(p)
                && (Prefs.lonText(p).trim().isEmpty() || Prefs.latText(p).trim().isEmpty());
        boolean needAlt = wantAltitude && !Prefs.altManual(p) && Prefs.alt(p).trim().isEmpty();
        boolean needSpeed = wantMotion && !speedManualEffective()
                && Prefs.speedText(p).trim().isEmpty();
        boolean needCourse = wantMotion && !courseManualEffective()
                && Prefs.courseText(p).trim().isEmpty();
        if (!needPos && !needAlt && !needSpeed && !needCourse) {
            return;
        }
        if (!LocationHelper.hasAny(this)) {
            return;
        }
        io.execute(() -> {
            LocationHelper.Fix fix = LocationHelper.bestLastKnown(this);
            if (fix == null) {
                return;
            }
            main.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                boolean changed = false;
                if (!Prefs.posManual(p)
                        && (Prefs.lonText(p).trim().isEmpty()
                        || Prefs.latText(p).trim().isEmpty())
                        && !etLon.hasFocus() && !etLat.hasFocus()) {
                    String lon = AprsPacket.formatLonDms(fix.lon);
                    String lat = AprsPacket.formatLatDms(fix.lat);
                    Prefs.put(p, Prefs.LON_TEXT, lon);
                    Prefs.put(p, Prefs.LAT_TEXT, lat);
                    suppress = true;
                    etLon.setText(lon);
                    etLat.setText(lat);
                    suppress = false;
                    changed = true;
                }
                if (wantAltitude && !Prefs.altManual(p)
                        && Prefs.alt(p).trim().isEmpty() && fix.hasAltitude()
                        && !etAlt.hasFocus()) {
                    String alt = formatAltitude(Math.max(0, fix.altitude));
                    Prefs.put(p, Prefs.ALT, alt);
                    suppress = true;
                    etAlt.setText(alt);
                    suppress = false;
                    changed = true;
                }
                if (wantMotion && !speedManualEffective()
                        && Prefs.speedText(p).trim().isEmpty()
                        && fix.hasSpeed() && !etSpeed.hasFocus()) {
                    String speed = formatSpeedKmh(fix.speedMps);
                    Prefs.put(p, Prefs.SPEED_TEXT, speed);
                    suppress = true;
                    etSpeed.setText(speed);
                    suppress = false;
                }
                if (wantMotion && !courseManualEffective()
                        && Prefs.courseText(p).trim().isEmpty()
                        && fix.hasBearing() && !etCourse.hasFocus()) {
                    String course = formatCourse(fix.bearing);
                    Prefs.put(p, Prefs.COURSE_TEXT, course);
                    suppress = true;
                    etCourse.setText(course);
                    suppress = false;
                }
                if (changed) {
                    updateHomeBadges();
                }
            });
        });
    }

    private void refreshPermissionStatus() {
        boolean fine = LocationHelper.hasFine(this);
        boolean coarse = LocationHelper.hasCoarse(this);
        String location = fine ? "精确" : (coarse ? "粗略（建议改为精确）" : "未授权");
        String battery = "未知";
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null) {
                battery = pm.isIgnoringBatteryOptimizations(getPackageName())
                        ? "已关闭优化" : "仍受优化";
            }
        } catch (RuntimeException ignored) {
        }
        String notification;
        if (Build.VERSION.SDK_INT < 33) {
            notification = "系统无需单独授权";
        } else {
            notification = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED ? "允许" : "未授权";
        }
        String background;
        if (Build.VERSION.SDK_INT < 29) {
            background = "系统无需单独授权";
        } else if (LocationHelper.hasBackground(this)) {
            background = "始终允许";
        } else if (fine || coarse) {
            background = "仅前台（后台定时可能受限）";
        } else {
            background = "未授权";
        }
        if (btnBackgroundLocation != null) {
            if (Build.VERSION.SDK_INT < 29) {
                btnBackgroundLocation.setText("后台定位：系统无需单独设置");
            } else if (LocationHelper.hasBackground(this)) {
                btnBackgroundLocation.setText("始终允许定位（已允许）");
            } else {
                btnBackgroundLocation.setText("始终允许定位（后台定时需要）");
            }
        }
        tvPermissionStatus.setText("定位：" + location
                + "\n后台定位：" + background
                + "\n电池优化：" + battery
                + "\n通知：" + notification);
        updateIgateUi();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!receiverRegistered) {
            IntentFilter filter = new IntentFilter();
            filter.addAction(BeaconSender.ACTION_RESULT);
            filter.addAction(BeaconService.ACTION_STATE);
            filter.addAction(RecordStore.ACTION_RECORD);
            filter.addAction(AudioReceiveService.ACTION_LEVEL);
            filter.addAction(AudioReceiveService.ACTION_STATE);
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(resultReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(resultReceiver, filter);
            }
            receiverRegistered = true;
        }
    }

    @Override
    protected void onStop() {
        if (receiverRegistered) {
            unregisterReceiver(resultReceiver);
            receiverRegistered = false;
        }
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        foregroundActivity = this;
        updateIgateUi();
        if (backgroundSettingsOpened) {
            backgroundSettingsOpened = false;
            int action = pendingAction;
            pendingAction = PENDING_NONE;
            refreshPermissionStatus();
            Toast.makeText(this, LocationHelper.hasBackground(this)
                            ? "已允许始终定位"
                            : "未允许始终定位；后台定时可能受限",
                    Toast.LENGTH_LONG).show();
            dispatchPendingAction(action);
        }
        refreshPermissionStatus();
        refreshTimerUi();
        refreshLastMessageCard();
        if (currentPage == PAGE_HOME) {
            refreshHomeFromPrefs();
        }
        loadCachedLocationIfNeeded();
        startLiveMotionIfNeeded();
        startReceiversIfNeeded();
        if (Prefs.timerEnabled(p) && !BeaconSender.isBusy()) {
            startBeaconService(BeaconService.ACTION_START);
        }
    }

    @Override
    protected void onPause() {
        // Keep the APRS-IS receive stream alive while the app is backgrounded
        // (for example while the user sends a message from a browser). It is
        // closed in onDestroy or when the network usage is turned off.
        if (foregroundActivity == this) {
            foregroundActivity = null;
        }
        LocationHelper.stopLive();
        CompassHelper.stop();
        saveHomeFields();
        saveTimerFields();
        saveSettingsFields();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        stopNetworkReceiver();
        if (foregroundActivity == this) {
            foregroundActivity = null;
        }
        LocationHelper.stopLive();
        CompassHelper.stop();
        if (receiverRegistered) {
            unregisterReceiver(resultReceiver);
            receiverRegistered = false;
        }
        io.shutdownNow();
        recordsGeneration++;
        if (recordsTask != null) {
            recordsTask.cancel(true);
            recordsTask = null;
        }
        recordsExecutor.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (currentPage != PAGE_HOME) {
            showPage(PAGE_HOME);
            return;
        }
        super.onBackPressed();
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus == null) {
            return;
        }
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
        }
        focus.clearFocus();
    }

    private String formatDateTime(long at) {
        return new SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA).format(new Date(at));
    }

    private static String firstLine(String s) {
        if (s == null) {
            return "";
        }
        int idx = s.indexOf('\n');
        return idx >= 0 ? s.substring(0, idx) : s;
    }

    private abstract static class SimpleWatcher implements TextWatcher {
        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
        }
    }
}
