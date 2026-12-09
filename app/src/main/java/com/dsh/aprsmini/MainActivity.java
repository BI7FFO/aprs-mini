package com.dsh.aprsmini;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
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
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.Log;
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

public class MainActivity extends Activity
        implements PendingMessageController.Host, RecordsController.Host,
        SettingsBinder.Host {

    private static final int PAGE_HOME = 0;
    private static final int PAGE_TIMER = 1;
    private static final int PAGE_SEND = 2;
    private static final int PAGE_RECORDS = 3;
    private static final int PAGE_SETTINGS = 4;

    private static final int REQ_LOCATION = 1001;
    private static final int REQ_NOTIFICATION = 1002;
    private static final int REQ_BACKGROUND = 1003;
    private static final int REQ_MIC = 1004;
    private static final int REQ_STORAGE = 1005;

    private static final int PENDING_NONE = 0;
    private static final int PENDING_RELOCATE = 1;
    private static final int PENDING_SEND = 2;
    private static final int PENDING_START_TIMER = 3;
    private static final int PENDING_PRECISE = 4;
    private static final int PENDING_BACKGROUND = 5;

    private SharedPreferences p;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private RecordsController recordsController;
    private SettingsBinder settingsBinder;

    private int currentPage = PAGE_HOME;
    private int pendingAction = PENDING_NONE;
    private boolean suppress;
    private boolean igateRestoring;
    private static boolean processStarted;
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
    private CheckBox cbMessageDelay;
    private EditText etMessageDelaySeconds;
    private CheckBox cbSendAck;
    private CheckBox cbAutoReply;
    private CheckBox cbMsgNotify;
    private CheckBox cbParseOnlyOwn;
    private CheckBox cbIgate;
    private EditText etIgateCooldown;
    private EditText etIgateInterval;
    private EditText etIgateComment;
    private TextView tvIgateCommentCount;
    private CheckBox cbIgateRfTx;
    private EditText etIgateMaxHops;
    private EditText etIgateFilterKm;
    private EditText etIgateGlobalInterval;
    private EditText etRemoteTarget;
    private EditText etRemotePause;
    private EditText etRemoteResume;
    private CheckBox cbRemoteEnabled;
    private TextView tvRemoteState;
    private TextView tvRemoteWarning;
    private TextView tvRemotePauseWarning;
    private TextView tvRemoteResumeWarning;
    private CheckBox cbIgateWhitelist;
    private CheckBox cbIgateBlacklist;
    private CheckBox cbIgateGatePath;
    private CheckBox cbIgateBeaconAudio;
    private TextView tvIgateListsFolder;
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
    private PendingMessageController pendingMessages;
    private SquelchController squelchController;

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
    private EditText etFreq;
    private EditText etTone;
    private CheckBox cbToneNarrow;
    private CheckBox cbToneDcs;
    private CheckBox cbToneInvert;
    private EditText etOffset;
    private EditText etRange;
    private TextView tvFreqPreview;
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
    private TextView btnResetSquelch;
    private TextView tvVersion;
    private TextView tvMsgRetry;
    private CheckBox cbMsgRetry;
    private EditText etMsgRetrySeconds;
    private EditText etMsgRetryAttempts;
    private TextView tvMicStatus;
    private TextView tvLevelLabel;
    private View audioPrecarrierBlock;
    private View audioParseBlock;
    private TextView tvNetworkStatus;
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
    private TextView btnStorage;
    private TextView btnRoot;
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
            if (IgateRemoteControl.ACTION_STATE.equals(action)) {
                refreshRemoteState();
                updateIgateUi();
                return;
            }
            if (BeaconSender.ACTION_RESULT.equals(action)) {
                refreshHomeFromPrefs();
                refreshTimerUi();
            } else if (BeaconService.ACTION_STATE.equals(action)) {
                refreshTimerUi();
            } else if (RecordStore.ACTION_RECORD.equals(action)) {
                refreshLastMessageCard();
                if (currentPage == PAGE_RECORDS) {
                    recordsController.refreshRecords();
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
            } else if (MessageRetryTracker.ACTION_STATE.equals(action)) {
                String text = intent.getStringExtra(MessageRetryTracker.EXTRA_TEXT);
                if (text != null && tvMsgStatus != null) {
                    tvMsgStatus.setText(text);
                }
                boolean exhausted = intent.getBooleanExtra(
                        MessageRetryTracker.EXTRA_EXHAUSTED, false);
                if (exhausted) {
                    showRetryExhausted();
                } else if (intent.getBooleanExtra(MessageRetryTracker.EXTRA_WAITING, false)) {
                    showRetryCountdown(
                            intent.getIntExtra(MessageRetryTracker.EXTRA_REMAIN, 0),
                            intent.getIntExtra(MessageRetryTracker.EXTRA_ATTEMPT, 1),
                            intent.getIntExtra(MessageRetryTracker.EXTRA_TOTAL, 5));
                }
                if (intent.getBooleanExtra(MessageRetryTracker.EXTRA_DONE, false)) {
                    if (!exhausted) {
                        hideRetryCountdown();
                    }
                    refreshLastMessageCard();
                }
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        boolean coldStart = !processStarted;
        processStarted = true;
        setContentView(R.layout.activity_main);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        p = Prefs.sp(this);
        // Opening the app clears the "swiped away" state, so the watchdogs may
        // bring the services back again.
        if (Prefs.servicesSuspended(p)) {
            Prefs.putBool(p, Prefs.SUSPENDED, false);
        }
        // Opening the app is a chance to re-arm the watchdog and to bring the
        // services back immediately (a foreground start is always allowed here).
        if (KeepAlive.needed(this)) {
            KeepAlive.arm(this, 5000L);
        } else {
            KeepAlive.sync(this);
        }
        boolean igateWasOn = coldStart && Prefs.igateEnabled(p);
        // Default policy is still "cold start keeps iGate off"; always-on
        // stations can opt into restoring it.
        boolean igateRemembered = igateWasOn && Prefs.igateRemember(p);
        boolean wasIgateOnColdStart = igateWasOn && !igateRemembered;
        if (wasIgateOnColdStart) {
            p.edit().putBoolean(Prefs.IGATE_ENABLED, false)
                    .putBoolean(Prefs.IGATE_PAUSED, false).apply();
        }
        // Same policy for the beacon timer: a cold start stops it unless the
        // user opted into "remember". iGate resume re-applies its own timer.
        if (coldStart && Prefs.timerEnabled(p) && !Prefs.timerRemember(p)) {
            p.edit().putBoolean(Prefs.TIMER_ENABLED, false)
                    .putLong(Prefs.NEXT_SEND_AT, 0L).apply();
        }
        pendingMessages = new PendingMessageController(main, p, this);
        recordsController = new RecordsController(this, p, main, this);
        settingsBinder = new SettingsBinder(this, p, this);
        bindViews();
        recordsController.bind();
        loadFieldsFromPrefs();
        squelchController = new SquelchController(this, levelMeter, tvLevelLabel,
                btnResetSquelch, p);
        squelchController.bind();
        maybeAskStorageOnce();
        setupNavigation();
        setupHomeListeners();
        setupTimerListeners();
        setupSendListeners();
        setupSettingsListeners();
        refreshAllUi();
        showPage(PAGE_HOME);
        if (wasIgateOnColdStart) {
            restoreIgateSnapshot();
            // The snapshot restores the pre-iGate timer state; the cold-start
            // policy still wins unless the user asked to remember the timer.
            if (!Prefs.timerRemember(p)) {
                p.edit().putBoolean(Prefs.TIMER_ENABLED, false)
                        .putLong(Prefs.NEXT_SEND_AT, 0L).apply();
            }
            updateIgateUi();
            refreshTimerUi();
            refreshRemoteState();
        } else if (igateRemembered) {
            // Resume the station as it was. Re-assert the locked iGate config
            // (SSID 10, /r icon, network+audio, timer) so a resumed station can
            // never run with half-applied settings, then bring the services up.
            applyIgateAutoConfig();
            updateIgateUi();
            refreshRemoteState();
            startReceiversIfNeeded();
            AprsIsSession.get(this).reconnect();
        }
        getWindow().getDecorView().postDelayed(this::maybeAskInitialLocation, 500L);
        // A cold start after the process was reaped leaves the stored flags on
        // but no service behind them, and a previous swipe left the watchdogs
        // suspended. Re-arm and bring back whatever the user has enabled.
        KeepAlive.resume(this);
        if (Prefs.timerEnabled(p)) {
            startBeaconService(BeaconService.ACTION_START);
        }
        if (KeepAlive.audioWanted(p)) {
            startAudioService();
        }
        maybeRestoreRootGrant();
    }

    private void bindViews() {
        pageHome = findViewById(R.id.page_home);
        pageTimer = findViewById(R.id.page_timer);
        pageSend = findViewById(R.id.page_send);
        pageRecords = findViewById(R.id.page_records);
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
        etFreq = findViewById(R.id.et_freq);
        etTone = findViewById(R.id.et_tone);
        cbToneNarrow = findViewById(R.id.cb_tone_narrow);
        cbToneDcs = findViewById(R.id.cb_tone_dcs);
        cbToneInvert = findViewById(R.id.cb_tone_invert);
        etOffset = findViewById(R.id.et_offset);
        etRange = findViewById(R.id.et_range);
        tvFreqPreview = findViewById(R.id.tv_freq_preview);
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
        btnResetSquelch = findViewById(R.id.btn_reset_squelch);
        tvVersion = findViewById(R.id.tv_version);
        cbMsgRetry = findViewById(R.id.cb_msg_retry);
        etMsgRetrySeconds = findViewById(R.id.et_msg_retry_seconds);
        etMsgRetryAttempts = findViewById(R.id.et_msg_retry_attempts);
        tvMsgRetry = findViewById(R.id.tv_msg_retry);
        if (tvMsgRetry != null) {
            tvMsgRetry.setOnClickListener(v -> {
                if (MessageRetryTracker.isWaiting()) {
                    MessageRetryTracker.cancel();
                    showRetryCancelled();
                    if (tvMsgStatus != null) {
                        tvMsgStatus.setText("已取消重传，不再等待回执。");
                    }
                } else {
                    hideRetryCountdown();
                }
            });
        }
        tvMicStatus = findViewById(R.id.tv_mic_status);
        tvLevelLabel = findViewById(R.id.tv_level_label);
        audioPrecarrierBlock = findViewById(R.id.audio_precarrier_block);
        audioParseBlock = findViewById(R.id.audio_parse_block);
        tvNetworkStatus = findViewById(R.id.tv_network_status);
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
        etIgateInterval = findViewById(R.id.et_igate_interval);
        etIgateComment = findViewById(R.id.et_igate_comment);
        tvIgateCommentCount = findViewById(R.id.tv_igate_comment_count);
        cbIgateRfTx = findViewById(R.id.cb_igate_rf_tx);
        etIgateMaxHops = findViewById(R.id.et_igate_max_hops);
        etIgateFilterKm = findViewById(R.id.et_igate_filter_km);
        etIgateGlobalInterval = findViewById(R.id.et_igate_global_interval);
        etRemoteTarget = findViewById(R.id.et_remote_target);
        etRemotePause = findViewById(R.id.et_remote_pause);
        etRemoteResume = findViewById(R.id.et_remote_resume);
        cbRemoteEnabled = findViewById(R.id.cb_remote_enabled);
        tvRemoteState = findViewById(R.id.tv_remote_state);
        tvRemoteWarning = findViewById(R.id.tv_remote_warning);
        tvRemotePauseWarning = findViewById(R.id.tv_remote_pause_warning);
        tvRemoteResumeWarning = findViewById(R.id.tv_remote_resume_warning);
        cbIgateWhitelist = findViewById(R.id.cb_igate_whitelist);
        cbIgateBlacklist = findViewById(R.id.cb_igate_blacklist);
        cbIgateGatePath = findViewById(R.id.cb_igate_gate_path);
        cbIgateBeaconAudio = findViewById(R.id.cb_igate_beacon_audio);
        tvIgateListsFolder = findViewById(R.id.tv_igate_lists_folder);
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
        btnStorage = findViewById(R.id.btn_storage);
        tvPermissionStatus = findViewById(R.id.tv_permission_status);
        btnRoot = findViewById(R.id.btn_root);
        if (btnRoot != null) {
            btnRoot.setOnClickListener(v -> requestRootPermission());
            paintRootButton(rootState);
        }
        tvGpl = findViewById(R.id.tv_gpl);
        tvLegalNotice = findViewById(R.id.tv_legal_notice);
    }

    private void loadFieldsFromPrefs() {
        withSuppress(() -> {
            etLon.setText(Prefs.lonText(p));
            etLat.setText(Prefs.latText(p));
            etAlt.setText(Prefs.alt(p));
            etSpeed.setText(Prefs.speedText(p));
            etCourse.setText(Prefs.courseText(p));
            // Manual flags are a user decision, not a function of whether the
            // field currently has text: a blank manual field simply means "omit
            // this item", it must not silently fall back to automatic (which
            // would then trigger a location request on the next send).
            cbSendAlt.setChecked(Prefs.sendAltitude(p));
            cbSendMotion.setChecked(Prefs.sendMotion(p));
            cbAlwaysLocation.setChecked(Prefs.alwaysLocation(p));
            settingsBinder.loadFromPrefs();
            etDest.setText(Prefs.destination(p));
            etPath.setText(Prefs.path(p));
            cbQAuto.setChecked(Prefs.qAuto(p));
            updateQConstructLabel();
            setQFieldsEnabled(cbQAuto.isChecked());
            etComment.setText(Prefs.comment(p));
            etFreq.setText(Prefs.frequency(p));
            etTone.setText(Prefs.tone(p));
            cbToneNarrow.setChecked(Prefs.toneNarrow(p));
            cbToneDcs.setChecked(Prefs.toneDcs(p));
            cbToneInvert.setChecked(Prefs.toneInvert(p));
            cbToneInvert.setEnabled(cbToneDcs.isChecked());
            etOffset.setText(Prefs.offset(p));
            etRange.setText(Prefs.range(p));
            updateFreqPreview();
            etInterval.setText(Prefs.interval(p));
            cbReduce.setChecked(Prefs.reduce(p));
            etSkipCount.setText(Prefs.skipCount(p));
            etMoveThreshold.setText(Prefs.threshold(p));
            setupBaroCalibration();
            setupGeoidCalibration();
            setReduceFieldsEnabled(cbReduce.isChecked());
            setFuzzyFieldsEnabled(cbFuzzy.isChecked());
            pendingMessages.restoreDraft();
        });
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
            recordsController.cancelPending();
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
            recordsController.refreshRecords();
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
            if (!hasFocus && !suppress) {
                savePositionTexts();
            }
        });
        etLat.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && !suppress) {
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
            if (!hasFocus && !suppress) {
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
            if (!hasFocus && !suppress) {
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
            if (!hasFocus && !suppress) {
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
                withSuppress(() -> {
                    etDest.setText(dest);
                });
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
                    withSuppress(() -> {
                        etPath.setText(normalized);
                    });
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
                updateFreqPreview();
            }
        });
        etFreq.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.FREQUENCY, s.toString());
                }
                updateFreqPreview();
                updateMessageCount();
            }
        });
        etTone.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.TONE, s.toString());
                }
                updateFreqPreview();
                updateMessageCount();
            }
        });
        etOffset.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.OFFSET, s.toString());
                }
                updateFreqPreview();
                updateMessageCount();
            }
        });
        etRange.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.RANGE, s.toString());
                }
                updateFreqPreview();
                updateMessageCount();
            }
        });
        cbToneNarrow.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!suppress) {
                Prefs.putBool(p, Prefs.TONE_NARROW, isChecked);
            }
            updateFreqPreview();
            updateMessageCount();
        });
        cbToneDcs.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!suppress) {
                Prefs.putBool(p, Prefs.TONE_DCS, isChecked);
            }
            if (cbToneInvert != null) {
                cbToneInvert.setEnabled(isChecked);
            }
            updateFreqPreview();
            updateMessageCount();
        });
        cbToneInvert.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!suppress) {
                Prefs.putBool(p, Prefs.TONE_INVERT, isChecked);
            }
            updateFreqPreview();
            updateMessageCount();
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
                || Prefs.speedManual(p) || Prefs.courseManual(p);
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

    private void startLiveMotionIfNeeded() {
        if ((currentPage != PAGE_HOME && currentPage != PAGE_TIMER)
                || (!cbSendMotion.isChecked() && !cbAlwaysLocation.isChecked())
                || !LocationHelper.hasAny(this)
                || !LocationHelper.isLocationEnabled(this)
                || (!cbAlwaysLocation.isChecked()
                && Prefs.speedManual(p) && Prefs.courseManual(p))) {
            LocationHelper.stopLive();
            CompassHelper.stop();
            return;
        }
        CompassHelper.start(this);
        LocationHelper.startLive(this, fix -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (!Prefs.speedManual(p) && fix.hasSpeed() && !etSpeed.hasFocus()) {
                String speed = formatSpeedKmh(fix.speedMps);
                if (!speed.equals(etSpeed.getText().toString())) {
                    Prefs.put(p, Prefs.SPEED_TEXT, speed);
                    withSuppress(() -> {
                        etSpeed.setText(speed);
                    });
                }
            }
            if (!Prefs.courseManual(p) && fix.hasBearing() && !etCourse.hasFocus()) {
                String course = formatCourse(fix.bearing);
                if (!course.equals(etCourse.getText().toString())) {
                    Prefs.put(p, Prefs.COURSE_TEXT, course);
                    withSuppress(() -> {
                        etCourse.setText(course);
                    });
                }
            }
            refreshCompassOffsetUi();
        });
    }

    private void refreshAutoFields() {
        if (refreshingAuto) {
            return;
        }
        final boolean wantAltitude = cbSendAlt.isChecked() && !Prefs.altManual(p);
        final boolean wantMotion = cbSendMotion.isChecked()
                && !(Prefs.speedManual(p) && Prefs.courseManual(p));
        boolean needCoords = !Prefs.posManual(p);
        if (!needCoords && !wantAltitude && !wantMotion) {
            Toast.makeText(this, "坐标、海拔、速度/方向均为手动，不主动获取定位",
                    Toast.LENGTH_SHORT).show();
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
                        final boolean[] changed = {false};
                        withSuppress(() -> {
                            if (!Prefs.posManual(p)) {
                                String lon = AprsPacket.formatLonDms(fix.lon);
                                String lat = AprsPacket.formatLatDms(fix.lat);
                                Prefs.put(p, Prefs.LON_TEXT, lon);
                                Prefs.put(p, Prefs.LAT_TEXT, lat);
                                etLon.setText(lon);
                                etLat.setText(lat);
                                changed[0] = true;
                            }
                            if (wantAltitude && fix.hasAltitude()) {
                                String alt = formatAltitude(fix.altitude);
                                Prefs.put(p, Prefs.ALT, alt);
                                etAlt.setText(alt);
                                changed[0] = true;
                            }
                            if (wantMotion && !Prefs.speedManual(p) && fix.hasSpeed()) {
                                String speed = formatSpeedKmh(fix.speedMps);
                                Prefs.put(p, Prefs.SPEED_TEXT, speed);
                                etSpeed.setText(speed);
                                changed[0] = true;
                            }
                            if (wantMotion && !Prefs.courseManual(p) && fix.hasBearing()) {
                                String course = formatCourse(fix.bearing);
                                Prefs.put(p, Prefs.COURSE_TEXT, course);
                                etCourse.setText(course);
                                changed[0] = true;
                            }
                        });
                        updateHomeBadges();
                        startLiveMotionIfNeeded();
                        Toast.makeText(MainActivity.this, changed[0]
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
        if (pendingMessages.hasPending()) {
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
                    withSuppress(() -> {
                        cbMsgNetwork.setChecked(false);
                    });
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
        withSuppress(() -> {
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
        });
        updateMessageSendState();
    }

    @Override
    public void validateAutoReplyInput() {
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
        if (!Prefs.getBool(p, Prefs.IGATE_SNAPSHOT_VALID, false)) {
            saveIgateSnapshot();
        }
        Prefs.putBool(p, Prefs.IGATE_ENABLED, true);
        applyIgateAutoConfig();
        updateIgateUi();
        startReceiversIfNeeded();
        AprsIsSession.get(this).reconnect();
        sendIgateBeaconNow(3);
    }

    private void applyIgateAutoConfig() {
        p.edit()
                .putString(Prefs.SSID_TEXT, "10")
                .putString(Prefs.ICON, "/r")
                .putBoolean(Prefs.FUZZY, false)
                .putBoolean(Prefs.USE_NETWORK, true)
                .putBoolean(Prefs.USE_AUDIO, true)
                .putBoolean(Prefs.AUDIO_PARSE, true)
                .putBoolean(Prefs.POS_MANUAL, false)
                .putBoolean(Prefs.TIMER_ENABLED, true)
                .putBoolean(Prefs.REDUCE, false)
                .putLong(Prefs.NEXT_SEND_AT, 0L)
                .apply();
        withSuppress(() -> {
            etSsid.setText("10");
            btnIcon.setText(Icons.label("/r") + "   ▾");
            cbFuzzy.setChecked(false);
            cbUseNetwork.setChecked(true);
            cbUseAudio.setChecked(true);
            cbAudioParse.setChecked(true);
            cbReduce.setChecked(false);
        });
        applySsidConstraints();
        updateAudioControls(true);
        forceIgateAutoPosition();
        updateHomeBadges();
        updateIdentityPreview();
        timerOn = true;
        startBeaconService(BeaconService.ACTION_START);
        refreshTimerUi();
        ensureMicPermission(true);
    }

    private void saveIgateSnapshot() {
        saveHomeFields();
        saveTimerFields();
        withSuppress(() -> settingsBinder.saveToPrefs());
        p.edit()
                .putBoolean(Prefs.IGATE_SNAPSHOT_VALID, true)
                .putString(Prefs.IGATE_SNAP_SSID, Prefs.ssidText(p))
                .putString(Prefs.IGATE_SNAP_ICON, Prefs.icon(p))
                .putBoolean(Prefs.IGATE_SNAP_FUZZY, Prefs.fuzzy(p))
                .putBoolean(Prefs.IGATE_SNAP_USE_NETWORK, Prefs.useNetwork(p))
                .putBoolean(Prefs.IGATE_SNAP_USE_AUDIO, Prefs.useAudio(p))
                .putBoolean(Prefs.IGATE_SNAP_AUDIO_PARSE, Prefs.audioParse(p))
                .putBoolean(Prefs.IGATE_SNAP_POS_MANUAL, Prefs.posManual(p))
                .putString(Prefs.IGATE_SNAP_LON, Prefs.lonText(p))
                .putString(Prefs.IGATE_SNAP_LAT, Prefs.latText(p))
                .putBoolean(Prefs.IGATE_SNAP_TIMER, Prefs.timerEnabled(p))
                .putString(Prefs.IGATE_SNAP_INTERVAL, Prefs.interval(p))
                .putBoolean(Prefs.IGATE_SNAP_REDUCE, Prefs.reduce(p))
                .putString(Prefs.IGATE_SNAP_SKIP, Prefs.skipCount(p))
                .putString(Prefs.IGATE_SNAP_THRESHOLD, Prefs.threshold(p))
                .apply();
    }

    private void restoreIgateSnapshot() {
        if (!Prefs.getBool(p, Prefs.IGATE_SNAPSHOT_VALID, false)) {
            return;
        }
        String ssid = p.getString(Prefs.IGATE_SNAP_SSID, Prefs.ssidText(p));
        String icon = p.getString(Prefs.IGATE_SNAP_ICON, Prefs.icon(p));
        boolean fuzzy = p.getBoolean(Prefs.IGATE_SNAP_FUZZY, Prefs.fuzzy(p));
        boolean useNetwork = p.getBoolean(Prefs.IGATE_SNAP_USE_NETWORK,
                Prefs.useNetwork(p));
        boolean useAudio = p.getBoolean(Prefs.IGATE_SNAP_USE_AUDIO, Prefs.useAudio(p));
        boolean audioParse = p.getBoolean(Prefs.IGATE_SNAP_AUDIO_PARSE,
                Prefs.audioParse(p));
        boolean posManual = p.getBoolean(Prefs.IGATE_SNAP_POS_MANUAL,
                Prefs.posManual(p));
        String lon = p.getString(Prefs.IGATE_SNAP_LON, Prefs.lonText(p));
        String lat = p.getString(Prefs.IGATE_SNAP_LAT, Prefs.latText(p));
        boolean timer = p.getBoolean(Prefs.IGATE_SNAP_TIMER, false);
        String interval = p.getString(Prefs.IGATE_SNAP_INTERVAL, Prefs.interval(p));
        boolean reduce = p.getBoolean(Prefs.IGATE_SNAP_REDUCE, Prefs.reduce(p));
        String skip = p.getString(Prefs.IGATE_SNAP_SKIP, Prefs.skipCount(p));
        String threshold = p.getString(Prefs.IGATE_SNAP_THRESHOLD, Prefs.threshold(p));

        withSuppress(() -> {
            p.edit()
                    .putString(Prefs.SSID_TEXT, ssid)
                    .putString(Prefs.ICON, icon)
                    .putBoolean(Prefs.FUZZY, fuzzy)
                    .putBoolean(Prefs.USE_NETWORK, useNetwork)
                    .putBoolean(Prefs.USE_AUDIO, useAudio)
                    .putBoolean(Prefs.AUDIO_PARSE, audioParse)
                    .putBoolean(Prefs.POS_MANUAL, posManual)
                    .putString(Prefs.LON_TEXT, lon)
                    .putString(Prefs.LAT_TEXT, lat)
                    .putString(Prefs.INTERVAL, interval)
                    .putBoolean(Prefs.REDUCE, reduce)
                    .putString(Prefs.SKIP_COUNT, skip)
                    .putString(Prefs.THRESHOLD, threshold)
                    .putBoolean(Prefs.TIMER_ENABLED, timer)
                    .putLong(Prefs.NEXT_SEND_AT, 0L)
                    .remove(Prefs.IGATE_SNAPSHOT_VALID)
                    .apply();
            settingsBinder.loadFromPrefs();
            etInterval.setText(Prefs.interval(p));
            cbReduce.setChecked(Prefs.reduce(p));
            etSkipCount.setText(Prefs.skipCount(p));
            etMoveThreshold.setText(Prefs.threshold(p));
            setReduceFieldsEnabled(cbReduce.isChecked());
        });
        refreshHomeFromPrefs();
        updateHomeBadges();
        if (!posManual) {
            refreshAutoFields();
        }
        timerOn = timer;
        refreshTimerUi();
        if (timer) {
            startBeaconService(BeaconService.ACTION_START);
        } else {
            try {
                stopService(new Intent(this, BeaconService.class));
            } catch (RuntimeException ignored) {
            }
        }
    }

    private void disableIgateAndRestore() {
        if (igateRestoring) {
            return;
        }
        igateRestoring = true;
        etLon.clearFocus();
        etLat.clearFocus();
        Prefs.putBool(p, Prefs.IGATE_ENABLED, false);
        withSuppress(() -> cbIgate.setChecked(false));
        restoreIgateSnapshot();
        updateIgateUi();
        startReceiversIfNeeded();
        AprsIsSession.get(this).reconnect();
        igateRestoring = false;
    }

    private void updateIgateCommentCount() {
        if (tvIgateCommentCount == null || etIgateComment == null) {
            return;
        }
        int bytes = AprsPacket.utf8Length(etIgateComment.getText().toString());
        int max = AprsPacket.MAX_COMMENT_BYTES;
        if (bytes > max) {
            tvIgateCommentCount.setText(bytes + " / " + max
                    + " B，超过 " + (bytes - max) + " 字节，发送时会被截断");
            tvIgateCommentCount.setTextColor(getColor(R.color.red));
        } else {
            tvIgateCommentCount.setText(bytes + " / " + max + " B");
            tvIgateCommentCount.setTextColor(getColor(R.color.muted));
        }
    }

    private void validateRemoteFields() {
        updateRemoteWarning();
        // Target/code edits do not change the APRS-IS login filter.  Do not
        // reconnect the shared session just because focus left a field.
        startReceiversIfNeeded();
    }

    private boolean remoteFieldsValid() {
        String target = etRemoteTarget.getText().toString().trim();
        String pause = etRemotePause.getText().toString().trim();
        String resume = etRemoteResume.getText().toString().trim();
        return !target.isEmpty() && AprsPacket.isValidAddressee(target)
                && !pause.isEmpty() && AprsPacket.isValidMessageText(pause)
                && !resume.isEmpty() && AprsPacket.isValidMessageText(resume);
    }

    private void updateRemoteWarning() {
        if (tvRemoteWarning == null) {
            return;
        }
        String target = etRemoteTarget.getText().toString().trim();
        String pause = etRemotePause.getText().toString().trim();
        String resume = etRemoteResume.getText().toString().trim();
        boolean enabled = cbRemoteEnabled.isChecked();

        String general = null;
        if (!enabled) {
            general = "遥毙控制未启用，上线码/下线码不会工作。";
        } else if (target.isEmpty()) {
            general = "控制呼号为空：该遥毙消息无效，上线码/下线码不会工作。";
        } else if (!AprsPacket.isValidAddressee(target)) {
            general = "控制呼号格式无效：请填写正确呼号（可带 -SSID），"
                    + "该遥毙消息不会工作。";
        }
        if (general == null) {
            tvRemoteWarning.setVisibility(View.GONE);
        } else {
            tvRemoteWarning.setText(general);
            tvRemoteWarning.setVisibility(View.VISIBLE);
        }

        if (!enabled) {
            tvRemotePauseWarning.setVisibility(View.GONE);
            tvRemoteResumeWarning.setVisibility(View.GONE);
            return;
        }

        String pauseMessage = null;
        if (pause.isEmpty()) {
            pauseMessage = "下线码为空，暂停不会工作。";
        } else if (!AprsPacket.isValidMessageText(pause)) {
            pauseMessage = "下线码无效：仅可打印 ASCII，最多 67 字符。";
        } else {
            java.util.List<String> notes = new java.util.ArrayList<>();
            if (pause.length() < 6) {
                notes.add("少于 6 位，码长太短，可能不安全");
            }
            if (pause.equalsIgnoreCase(resume)) {
                notes.add("与上线码相同，将优先按下线码暂停");
            }
            if (!notes.isEmpty()) {
                pauseMessage = android.text.TextUtils.join("；", notes);
            }
        }
        if (pauseMessage == null) {
            tvRemotePauseWarning.setVisibility(View.GONE);
        } else {
            tvRemotePauseWarning.setText(pauseMessage);
            tvRemotePauseWarning.setVisibility(View.VISIBLE);
        }

        String resumeMessage = null;
        if (resume.isEmpty()) {
            resumeMessage = "上线码为空，恢复不会工作。";
        } else if (!AprsPacket.isValidMessageText(resume)) {
            resumeMessage = "上线码无效：仅可打印 ASCII，最多 67 字符。";
        } else {
            java.util.List<String> notes = new java.util.ArrayList<>();
            if (resume.length() < 6) {
                notes.add("少于 6 位，码长太短，可能不安全");
            }
            if (resume.equalsIgnoreCase(pause)) {
                notes.add("与下线码相同，恢复码不会生效");
            }
            if (!notes.isEmpty()) {
                resumeMessage = android.text.TextUtils.join("；", notes);
            }
        }
        if (resumeMessage == null) {
            tvRemoteResumeWarning.setVisibility(View.GONE);
        } else {
            tvRemoteResumeWarning.setText(resumeMessage);
            tvRemoteResumeWarning.setVisibility(View.VISIBLE);
        }
    }

    private void refreshRemoteState() {
        if (tvRemoteState == null) {
            return;
        }
        boolean paused = Prefs.igatePaused(p);
        tvRemoteState.setText(paused ? "已暂停" : "正在运行");
        tvRemoteState.setBackgroundResource(paused
                ? R.drawable.bg_warn_btn : R.drawable.bg_primary_btn);
        updateRemoteWarning();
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

    @Override
    public int currentIgateCooldownSeconds() {
        try {
            int value = Integer.parseInt(etIgateCooldown.getText().toString().trim());
            return Math.max(0, Math.min(300, value));
        } catch (NumberFormatException e) {
            return Prefs.igateCooldownSeconds(p);
        }
    }

    private void normalizeIgateCooldownField() {
        int value = currentIgateCooldownSeconds();
        withSuppress(() -> {
            etIgateCooldown.setText(String.valueOf(value));
        });
        Prefs.put(p, Prefs.IGATE_COOLDOWN_SECONDS, String.valueOf(value));
    }

    private boolean igateEligible() {
        return LocationHelper.hasFine(this);
    }

    @Override
    public boolean igateActive() {
        return Prefs.igateEnabled(p) && igateEligible();
    }

    private void updateIgateUi() {
        if (cbIgate == null || tvIgateStatus == null || etIgateCooldown == null) {
            return;
        }
        boolean eligible = igateEligible();
        if (!eligible) {
            if (cbIgate.isChecked() && !igateRestoring) {
                disableIgateAndRestore();
                return;
            }
            cbIgate.setEnabled(false);
            cbIgate.setAlpha(0.4f);
            etIgateCooldown.setEnabled(false);
            if (etIgateInterval != null) {
                etIgateInterval.setEnabled(false);
            }
            tvIgateStatus.setText(!LocationHelper.hasAny(this)
                    ? "iGate 需要位置权限。"
                    : "iGate 需要精确位置权限（仅粗略定位不够）。");
        } else {
            cbIgate.setEnabled(true);
            cbIgate.setAlpha(1f);
            etIgateCooldown.setEnabled(true);
            if (etIgateInterval != null) {
                etIgateInterval.setEnabled(true);
            }
            if (Prefs.igateEnabled(p)) {
                if (!cbIgate.isChecked()) {
                    withSuppress(() -> cbIgate.setChecked(true));
                }
                tvIgateStatus.setText(Prefs.igatePaused(p)
                        ? "iGate 已暂停转发：IS→RF 和 RF→IS 暂停，iGate 未关闭，音频解析保留。"
                        : "iGate 已启用：自动配置已应用，自动位置与定时信标运行中；iGate 信标间隔 "
                        + Prefs.igateInterval(p) + "（秒 / m / h）。");
            } else {
                tvIgateStatus.setText("定位权限已具备，可启用。启用后自动配置并保存原设置快照。");
            }
        }
        updateAudioControls(cbUseAudio.isChecked());
        boolean active = eligible && Prefs.igateEnabled(p);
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
                withSuppress(() -> cbReduce.setChecked(false));
            }
            if (!Prefs.timerEnabled(p)) {
                timerOn = true;
                startBeaconService(BeaconService.ACTION_START);
                refreshTimerUi();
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
        setIgateLocked(etCallsign, active);
        setIgateLocked(etSsid, active);
        setIgateLocked(btnSaveSsid, active);
        setIgateLocked(btnIcon, active);
        setIgateLocked(cbUseNetwork, active);
        setIgateLocked(cbUseAudio, active);
        if (active) {
            setIgateLocked(cbAudioParse, true);
        }
        setIgateLocked(btnTimerToggle, active);
        setIgateLocked(etInterval, active);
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
            withSuppress(() -> cbAudioParse.setChecked(true));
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

    @Override
    public boolean isRecordsPageVisible() {
        return currentPage == PAGE_RECORDS;
    }

    @Override
    public void openSendTo(String call) {
        if (pendingMessages.hasPending()) {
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
        if (pendingMessages.hasPending()) {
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
        if (pendingMessages.hasPending()) {
            pendingMessages.undo();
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
        if (cbMessageDelay.isChecked()) {
            pendingMessages.start(to, body, messageId, useNetwork, useAudio,
                    settingsBinder.currentMessageDelaySeconds());
        } else {
            sendMessageNow(to, body, useNetwork, useAudio, messageId);
        }
    }

    private void showRetryCountdown(int remainSeconds, int attempt, int total) {
        if (tvMsgRetry == null) {
            return;
        }
        int attempts = Math.max(1, total);
        String text = "等待 " + Math.max(0, remainSeconds) + " 秒后重传("
                + Math.max(1, Math.min(attempt, attempts)) + "/" + attempts + ")，点击取消";
        SpannableString span = new SpannableString(text);
        int start = text.indexOf("取消");
        if (start >= 0) {
            span.setSpan(new ForegroundColorSpan(getColor(R.color.link_blue)),
                    start, start + 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            span.setSpan(new StyleSpan(Typeface.BOLD),
                    start, start + 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        tvMsgRetry.setTextColor(getColor(R.color.ink));
        tvMsgRetry.setText(span);
        tvMsgRetry.setVisibility(View.VISIBLE);
    }

    private void showRetryCancelled() {
        if (tvMsgRetry == null) {
            return;
        }
        tvMsgRetry.setText("重传被手动取消");
        tvMsgRetry.setTextColor(getColor(R.color.amber));
        tvMsgRetry.setVisibility(View.VISIBLE);
    }

    private void showRetryExhausted() {
        if (tvMsgRetry == null) {
            return;
        }
        tvMsgRetry.setText("重传次数耗尽");
        tvMsgRetry.setTextColor(getColor(R.color.red));
        tvMsgRetry.setVisibility(View.VISIBLE);
    }

    private void hideRetryCountdown() {
        if (tvMsgRetry != null) {
            tvMsgRetry.setVisibility(View.GONE);
        }
    }
    private void applyVersionLabel() {
        if (tvVersion == null) {
            return;
        }
        String name;
        try {
            name = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            name = "2.3.0";
        }
        tvVersion.setText("APRS 迷你信标 " + name + " · APRS Mini");
    }
    @Override
    public void onComposingStateChanged(boolean pending, int remainingSeconds) {
        if (pending) {
            btnSendMessage.setText("撤回（" + remainingSeconds + "）");
            setSendButtonWithdrawing(true);
            setMessageFieldsEnabled(false, "等待倒计时结束");
            tvMsgStatus.setText("等待发送；点“撤回”可取消。");
        } else {
            btnSendMessage.setText("发送");
            setSendButtonWithdrawing(false);
            setMessageFieldsEnabled(true, "");
        }
    }

    @Override
    public void onDispatch(String to, String body, boolean useNetwork, boolean useAudio,
                           String messageId) {
        sendMessageNow(to, body, useNetwork, useAudio, messageId);
    }

    @Override
    public void onWithdrawn(String to, String body) {
        hideMsgWarning();
        etMsgTo.setText(to);
        etMsgText.setText(body);
    }

    @Override
    public void onStatus(String text) {
        tvMsgStatus.setText(text);
    }

    @Override
    public void onDraftRestored() {
        Toast.makeText(this, "应用退出，已自动撤回发送", Toast.LENGTH_LONG).show();
    }

    private void sendMessageNow(String to, String body, boolean useNetwork,
                                boolean useAudio, String messageId) {
        Prefs.setLastMessage(p, to, body, messageId);
        refreshLastMessageCard();
        if (MessageRetryTracker.isWaiting()) {
            tvMsgStatus.setText("上一条消息还在等待回执，这一条将接替它重发。");
        }
        MessageRetryTracker.submit(this, to, body, messageId, useNetwork, useAudio);
    }

    private void setupSettingsListeners() {
        settingsBinder.bind();
        cbIgate.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppress) {
                return;
            }
            if (isChecked && !igateEligible()) {
                withSuppress(() -> {
                    cbIgate.setChecked(false);
                });
                updateIgateUi();
                Toast.makeText(this, "iGate 需要位置权限和精确位置权限",
                        Toast.LENGTH_LONG).show();
                return;
            }
            if (isChecked && !Prefs.igateLegalConfirmed(p)) {
                withSuppress(() -> {
                    cbIgate.setChecked(false);
                });
                updateIgateUi();
                showIgateLegalGateDialog();
                return;
            }
            if (isChecked) {
                enableIgateNow();
            } else {
                disableIgateAndRestore();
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
        etIgateInterval.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.IGATE_INTERVAL, s.toString().trim());
                    if (Prefs.igateEnabled(p) && Prefs.timerEnabled(p)) {
                        startBeaconService(BeaconService.ACTION_RELOAD);
                    }
                }
            }
        });
        etIgateComment.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.IGATE_COMMENT, s.toString());
                    updateIgateCommentCount();
                }
            }
        });
        cbIgateRfTx.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppress) {
                return;
            }
            Prefs.putBool(p, Prefs.IGATE_RF_TX, isChecked);
            startReceiversIfNeeded();
            AprsIsSession.get(this).reconnect();
        });
        etIgateMaxHops.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.IGATE_MAX_HOPS, s.toString().trim());
                }
            }
        });
        etIgateFilterKm.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.IGATE_FILTER_KM, s.toString().trim());
                }
            }
        });
        etIgateFilterKm.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && !suppress && igateActive()) {
                AprsIsSession.get(this).reconnect();
            }
        });
        etIgateGlobalInterval.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.IGATE_GLOBAL_INTERVAL, s.toString().trim());
                }
            }
        });
        cbIgateWhitelist.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppress) {
                return;
            }
            if (isChecked && cbIgateBlacklist.isChecked()) {
                withSuppress(() -> cbIgateBlacklist.setChecked(false));
                Prefs.putBool(p, Prefs.IGATE_BLACKLIST, false);
            }
            Prefs.putBool(p, Prefs.IGATE_WHITELIST, isChecked);
        });
        cbIgateBlacklist.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppress) {
                return;
            }
            if (isChecked && cbIgateWhitelist.isChecked()) {
                withSuppress(() -> cbIgateWhitelist.setChecked(false));
                Prefs.putBool(p, Prefs.IGATE_WHITELIST, false);
            }
            Prefs.putBool(p, Prefs.IGATE_BLACKLIST, isChecked);
        });
        cbIgateGatePath.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!suppress) {
                Prefs.putBool(p, Prefs.IGATE_GATE_PATH, isChecked);
            }
        });
        cbIgateBeaconAudio.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!suppress) {
                Prefs.putBool(p, Prefs.IGATE_BEACON_AUDIO, isChecked);
            }
        });
        cbRemoteEnabled.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!suppress) {
                Prefs.putBool(p, Prefs.REMOTE_ENABLED, isChecked);
                updateRemoteWarning();
                startReceiversIfNeeded();
                AprsIsSession.get(this).reconnect();
            }
        });
        etRemoteTarget.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.REMOTE_TARGET,
                            s.toString().trim().toUpperCase(Locale.US));
                    updateRemoteWarning();
                }
            }
        });
        etRemoteTarget.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && !suppress) {
                validateRemoteFields();
            }
        });
        etRemotePause.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.REMOTE_PAUSE_CODE, s.toString().trim());
                    updateRemoteWarning();
                }
            }
        });
        etRemotePause.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && !suppress) {
                validateRemoteFields();
            }
        });
        etRemoteResume.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!suppress) {
                    Prefs.put(p, Prefs.REMOTE_RESUME_CODE, s.toString().trim());
                    updateRemoteWarning();
                }
            }
        });
        etRemoteResume.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && !suppress) {
                validateRemoteFields();
            }
        });
        tvRemoteState.setOnClickListener(v -> {
            IgateRemoteControl.toggleManually(this);
            refreshRemoteState();
        });
        refreshRemoteState();
        updateIgateCommentCount();
        tvIgateListsFolder.setOnClickListener(v -> IgateLists.openFolder(this));
        IgateLists.ensureFiles(this);
        tvGpl.setOnClickListener(v -> showGplDialog());
        setupLegalNotice();
        setupIgateLegalNotice();

        btnBatteryOpt.setOnClickListener(v -> requestIgnoreBatteryOptimizations());
        btnAppBattery.setOnClickListener(v -> openAppDetails());
        btnLocationSettings.setOnClickListener(v -> openLocationSettings());
        btnPrecise.setOnClickListener(v -> requestPreciseLocation());
        btnBackgroundLocation.setOnClickListener(v -> requestBackgroundFromSettings());
        btnNotification.setOnClickListener(v -> requestNotificationPermission(false));
        if (btnStorage != null) {
            btnStorage.setOnClickListener(v -> requestStoragePermission());
        }
    }

    @Override
    public void persistUsage() {
        Prefs.putBool(p, Prefs.USE_NETWORK, cbUseNetwork.isChecked());
        Prefs.putBool(p, Prefs.USE_AUDIO, cbUseAudio.isChecked());
        if (!cbUseNetwork.isChecked()) {
            // Only audio left: release the shared APRS-IS connection.
            AprsIsSession.get(this).stop();
        }
    }

    @Override
    public void ensureMicPermission(boolean request) {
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

    @Override
    public void updateAudioControls(boolean audioEnabled) {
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
        if (igateOn) {
            // iGate needs audio parsing; keep it visibly and actually locked.
            cbAudioParse.setEnabled(false);
            cbAudioParse.setAlpha(0.4f);
        } else {
            cbAudioParse.setEnabled(receiveEnabled);
            cbAudioParse.setAlpha(1f);
        }
        levelMeter.setEnabled(receiveEnabled);
        if (squelchController != null) {
            squelchController.applyEnabled(receiveEnabled);
        }
        tvLevelLabel.setTextColor(getColor(receiveEnabled ? R.color.ink : R.color.muted));
        cbAudioParse.setTextColor(getColor(receiveEnabled ? R.color.ink : R.color.muted));
        if (!audioEnabled) {
            etPreCarrier.clearFocus();
        }
        updateMicStatus();
    }

    /**
     * Runs a programmatic UI update with the write-back guard raised.
     * try/finally keeps a throwing statement from leaving the guard stuck.
     */
    @Override
    public void withSuppress(Runnable body) {
        boolean previous = suppress;
        suppress = true;
        try {
            body.run();
        } finally {
            suppress = previous;
        }
    }

    @Override
    public boolean isSuppressed() {
        return suppress;
    }

    private void setupSquelchControls() {
        if (levelMeter == null) {
            return;
        }
        levelMeter.setThreshold(Prefs.squelch(p));
        levelMeter.setOnThresholdChangedListener(value -> {
            Prefs.setSquelch(p, value);
            updateSquelchSummary();
        });
        if (btnResetSquelch != null) {
            btnResetSquelch.setOnClickListener(v -> {
                levelMeter.setThreshold(LevelMeterView.DECODE_THRESHOLD);
                Prefs.setSquelch(p, LevelMeterView.DECODE_THRESHOLD);
                updateSquelchSummary();
                Toast.makeText(this, "解析阈值已重置", Toast.LENGTH_SHORT).show();
            });
        }
        updateSquelchSummary();
    }

    private void updateSquelchSummary() {
        if (tvLevelLabel == null || levelMeter == null) {
            return;
        }
        tvLevelLabel.setText("麦克风电平（仅音频接收解析） · 阈值 "
                + Math.round(levelMeter.getThreshold() * 100) + "%");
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

    @Override
    public void startReceiversIfNeeded() {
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

        boolean igateRfTx = igateOn && Prefs.igateRfTx(p);
        boolean networkWanted = cbUseNetwork.isChecked()
                && !Prefs.callsign(p).trim().isEmpty()
                && (!igateOn || igateRfTx || IgateRemoteControl.enabled(p));
        if (!networkWanted) {
            if (networkReceiver != null) {
                stopNetworkReceiver();
            }
            if (tvNetworkStatus != null) {
                if (igateOn) {
                    tvNetworkStatus.setText("iGate 已启用，网络接收已关闭。");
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
                            recordsController.refreshRecords();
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
        String text = "iGate 用于在射频与 APRS-IS 之间转发 APRS 数据。开启音频发送或双向模式会实际发射射频。使用 iGate 功能需遵守无线电发射与业余无线电台管理、个人信息与数据保护及 APRS-IS iGate 规范。";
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
        return "APRS-IS iGate 与射频发射规范（摘要）";
    }

    private String igateTermBody(int index) {
        if (index == 0) {
            return "业余无线电台与 iGate（摘要）\n\n"
                    + "1. 接收型 iGate 不发射射频；开启音频发送、双向 iGate 或其它发射路径时会实际发射，必须遵守无线电发射管理规定。\n"
                    + "2. 发射应持有有效的业余无线电操作证书和电台执照，在许可频段、功率和模式下使用本人呼号，不得造成有害干扰。\n"
                    + "3. 应遵守呼号标识、第三方通信、通信内容和业余业务非商业性等要求；不得冒用他人呼号或发射违法内容。\n"
                    + "4. 接收机、业余电台和网络网关的设置使用也可能受当地无线电管理规定约束；如有疑问，先咨询当地无线电管理机构。\n"
                    + "5. 相关依据包括《中华人民共和国无线电管理条例》《业余无线电台管理办法》等。\n\n"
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
        return "APRS-IS iGate 与射频发射规范（摘要）\n\n"
                + "1. RF→APRS-IS：只转发校验有效、控制字段 0x03、PID 0xF0 的 AX.25 UI 帧；不转发来自 APRS-IS 的分组、第三方 } 包中的 TCPIP/TCPXX、通用查询 ?，以及路径含 TCPIP/TCPXX/NOGATE/RFONLY 的包。不要开启 TNC PASSALL。\n"
                + "2. 路径：接收型只能上传、不能发射，使用 qAO,呼号-10；双向 iGate 使用 qAR,呼号-10。除追加 q 构造和 IGate 呼号外，不修改原始路径。\n"
                + "3. APRS-IS→RF 只能转发消息及伴随位置，且必须同时满足：收信台在预设时间内被本地 RF 听到并在范围内；发信台近期没有被 RF 直接听到；发信台路径不含 TCPXX/NOGATE/RFONLY；收信台近期没有在 APRS-IS 上出现。也可按台长设定的呼号/对象规则转发。\n"
                + "4. 向 RF 转发必须使用第三方格式：\n"
                + "IGATECALL>APRS,GATEPATH:}FROMCALL>TOCALL,TCPIP,IGATECALL*:原始数据\n"
                + "其中 TCPIP,IGATECALL* 是强制的第三方路径；APRS-IS 路径必须在转发前移除。\n"
                + "5. q 构造和 I 构造绝不能出现在 RF 上；除第三方封装包内部外，TCPIP 和 TCPXX 也不能出现在 RF 上。\n"
                + "6. 本应用在 iGate 开启且勾选“允许 APRS-IS 消息转发到 RF”时，只按上述条件转发消息；关闭勾选则只做 RF→APRS-IS 上传。不会把 APRS-IS 普通数据包直接发射。\n"
                + "7. 任何 RF 发射都必须持有有效业余无线电操作证书和电台执照，在许可频段、功率和模式下使用本人呼号，不得造成有害干扰。\n"
                + "8. 应做重复包抑制、同呼号速率限制和服务器政策要求的限速，避免 flooding。\n"
                + "9. 参考 APRS-IS IGate Design / IGate Details、q 构造文档和 APRS Protocol Reference。\n\n"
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
            withSuppress(() -> {
                cbIgate.setChecked(true);
            });
            enableIgateNow();
        });
    }

    private boolean allIgateTermsConfirmed(boolean[] confirmed) {
        return confirmed[0] && confirmed[1] && confirmed[2];
    }

    private SpannableStringBuilder buildIgateGateBody(boolean[] confirmed,
                                                       Runnable refresh) {
        String text = "iGate 用于在射频与 APRS-IS 之间转发 APRS 数据。开启音频发送或双向模式会实际发射射频。使用 iGate 功能需遵守无线电发射与业余无线电台管理、个人信息与数据保护及 APRS-IS iGate 规范。";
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
        builder.append("\n\n开启后将自动修改并锁定：\n"
                + "• SSID → 10\n"
                + "• 图标 → /r 信号塔\n"
                + "• 关闭位置模糊\n"
                + "• 开启网络和音频\n"
                + "• 首页切换为自动位置\n"
                + "• 开启定时信标，使用独立的 iGate 信标间隔且不降频\n"
                + "• APRS-IS→RF 转发默认开启，可在附加信息下方关闭\n"
                + "• 锁定呼号、SSID、图标、使用方式、自动位置和定时开关\n"
                + "关闭 iGate 时恢复开启前的设置快照。\n\n"
                + "建议在电台上开启繁忙禁发（BCLO），避免信道忙时发射。");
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
        showLegalDialog(igateTermTitle(0), igateTermBody(0));
    }

    private void showIgateDataLegalDialog() {
        showLegalDialog(igateTermTitle(1), igateTermBody(1));
    }

    private void showIgateSpecDialog() {
        showLegalDialog(igateTermTitle(2), igateTermBody(2));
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
        withSuppress(() -> {
            Prefs.put(p, Prefs.LON_TEXT, lonDms);
            Prefs.put(p, Prefs.LAT_TEXT, latDms);
            Prefs.putBool(p, Prefs.POS_MANUAL, false);
            etLon.setText(lonDms);
            etLat.setText(latDms);
            if (wantAltitude) {
                String alt = formatAltitude(fix.altitude);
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
        });
        updateHomeBadges();
        updateMessageCount();
        startLiveMotionIfNeeded();
        String cached = fix.cached ? "（最近缓存）" : "";
        StringBuilder msg = new StringBuilder("定位成功").append(cached).append("：")
                .append(lonDms).append("  ").append(latDms);
        if (wantAltitude) {
            if (fix.hasAltitude()) {
                msg.append("，海拔 ")
                        .append(formatAltitude(fix.altitude)).append(" m");
                if (fix.altitudeSource != null) {
                    msg.append("（").append(fix.altitudeSource);
                    if (fix.hasAltitudeSigma()) {
                        msg.append("，").append(fix.altitudeSigmaText()).append(" m");
                    }
                    msg.append("）");
                }
            } else if (!cbOnlineAlt.isChecked()) {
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
                        String alt = formatAltitude(online);
                        Prefs.put(p, Prefs.ALT, alt);
                        withSuppress(() -> {
                            etAlt.setText(alt);
                        });
                        tvStatus.setText(finalMsg + "，在线高程 " + alt + " m（地形高程）\n"
                                + "已按勾选项更新自动字段。");
                        Toast.makeText(MainActivity.this, "在线高程：" + alt + " m",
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
        String text = etAlt.getText().toString().trim();
        // An emptied field means "no manual value", not "manual empty value";
        // otherwise a cleared box would silently pin the badge to manual.
        Prefs.putBool(p, Prefs.ALT_MANUAL, !text.isEmpty());
        Prefs.put(p, Prefs.ALT, text);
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
            Prefs.putBool(p, Prefs.COMPASS_OFFSET_VERSION, true);
        }
        setCompassResetState(value != 0);
    }

    private void normalizeCompassOffsetField() {
        int value = parseCompassOffsetText();
        if (value == Integer.MIN_VALUE) {
            value = 0;
        }
        final int finalValue = value;
        withSuppress(() -> {
            tvCompassOffset.setText(formatCompassOffset(finalValue));
        });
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
        final int finalDisplay = display;
        withSuppress(() -> {
            tvCompassOffset.setText(formatCompassOffset(finalDisplay));
        });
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
                || Prefs.speedManual(p) || Prefs.courseManual(p);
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
        withSuppress(() -> {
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
            if (!etFreq.hasFocus()) {
                etFreq.setText(Prefs.frequency(p));
            }
            if (!etTone.hasFocus()) {
                etTone.setText(Prefs.tone(p));
            }
            cbToneNarrow.setChecked(Prefs.toneNarrow(p));
            cbToneDcs.setChecked(Prefs.toneDcs(p));
            cbToneInvert.setChecked(Prefs.toneInvert(p));
            cbToneInvert.setEnabled(cbToneDcs.isChecked());
            if (!etOffset.hasFocus()) {
                etOffset.setText(Prefs.offset(p));
            }
            if (!etRange.hasFocus()) {
                etRange.setText(Prefs.range(p));
            }
            updateFreqPreview();
        });
        updateHomeBadges();
        refreshCompassOffsetUi();
        updateMessageCount();
        updateFullHeader();
        updateStatusText(Prefs.lastStatus(p));
    }

    private void updateMessageCount() {
        String text = AprsPacket.commentWithFrequency(
                etFreq == null ? "" : etFreq.getText().toString(),
                etTone == null ? "" : etTone.getText().toString(),
                cbToneNarrow != null && cbToneNarrow.isChecked(),
                cbToneDcs != null && cbToneDcs.isChecked(),
                cbToneInvert != null && cbToneInvert.isChecked(),
                etOffset == null ? "" : etOffset.getText().toString(),
                etRange == null ? "" : etRange.getText().toString(),
                etComment.getText().toString());
        int bytes = AprsPacket.utf8Length(text);
        tvMsgCount.setText(bytes + " B");
        tvMsgCount.setTextColor(getColor(bytes > 120 ? R.color.red : R.color.muted));
    }

    /**
     * Shows the AFRS field that will actually be sent, so a typo is visible
     * before it goes out. Empty frequency means "no frequency in the packet".
     */
    private void updateFreqPreview() {
        if (etFreq == null || tvFreqPreview == null) {
            return;
        }
        String rawFreq = etFreq.getText().toString().trim();
        String rawTone = etTone == null ? "" : etTone.getText().toString().trim();
        boolean narrow = cbToneNarrow != null && cbToneNarrow.isChecked();
        boolean dcs = cbToneDcs != null && cbToneDcs.isChecked();
        boolean invert = dcs && cbToneInvert != null && cbToneInvert.isChecked();
        String rawOffset = etOffset == null ? "" : etOffset.getText().toString().trim();
        String rawRange = etRange == null ? "" : etRange.getText().toString().trim();
        if (rawFreq.isEmpty() && rawTone.isEmpty() && rawOffset.isEmpty() && rawRange.isEmpty()) {
            tvFreqPreview.setText("不发频率");
            tvFreqPreview.setTextColor(getColor(R.color.muted));
            return;
        }
        if (rawFreq.isEmpty()) {
            tvFreqPreview.setText("没填频率，亚音、频差和覆盖半径都不会发送");
            tvFreqPreview.setTextColor(getColor(R.color.red));
            return;
        }
        String frequency = AprsPacket.afrsFrequency(rawFreq);
        if (frequency.isEmpty()) {
            tvFreqPreview.setText("频率格式不对");
            tvFreqPreview.setTextColor(getColor(R.color.red));
            return;
        }
        String tone = AprsPacket.afrsToneField(rawTone, narrow, dcs, invert);
        String offset = AprsPacket.afrsOffset(rawOffset);
        String range = AprsPacket.afrsRange(rawRange);
        String field = AprsPacket.afrsField(rawFreq, rawTone, narrow, dcs, invert,
                rawOffset, rawRange);
        String problem = "";
        if (!rawTone.isEmpty() && tone.isEmpty()) {
            problem = dcs ? "，数字亚音应为 1–999" : "，亚音格式不对";
        } else if (!rawOffset.isEmpty() && offset.isEmpty()) {
            problem = "，频差格式不对";
        } else if (!rawRange.isEmpty() && range.isEmpty()) {
            problem = "，覆盖半径格式不对";
        }
        String converted = offset.isEmpty()
                ? "" : "（" + AprsPacket.afrsOffsetMegahertz(rawOffset) + " MHz）";
        String mode = "";
        if (!tone.isEmpty()) {
            if (dcs) {
                mode = invert ? "（数字亚音·反相）" : "（数字亚音）";
            } else if (narrow) {
                mode = "（窄带）";
            }
        }
        String warning = invert && !tone.isEmpty()
                ? "\n反相数字亚音在 AFRS 规范之外，不建议使用" : "";
        tvFreqPreview.setText((problem.isEmpty() ? "将发送：" : "将发送（省略无效项）：")
                + field + converted + mode + problem + warning);
        tvFreqPreview.setTextColor(getColor(problem.isEmpty() ? R.color.green : R.color.red));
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
        // An empty manual field only means "omit this item from the packet".
        // Resetting the flag here would turn the whole motion block back to
        // automatic right before sending, which then triggers a location fix.
        Prefs.put(p, Prefs.DESTINATION,
                AprsPacket.normalizeDestination(etDest.getText().toString()));
        Prefs.put(p, Prefs.PATH, etPath.getText().toString().trim());
        Prefs.putBool(p, Prefs.Q_AUTO, cbQAuto.isChecked());
        Prefs.put(p, Prefs.Q_CONSTRUCT, selectedQConstruct());
        Prefs.putBool(p, Prefs.SEND_ALT, cbSendAlt.isChecked());
        Prefs.putBool(p, Prefs.SEND_MOTION, cbSendMotion.isChecked());
        Prefs.putBool(p, Prefs.ALWAYS_LOCATION, cbAlwaysLocation.isChecked());
        Prefs.put(p, Prefs.COMMENT, etComment.getText().toString());
        Prefs.put(p, Prefs.FREQUENCY, etFreq.getText().toString().trim());
        Prefs.put(p, Prefs.TONE, etTone.getText().toString().trim());
        Prefs.putBool(p, Prefs.TONE_NARROW, cbToneNarrow.isChecked());
        Prefs.putBool(p, Prefs.TONE_DCS, cbToneDcs.isChecked());
        Prefs.putBool(p, Prefs.TONE_INVERT, cbToneInvert.isChecked());
        Prefs.put(p, Prefs.OFFSET, etOffset.getText().toString().trim());
        Prefs.put(p, Prefs.RANGE, etRange.getText().toString().trim());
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

    private void setReduceFieldsEnabled(boolean enabled) {
        etSkipCount.setEnabled(enabled);
        etMoveThreshold.setEnabled(enabled);
        int color = getColor(enabled ? R.color.ink : R.color.muted);
        etSkipCount.setTextColor(color);
        etMoveThreshold.setTextColor(color);
    }

    @Override
    public void setFuzzyFieldsEnabled(boolean enabled) {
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

    private void confirmRestorePath() {
        new AlertDialog.Builder(this)
                .setTitle("恢复默认目标与路径？")
                .setMessage("目标将恢复为 RSMINI，路径恢复为 TCPIP*，q 构造恢复自动。")
                .setNegativeButton("取消", null)
                .setPositiveButton("恢复", (dialog, which) -> {
                    withSuppress(() -> {
                        etDest.setText(Prefs.DEF_DESTINATION);
                        etPath.setText(Prefs.DEF_PATH);
                        cbQAuto.setChecked(true);
                        setQFieldsEnabled(true);
                        Prefs.put(p, Prefs.Q_CONSTRUCT, "qAC");
                        updateQConstructLabel();
                    });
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
        LocationHelper.calibrateKnownAltitude(this, known, new LocationHelper.CalibrationCallback() {
            @Override
            public void onCalibrated(double offsetMeters) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                btnGeoidCalibrate.setEnabled(true);
                btnGeoidCalibrate.setAlpha(1f);
                btnGeoidCalibrate.setText("校准");
                Prefs.put(p, Prefs.GPS_GEOID_KNOWN_ALT, raw);
                tvGeoidCalibrationHelp.setText("已校准，本机高度偏移 "
                        + formatAltitude(offsetMeters) + " m；之后所有自动高度都按这个偏移修正。");
                Toast.makeText(MainActivity.this,
                        "已知点校准完成", Toast.LENGTH_SHORT).show();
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

    @Override
    public void updateGeoidCalibrationAvailability() {
        if (cbAutoGeoid == null || etGeoidCalibration == null
                || btnGeoidCalibrate == null || tvGeoidCalibrationHelp == null) {
            return;
        }
        etGeoidCalibration.setEnabled(true);
        etGeoidCalibration.setAlpha(1f);
        if (cbAutoGeoid.isChecked()) {
            tvGeoidCalibrationHelp.setText(
                    "已启用椭球高换算：自动高度先减 EGM96 geoid 变成海平面高，再叠加下面的已知点校准。");
        } else {
            tvGeoidCalibrationHelp.setText(
                    "输入当前已知海拔（地形图或水准点），把本地偏移存下来；之后所有自动高度都按这个偏移修正。");
        }
        updateGeoidCalibrationButton();
    }

    private void updateGeoidCalibrationButton() {
        if (btnGeoidCalibrate == null || etGeoidCalibration == null) {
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
        LocationHelper.resetAltitudeFilter();
        if (etGeoidCalibration != null) {
            etGeoidCalibration.setText("");
        }
        updateGeoidCalibrationButton();
        if (tvGeoidCalibrationHelp != null) {
            tvGeoidCalibrationHelp.setText(
                    "输入当前已知海拔（地形图或水准点），把本地偏移存下来；之后所有自动高度都按这个偏移修正。");
        }
        Toast.makeText(this, "已取消已知点校准", Toast.LENGTH_SHORT).show();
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
            btnTimerToggle.setBackgroundResource(R.drawable.bg_danger_btn);
            btnTimerToggle.setText("停止定时发送");
            btnTimerToggle.setTextColor(getColor(R.color.white));
            tvTimerSummary.setText("定时发送运行中。通知栏会常驻一条状态通知，点通知里的“停止”可随时结束。");
            tvTimerState.setText("运行中");
            tvTimerState.setTextColor(getColor(R.color.green));
        } else {
            btnTimerToggle.setBackgroundResource(R.drawable.bg_primary_btn);
            btnTimerToggle.setText("开启定时发送");
            btnTimerToggle.setTextColor(getColor(R.color.white));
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
        applyVersionLabel();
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

    @Override
    public void applySsidConstraints() {
        String ssid = Prefs.ssidText(p);
        boolean audioCompatible = AprsPacket.isAudioCompatibleSsid(ssid);
        withSuppress(() -> {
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
        });
    }

    @Override
    public void saveSsidFromField() {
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

    @Override
    public void updateIdentityPreview() {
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
        boolean valid = AprsPacket.isValidSource(callsign, ssid);
        String source = valid ? AprsPacket.source(callsign, ssid) : "呼号-SSID";
        String header = source + ">" + Prefs.DEF_DESTINATION + ",TCPIP*";
        if (valid) {
            tvPathExamples.setText("本机实际发送：" + header
                    + "\n服务器验证登录后自动追加 q 构造（如 qAC,服务器呼号），路径栏不需要手写 q。");
        } else {
            tvPathExamples.setText("填写有效呼号后这里显示实际发送头：" + header
                    + "\n服务器会自动追加 q 构造，路径栏不需要手写 q。");
        }
    }

    @Override
    public void showSsidDialog() {
        new AlertDialog.Builder(this)
                .setTitle("规范 SSID 列表")
                .setMessage(Icons.ssidDialogText())
                .setPositiveButton("关闭", null)
                .show();
    }

    @Override
    public void showPathPresets() {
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
                    withSuppress(() -> {
                        etDest.setText(presets[which][0]);
                        etPath.setText(presets[which][1]);
                        cbQAuto.setChecked(false);
                        setQFieldsEnabled(false);
                        Prefs.put(p, Prefs.Q_CONSTRUCT, presets[which][2]);
                        updateQConstructLabel();
                    });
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

    @Override
    public void updateFullHeader() {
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
                + "普通网络发送（本应用默认）：\n"
                + "  你的呼号-5>RSMINI,TCPIP*\n"
                + "  目标 RSMINI，路径 TCPIP*；服务器验证登录后自动追加 q 构造，例如 qAC,服务器呼号。\n\n"
                + "q 构造不要手填：\n"
                + "· qAC：已验证的普通 TCP 客户端，服务器自动添加\n"
                + "· qAO：只发端口，或接收型 IGate 从 RF 上传\n"
                + "· qAR：双向 IGate 从 RF 上传\n"
                + "这些标记由服务器或 IGate 添加；写进路径栏可能被服务器改写或丢弃。\n\n"
                + "WIDE1-1 等是 RF 中继路径，只用于音频发射；iGate 的 GATEPATH 在 iGate 设置里单独配置。";
        new AlertDialog.Builder(this)
                .setTitle("完整头部示例")
                .setMessage(text)
                .setPositiveButton("关闭", null)
                .show();
    }

    @Override
    public void showIconPicker() {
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

    @Override
    public void testServer() {
        if (testing) {
            return;
        }
        settingsBinder.saveToPrefs();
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

    /**
     * "关闭电池优化" has to reach the OEM screen: the platform request intent is
     * a no-op on ColorOS and friends, where the real switch lives in
     * Settings > Battery > Advanced settings > 耗电异常优化 (or the ROM's
     * equivalent). Try the vendor component, then root (the ROM keeps those
     * activities unexported), then the generic settings pages.
     */
    private void requestIgnoreBatteryOptimizations() {
        if (Build.VERSION.SDK_INT < 23) {
            Toast.makeText(this, "当前系统不需要此设置", Toast.LENGTH_SHORT).show();
            return;
        }
        ComponentName rootTarget = null;
        for (ComponentName cn : PowerPage.candidates()) {
            try {
                getPackageManager().getActivityInfo(cn, 0);
            } catch (PackageManager.NameNotFoundException e) {
                Log.d("AprsMiniBattery", "missing " + cn);
                continue;
            }
            try {
                startActivity(new Intent().setComponent(cn));
                Log.d("AprsMiniBattery", "opened " + cn);
                return;
            } catch (RuntimeException e) {
                Log.d("AprsMiniBattery", "denied " + cn + " " + e.getClass().getSimpleName());
                if (rootTarget == null) {
                    rootTarget = cn;
                }
            }
        }
        boolean rootReady = rootState == RootHelper.State.GRANTED
                || Prefs.getBool(p, Prefs.ROOT_GRANTED, false);
        Log.d("AprsMiniBattery", "rootTarget=" + rootTarget + " rootReady=" + rootReady);
        if (rootTarget != null && rootReady) {
            final ComponentName target = rootTarget;
            Toast.makeText(this, "正在打开系统耗电设置…", Toast.LENGTH_SHORT).show();
            Log.d("AprsMiniBattery", "root start " + target.flattenToString());
            io.execute(() -> RootHelper.startActivityAsRoot(target.flattenToString()));
            return;
        }
        if (launchSetting(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) {
            return;
        }
        if (launchSetting(Settings.ACTION_BATTERY_SAVER_SETTINGS)) {
            return;
        }
        showKeepAliveGuide();
    }

    private boolean launchSetting(String action) {
        try {
            startActivity(new Intent(action));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Vendor power managers (ColorOS in particular) kill foreground services
     * even after the battery-optimization switch, so spell out the three
     * switches that actually matter instead of sending the user to one screen.
     */
    private void showKeepAliveGuide() {
        new AlertDialog.Builder(this)
                .setTitle("后台保活设置")
                .setMessage("定时发送和音频/iGate 都靠前台服务常驻。国产系统会在耗电管理和"
                        + "自启动里再压一层，三处都放开才稳：\n\n"
                        + "1. 电池：设置 → 电池 → 应用耗电管理（OPPO/一加/realme 叫“耗电保护”）"
                        + " → 本应用 → 允许后台活动 / 不限制\n"
                        + "2. 自启动：设置 → 应用管理 → 自启动（ColorOS 也在“权限管理 → 自启动”）"
                        + " → 允许本应用\n"
                        + "3. 最近任务：多任务卡片向下拉，给本应用加锁，免得一键清理带走\n\n"
                        + "改完回来看这里：如果仍显示“受优化”，说明第 1 步没生效。\n"
                        + "App 内已经有看门狗兜底，但这三步不做，系统强行停止后谁都救不回来。")
                .setPositiveButton("去电池设置", (d, w) -> {
                    if (!launchSetting(Settings.ACTION_BATTERY_SAVER_SETTINGS)) {
                        openAppDetails();
                    }
                })
                .setNeutralButton("应用详情", (d, w) -> openAppDetails())
                .setNegativeButton("知道了", null)
                .show();
    }

    // Root is requested only through plain "su" (Magisk). Shizuku is
    // deliberately not supported: the keep-alive needs a real root shell.
    private RootHelper.State rootState = RootHelper.State.UNKNOWN;

    /**
     * Re-checks a grant remembered from a previous launch. A remembered grant
     * means Magisk already allowed this app, so the probe does not pop a prompt.
     */
    private void maybeRestoreRootGrant() {
        if (btnRoot == null || !Prefs.getBool(p, Prefs.ROOT_GRANTED, false)) {
            return;
        }
        io.execute(() -> {
            RootHelper.State state = RootHelper.check();
            main.post(() -> applyRootState(state, false));
        });
    }

    /**
     * Paints the whole button, not just the label: amber when untouched, green
     * once granted, red when denied, grey when the phone has no root.
     */
    private void paintRootButton(RootHelper.State state) {
        if (btnRoot == null) {
            return;
        }
        if (state == RootHelper.State.GRANTED) {
            // Match the other permission buttons exactly.
            btnRoot.setBackgroundResource(R.drawable.bg_light_btn);
            btnRoot.setBackgroundTintList(null);
            btnRoot.setTextColor(getColor(R.color.green));
            btnRoot.setAlpha(1f);
            return;
        }
        int background;
        int foreground;
        switch (state) {
            case DENIED:
                background = getColor(R.color.red);
                foreground = getColor(R.color.white);
                break;
            case NO_ROOT:
                background = Color.parseColor("#D5D7DD");
                foreground = Color.parseColor("#4B4F55");
                break;
            default:
                background = getColor(R.color.amber);
                foreground = getColor(R.color.white);
                break;
        }
        btnRoot.setBackgroundResource(R.drawable.bg_primary_btn);
        btnRoot.setBackgroundTintList(android.content.res.ColorStateList.valueOf(background));
        btnRoot.setTextColor(foreground);
        btnRoot.setAlpha(1f);
    }

    /**
     * Asks Magisk for root. The first call pops the system prompt; a timeout
     * means the phone has no usable root, and the button turns grey.
     */
    private void requestRootPermission() {
        if (btnRoot == null) {
            return;
        }
        btnRoot.setEnabled(false);
        btnRoot.setText("正在请求 root…");
        io.execute(() -> {
            RootHelper.State state = RootHelper.check();
            main.post(() -> applyRootState(state, true));
        });
    }

    private void applyRootState(RootHelper.State state, boolean fromUserAction) {
        if (btnRoot == null) {
            return;
        }
        rootState = state;
        paintRootButton(state);
        switch (state) {
            case GRANTED:
                Prefs.putBool(p, Prefs.ROOT_GRANTED, true);
                btnRoot.setText("root 权限（已授权，后台已放开）");
                btnRoot.setEnabled(true);
                btnRoot.setAlpha(1f);
                io.execute(() -> {
                    boolean ok = RootHelper.applyKeepAlive(this, fromUserAction);
                    // A grant remembered from an older build has no watchdog
                    // yet, so install it on restore as well.
                    RootHelper.installWatchdog(this);
                    if (fromUserAction) {
                        main.post(() -> Toast.makeText(this,
                                ok ? "已用 root 放开后台限制，并安装 root 守护"
                                        : "root 已授权，但放开后台限制失败",
                                Toast.LENGTH_LONG).show());
                    }
                });
                break;
            case DENIED:
                Prefs.putBool(p, Prefs.ROOT_GRANTED, false);
                btnRoot.setText("root 权限已被拒绝");
                // Still clickable: a click re-checks whether the user has
                // granted it in Magisk meanwhile.
                btnRoot.setEnabled(true);
                btnRoot.setAlpha(1f);
                io.execute(RootHelper::stopWatchdog);
                break;
            case NO_ROOT:
            default:
                Prefs.putBool(p, Prefs.ROOT_GRANTED, false);
                btnRoot.setText("本机无 root 权限");
                btnRoot.setEnabled(true);
                btnRoot.setAlpha(1f);
                if (fromUserAction) {
                    Toast.makeText(this, "本机无 root 权限", Toast.LENGTH_SHORT).show();
                }
                break;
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

    /** While denied, poll a few times so a manual grant is noticed. */
    private void requestStoragePermission() {
        if (RecordLogStore.canUseDocuments(this)) {
            Toast.makeText(this, "存储权限已授权", Toast.LENGTH_SHORT).show();
            updateStorageUi();
            return;
        }
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                startActivity(new Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                } catch (Exception ignored) {
                    Toast.makeText(this, "无法打开存储权限设置，请手动到系统设置授权",
                            Toast.LENGTH_LONG).show();
                }
            }
        } else if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},
                    REQ_STORAGE);
        }
    }

    private void updateStorageUi() {
        if (btnStorage == null) {
            return;
        }
        boolean granted = RecordLogStore.canUseDocuments(this);
        btnStorage.setText(granted ? "存储权限（已授权）" : "存储权限");
        btnStorage.setTextColor(getColor(granted ? R.color.green : R.color.ink));
    }

    /** First launch only: explain why Documents access is useful, then ask. */
    private void maybeAskStorageOnce() {
        if (RecordLogStore.canUseDocuments(this)) {
            updateStorageUi();
            return;
        }
        if (Prefs.getBool(p, Prefs.STORAGE_ASKED, false)) {
            updateStorageUi();
            return;
        }
        Prefs.putBool(p, Prefs.STORAGE_ASKED, true);
        new AlertDialog.Builder(this)
                .setTitle("存储权限")
                .setMessage("记录会按 年/月/日 写入 Documents/aprs-mini/log"
                        + "（例如 Documents/aprs-mini/log/2026/12/07.log）。"
                        + "写入系统 Documents 目录需要授予“所有文件访问”权限；"
                        + "不授权时记录暂存在应用自己的目录，功能不受影响。")
                .setPositiveButton("去授权", (d, w) -> requestStoragePermission())
                .setNegativeButton("稍后", null)
                .show();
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
        boolean needSpeed = wantMotion && !Prefs.speedManual(p)
                && Prefs.speedText(p).trim().isEmpty();
        boolean needCourse = wantMotion && !Prefs.courseManual(p)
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
                    withSuppress(() -> {
                        etLon.setText(lon);
                        etLat.setText(lat);
                    });
                    changed = true;
                }
                if (wantAltitude && !Prefs.altManual(p)
                        && Prefs.alt(p).trim().isEmpty() && fix.hasAltitude()
                        && !etAlt.hasFocus()) {
                    String alt = formatAltitude(fix.altitude);
                    Prefs.put(p, Prefs.ALT, alt);
                    withSuppress(() -> {
                        etAlt.setText(alt);
                    });
                    changed = true;
                }
                if (wantMotion && !Prefs.speedManual(p)
                        && Prefs.speedText(p).trim().isEmpty()
                        && fix.hasSpeed() && !etSpeed.hasFocus()) {
                    String speed = formatSpeedKmh(fix.speedMps);
                    Prefs.put(p, Prefs.SPEED_TEXT, speed);
                    withSuppress(() -> {
                        etSpeed.setText(speed);
                    });
                }
                if (wantMotion && !Prefs.courseManual(p)
                        && Prefs.courseText(p).trim().isEmpty()
                        && fix.hasBearing() && !etCourse.hasFocus()) {
                    String course = formatCourse(fix.bearing);
                    Prefs.put(p, Prefs.COURSE_TEXT, course);
                    withSuppress(() -> {
                        etCourse.setText(course);
                    });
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
        filter.addAction(MessageRetryTracker.ACTION_STATE);
            filter.addAction(IgateRemoteControl.ACTION_STATE);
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
        if (pendingMessages != null && pendingMessages.hasPending()) {
            pendingMessages.withdrawToBackground();
        }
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
        refreshRemoteState();
        if (recordsController != null) {
            recordsController.onResume();
        }
        updateStorageUi();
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
        settingsBinder.saveToPrefs();
        super.onPause();
    }

    /** Refills the message fields from a draft left by a withdrawn send. */
    @Override
    protected void onDestroy() {
        if (pendingMessages != null) {
            pendingMessages.withdrawOnExit();
        }
        main.removeCallbacksAndMessages(null);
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
        recordsController.shutdown();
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
