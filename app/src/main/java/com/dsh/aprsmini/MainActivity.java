package com.dsh.aprsmini;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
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

public class MainActivity extends Activity {

    private static final int PAGE_HOME = 0;
    private static final int PAGE_TIMER = 1;
    private static final int PAGE_RECORDS = 2;
    private static final int PAGE_SETTINGS = 3;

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

    private int currentPage = PAGE_HOME;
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
    private View pageRecords;
    private View pageSettings;
    private TextView navHome;
    private TextView navTimer;
    private TextView navRecords;
    private TextView navSettings;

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
    private LinearLayout recordsContainer;
    private TextView btnClearRecords;
    private NetworkReceiver networkReceiver;
    private String lastNetworkSignature = "";
    private boolean audioServiceRunning;
    private CheckBox cbFuzzy;
    private EditText etFuzzyRadius;
    private CheckBox cbOnlineAlt;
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
        setupSettingsListeners();
        refreshAllUi();
        showPage(PAGE_HOME);
        getWindow().getDecorView().postDelayed(this::maybeAskInitialLocation, 500L);
    }

    private void bindViews() {
        pageHome = findViewById(R.id.page_home);
        pageTimer = findViewById(R.id.page_timer);
        pageRecords = findViewById(R.id.page_records);
        pageSettings = findViewById(R.id.page_settings);
        navHome = findViewById(R.id.btn_nav_home);
        navTimer = findViewById(R.id.btn_nav_timer);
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
        btnClearRecords = findViewById(R.id.btn_clear_records);
        cbFuzzy = findViewById(R.id.cb_fuzzy);
        etFuzzyRadius = findViewById(R.id.et_fuzzy_radius);
        cbOnlineAlt = findViewById(R.id.cb_online_alt);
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
        btnIcon.setText(Icons.label(Prefs.icon(p)) + "   ▾");
        etServer.setText(Prefs.server(p));
        etPort.setText(Prefs.port(p));
        cbFuzzy.setChecked(Prefs.fuzzy(p));
        etFuzzyRadius.setText(Prefs.fuzzyRadius(p));
        cbOnlineAlt.setChecked(Prefs.onlineAltitude(p));
        setReduceFieldsEnabled(cbReduce.isChecked());
        setFuzzyFieldsEnabled(cbFuzzy.isChecked());
        suppress = false;
    }

    private void setupNavigation() {
        navHome.setOnClickListener(v -> showPage(PAGE_HOME));
        navTimer.setOnClickListener(v -> showPage(PAGE_TIMER));
        navRecords.setOnClickListener(v -> showPage(PAGE_RECORDS));
        navSettings.setOnClickListener(v -> showPage(PAGE_SETTINGS));
    }

    private void showPage(int page) {
        currentPage = page;
        pageHome.setVisibility(page == PAGE_HOME ? View.VISIBLE : View.GONE);
        pageTimer.setVisibility(page == PAGE_TIMER ? View.VISIBLE : View.GONE);
        pageRecords.setVisibility(page == PAGE_RECORDS ? View.VISIBLE : View.GONE);
        pageSettings.setVisibility(page == PAGE_SETTINGS ? View.VISIBLE : View.GONE);
        styleNav(navHome, page == PAGE_HOME);
        styleNav(navTimer, page == PAGE_TIMER);
        styleNav(navRecords, page == PAGE_RECORDS);
        styleNav(navSettings, page == PAGE_SETTINGS);
        hideKeyboard();
        if (page == PAGE_HOME) {
            refreshHomeFromPrefs();
        } else if (page == PAGE_TIMER) {
            refreshTimerUi();
        } else if (page == PAGE_RECORDS) {
            refreshRecords();
        } else {
            updateIdentityPreview();
            refreshPermissionStatus();
        }
        startLiveMotionIfNeeded();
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
            startLiveMotionIfNeeded();
        } else {
            saveAltitudeText();
            Prefs.put(p, Prefs.SPEED_TEXT, etSpeed.getText().toString().trim());
            Prefs.put(p, Prefs.COURSE_TEXT, etCourse.getText().toString().trim());
            updateHomeBadges();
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
            return;
        }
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
                            String alt = fix.altitudeText();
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

    private void setupSettingsListeners() {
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
                Prefs.putBool(p, Prefs.AUDIO_PARSE, isChecked);
                startReceiversIfNeeded();
                if (isChecked && cbUseAudio.isChecked()) {
                    ensureMicPermission(true);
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
        btnClearRecords.setOnClickListener(v -> {
            RecordStore.clear(this);
            refreshRecords();
            Toast.makeText(this, "收信记录已清空", Toast.LENGTH_SHORT).show();
        });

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
        float alpha = audioEnabled ? 1f : 0.38f;
        audioPrecarrierBlock.setAlpha(alpha);
        audioParseBlock.setAlpha(alpha);
        etPreCarrier.setEnabled(audioEnabled);
        etPreCarrier.setFocusable(audioEnabled);
        etPreCarrier.setClickable(audioEnabled);
        cbAudioParse.setEnabled(audioEnabled);
        levelMeter.setEnabled(audioEnabled);
        tvLevelLabel.setTextColor(getColor(audioEnabled ? R.color.ink : R.color.muted));
        cbAudioParse.setTextColor(getColor(audioEnabled ? R.color.ink : R.color.muted));
        if (!audioEnabled) {
            etPreCarrier.clearFocus();
        }
        updateMicStatus();
    }

    private void updateMicStatus() {
        if (tvMicStatus == null) {
            return;
        }
        if (!cbUseAudio.isChecked()) {
            tvMicStatus.setText("音频接收未启用；勾选音频后才会请求麦克风权限。");
            return;
        }
        if (!cbAudioParse.isChecked()) {
            tvMicStatus.setText("音频解析已关闭，麦克风未占用；音频发送仍可用。");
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
        if (!cbUseAudio.isChecked() || !cbAudioParse.isChecked()) {
            stopAudioService();
        } else if (Build.VERSION.SDK_INT < 23
                || checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            startAudioService();
        } else {
            stopAudioService();
        }

        boolean networkWanted = cbUseNetwork.isChecked()
                && !Prefs.callsign(p).trim().isEmpty();
        if (!networkWanted) {
            if (networkReceiver != null) {
                stopNetworkReceiver();
            }
            if (tvNetworkStatus != null) {
                tvNetworkStatus.setText(cbUseNetwork.isChecked()
                        ? "网络接收等待呼号。" : "网络接收未启用。");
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

    private void refreshRecords() {
        if (recordsContainer == null) {
            return;
        }
        recordsContainer.removeAllViews();
        java.util.List<RecordEntry> list = RecordStore.load(this);
        if (list.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("暂无记录。音频收到并解析成功的 APRS 信号，或网络收到发给本机呼号-SSID 的定向消息，会显示在这里。");
            empty.setTextColor(getColor(R.color.muted));
            empty.setTextSize(12);
            empty.setPadding(0, dp(8), 0, dp(8));
            recordsContainer.addView(empty);
            return;
        }
        SimpleDateFormat fmt = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA);
        for (RecordEntry entry : list) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackgroundResource(R.drawable.bg_status);
            row.setPadding(dp(10), dp(8), dp(10), dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(7);
            row.setLayoutParams(lp);

            TextView title = new TextView(this);
            title.setText(entry.transport + " · " + entry.type + " · "
                    + fmt.format(new Date(entry.time)));
            title.setTextColor(getColor(R.color.green));
            title.setTextSize(12);
            title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            row.addView(title);

            TextView info = new TextView(this);
            StringBuilder text = new StringBuilder();
            text.append("发信：").append(entry.from);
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
            info.setText(text.toString());
            info.setTextColor(getColor(R.color.ink));
            info.setTextSize(11);
            info.setTypeface(android.graphics.Typeface.MONOSPACE);
            info.setTextIsSelectable(true);
            info.setPadding(0, dp(3), 0, 0);
            row.addView(info);
            recordsContainer.addView(row);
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
            Prefs.put(p, Prefs.ALT, fix.altitudeText());
            Prefs.putBool(p, Prefs.ALT_MANUAL, false);
            etAlt.setText(fix.altitudeText());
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
                msg.append("，海拔 ").append(fix.altitudeText()).append(" m");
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
                        String alt = formatAltitude(online);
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
                    String alt = fix.altitudeText();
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
        LocationHelper.stopLive();
        saveHomeFields();
        saveTimerFields();
        saveSettingsFields();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        stopNetworkReceiver();
        LocationHelper.stopLive();
        if (receiverRegistered) {
            unregisterReceiver(resultReceiver);
            receiverRegistered = false;
        }
        io.shutdownNow();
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
