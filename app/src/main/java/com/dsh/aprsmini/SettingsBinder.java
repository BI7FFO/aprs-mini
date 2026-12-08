package com.dsh.aprsmini;

import android.app.Activity;
import android.content.SharedPreferences;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/**
 * Settings page: listener registration plus field loading/saving.
 *
 * <p>Only the page's own wiring lives here. iGate switch logic, compliance
 * dialogs, permission flows and everything owned by other pages stay in the
 * activity and are reached through {@link Host}. Programmatic UI updates that
 * must not write back use the activity's single write-back guard, exposed as
 * {@link Host#isSuppressed()} / {@link Host#withSuppress(Runnable)}.
 */
final class SettingsBinder {

    interface Host {
        boolean isSuppressed();

        void withSuppress(Runnable body);

        void updateFullHeader();

        void updateIdentityPreview();

        void applySsidConstraints();

        void updateAudioControls(boolean audioEnabled);

        void ensureMicPermission(boolean request);

        void persistUsage();

        void startReceiversIfNeeded();

        boolean igateActive();

        void validateAutoReplyInput();

        void setFuzzyFieldsEnabled(boolean enabled);

        void updateGeoidCalibrationAvailability();

        int currentIgateCooldownSeconds();

        void saveSsidFromField();

        void showIconPicker();

        void showPathPresets();

        void showSsidDialog();

        void testServer();
    }

    private final Activity activity;
    private final SharedPreferences p;
    private final Host host;

    private EditText etCallsign;
    private EditText etSsid;
    private TextView btnSaveSsid;
    private TextView btnIcon;
    private TextView tvPathExamples;
    private TextView tvSsidListLink;
    private EditText etServer;
    private EditText etPort;
    private TextView btnTestServer;
    private TextView btnRestoreServer;
    private TextView tvTestStatus;
    private CheckBox cbFuzzy;
    private EditText etFuzzyRadius;
    private CheckBox cbOnlineAlt;
    private CheckBox cbAutoGeoid;
    private CheckBox cbIgate;
    private CheckBox cbIgateRemember;
    private CheckBox cbTimerRemember;
    private EditText etIgateCooldown;
    private EditText etIgateInterval;
    private EditText etIgateComment;
    private CheckBox cbIgateRfTx;
    private EditText etIgateMaxHops;
    private EditText etIgateFilterKm;
    private EditText etIgateGlobalInterval;
    private CheckBox cbIgateWhitelist;
    private CheckBox cbIgateBlacklist;
    private CheckBox cbIgateGatePath;
    private CheckBox cbIgateBeaconAudio;
    private EditText etRemoteTarget;
    private EditText etRemotePause;
    private EditText etRemoteResume;
    private CheckBox cbRemoteEnabled;
    private CheckBox cbMessageDelay;
    private EditText etMessageDelaySeconds;
    private CheckBox cbSendAck;
    private CheckBox cbAutoReply;
    private CheckBox cbMsgNotify;
    private CheckBox cbParseOnlyOwn;
    private EditText etAutoReply;
    private EditText etAutoReplyDelay;
    private CheckBox cbMsgRetry;
    private EditText etMsgRetrySeconds;
    private EditText etMsgRetryAttempts;
    private CheckBox cbUseNetwork;
    private CheckBox cbUseAudio;
    private CheckBox cbAudioParse;
    private CheckBox cbExhaustive;
    private EditText etPreCarrier;

    SettingsBinder(Activity activity, SharedPreferences p, Host host) {
        this.activity = activity;
        this.p = p;
        this.host = host;
        etCallsign = activity.findViewById(R.id.et_callsign);
        etSsid = activity.findViewById(R.id.et_ssid);
        btnSaveSsid = activity.findViewById(R.id.btn_save_ssid);
        btnIcon = activity.findViewById(R.id.btn_icon);
        tvPathExamples = activity.findViewById(R.id.tv_path_examples);
        tvSsidListLink = activity.findViewById(R.id.tv_ssid_list_link);
        etServer = activity.findViewById(R.id.et_server);
        etPort = activity.findViewById(R.id.et_port);
        btnTestServer = activity.findViewById(R.id.btn_test_server);
        btnRestoreServer = activity.findViewById(R.id.btn_restore_server);
        tvTestStatus = activity.findViewById(R.id.tv_test_status);
        cbFuzzy = activity.findViewById(R.id.cb_fuzzy);
        etFuzzyRadius = activity.findViewById(R.id.et_fuzzy_radius);
        cbOnlineAlt = activity.findViewById(R.id.cb_online_alt);
        cbAutoGeoid = activity.findViewById(R.id.cb_auto_geoid);
        cbIgate = activity.findViewById(R.id.cb_igate);
        cbIgateRemember = activity.findViewById(R.id.cb_igate_remember);
        cbTimerRemember = activity.findViewById(R.id.cb_timer_remember);
        etIgateCooldown = activity.findViewById(R.id.et_igate_cooldown);
        etIgateInterval = activity.findViewById(R.id.et_igate_interval);
        etIgateComment = activity.findViewById(R.id.et_igate_comment);
        cbIgateRfTx = activity.findViewById(R.id.cb_igate_rf_tx);
        etIgateMaxHops = activity.findViewById(R.id.et_igate_max_hops);
        etIgateFilterKm = activity.findViewById(R.id.et_igate_filter_km);
        etIgateGlobalInterval = activity.findViewById(R.id.et_igate_global_interval);
        cbIgateWhitelist = activity.findViewById(R.id.cb_igate_whitelist);
        cbIgateBlacklist = activity.findViewById(R.id.cb_igate_blacklist);
        cbIgateGatePath = activity.findViewById(R.id.cb_igate_gate_path);
        cbIgateBeaconAudio = activity.findViewById(R.id.cb_igate_beacon_audio);
        etRemoteTarget = activity.findViewById(R.id.et_remote_target);
        etRemotePause = activity.findViewById(R.id.et_remote_pause);
        etRemoteResume = activity.findViewById(R.id.et_remote_resume);
        cbRemoteEnabled = activity.findViewById(R.id.cb_remote_enabled);
        cbMessageDelay = activity.findViewById(R.id.cb_message_delay);
        etMessageDelaySeconds = activity.findViewById(R.id.et_message_delay_seconds);
        cbSendAck = activity.findViewById(R.id.cb_send_ack);
        cbAutoReply = activity.findViewById(R.id.cb_auto_reply);
        cbMsgNotify = activity.findViewById(R.id.cb_msg_notify);
        cbParseOnlyOwn = activity.findViewById(R.id.cb_parse_only_own);
        etAutoReply = activity.findViewById(R.id.et_auto_reply);
        etAutoReplyDelay = activity.findViewById(R.id.et_auto_reply_delay);
        cbMsgRetry = activity.findViewById(R.id.cb_msg_retry);
        etMsgRetrySeconds = activity.findViewById(R.id.et_msg_retry_seconds);
        etMsgRetryAttempts = activity.findViewById(R.id.et_msg_retry_attempts);
        cbUseNetwork = activity.findViewById(R.id.cb_use_network);
        cbUseAudio = activity.findViewById(R.id.cb_use_audio);
        cbAudioParse = activity.findViewById(R.id.cb_audio_parse);
        cbExhaustive = activity.findViewById(R.id.cb_exhaustive);
        etPreCarrier = activity.findViewById(R.id.et_precarrier);
    }

    /** Registers the settings-page listeners that are pure field read/write. */
    void bind() {
        cbMessageDelay.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!host.isSuppressed()) {
                Prefs.putBool(p, Prefs.MSG_DELAY_ENABLED, isChecked);
                setMessageDelayFieldsEnabled(isChecked);
            }
        });
        etMessageDelaySeconds.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!host.isSuppressed()) {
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
            if (!hasFocus && !host.isSuppressed()) {
                int value = currentMessageDelaySeconds();
                etMessageDelaySeconds.setText(String.valueOf(value));
                Prefs.put(p, Prefs.MSG_DELAY_SECONDS, String.valueOf(value));
            }
        });

        cbSendAck.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!host.isSuppressed()) {
                Prefs.putBool(p, Prefs.SEND_ACK_ENABLED, isChecked);
            }
        });
        cbAutoReply.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!host.isSuppressed()) {
                Prefs.putBool(p, Prefs.AUTO_REPLY_ENABLED, isChecked);
                host.validateAutoReplyInput();
            }
        });
        cbMsgNotify.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!host.isSuppressed()) {
                Prefs.putBool(p, Prefs.MSG_NOTIFY_ENABLED, isChecked);
            }
        });
        cbParseOnlyOwn.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!host.isSuppressed()) {
                Prefs.putBool(p, Prefs.PARSE_ONLY_OWN_MESSAGES, isChecked);
            }
        });
        etAutoReply.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!host.isSuppressed()) {
                    Prefs.put(p, Prefs.AUTO_REPLY_TEXT, s.toString());
                    host.validateAutoReplyInput();
                }
            }
        });
        etAutoReplyDelay.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!host.isSuppressed()) {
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
            if (!hasFocus && !host.isSuppressed()) {
                normalizeAutoReplyDelayField();
            }
        });

        cbMsgRetry.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!host.isSuppressed()) {
                Prefs.putBool(p, Prefs.MSG_RETRY_ENABLED, isChecked);
                setRetryFieldsEnabled(isChecked);
            }
        });
        etMsgRetrySeconds.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (host.isSuppressed()) {
                    return;
                }
                String raw = s.toString().trim();
                if (raw.isEmpty()) {
                    return;
                }
                try {
                    int value = Integer.parseInt(raw);
                    if (value >= 5 && value <= 600) {
                        Prefs.put(p, Prefs.MSG_RETRY_WAIT_SECONDS, String.valueOf(value));
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        });
        etMsgRetrySeconds.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && !host.isSuppressed()) {
                normalizeRetryWaitField();
            }
        });
        etMsgRetryAttempts.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (host.isSuppressed()) {
                    return;
                }
                String raw = s.toString().trim();
                if (raw.isEmpty()) {
                    Prefs.put(p, Prefs.MSG_RETRY_ATTEMPTS, "");
                    return;
                }
                try {
                    int value = Integer.parseInt(raw);
                    if (value >= 1 && value <= 8) {
                        Prefs.put(p, Prefs.MSG_RETRY_ATTEMPTS, String.valueOf(value));
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        });
        etMsgRetryAttempts.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && !host.isSuppressed()) {
                normalizeRetryAttemptsField();
            }
        });
        cbUseNetwork.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (host.isSuppressed()) {
                return;
            }
            if (!AprsPacket.isAudioCompatibleSsid(Prefs.ssidText(p))) {
                if (!isChecked) {
                    host.withSuppress(() -> {
                        cbUseNetwork.setChecked(true);
                    });
                }
                return;
            }
            if (!cbUseNetwork.isChecked() && !cbUseAudio.isChecked()) {
                host.withSuppress(() -> {
                    cbUseAudio.setChecked(true);
                });
                Toast.makeText(activity, "网络和音频至少保留一个，默认音频",
                        Toast.LENGTH_SHORT).show();
            }
            host.updateAudioControls(cbUseAudio.isChecked());
            host.persistUsage();
            host.startReceiversIfNeeded();
        });
        cbUseAudio.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (host.isSuppressed()) {
                return;
            }
            if (isChecked && !AprsPacket.isAudioCompatibleSsid(Prefs.ssidText(p))) {
                host.withSuppress(() -> {
                    cbUseAudio.setChecked(false);
                });
                Toast.makeText(activity, "当前 SSID 仅支持网络方式，不能启用音频",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            if (!cbUseNetwork.isChecked() && !cbUseAudio.isChecked()) {
                host.withSuppress(() -> {
                    cbUseAudio.setChecked(true);
                });
                Toast.makeText(activity, "网络和音频至少保留一个，默认音频",
                        Toast.LENGTH_SHORT).show();
            }
            host.updateAudioControls(cbUseAudio.isChecked());
            if (cbUseAudio.isChecked() && cbAudioParse.isChecked()) {
                host.ensureMicPermission(true);
            }
            host.persistUsage();
            host.startReceiversIfNeeded();
        });
        cbAudioParse.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!host.isSuppressed()) {
                if (!isChecked && host.igateActive()) {
                    host.withSuppress(() -> {
                        cbAudioParse.setChecked(true);
                    });
                    Toast.makeText(activity, "iGate 需要音频解析接收",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                Prefs.putBool(p, Prefs.AUDIO_PARSE, isChecked);
                host.startReceiversIfNeeded();
                if (isChecked && cbUseAudio.isChecked()) {
                    host.ensureMicPermission(true);
                }
            }
        });
        cbExhaustive.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!host.isSuppressed()) {
                Prefs.putBool(p, Prefs.EXHAUSTIVE, isChecked);
            }
        });
        cbIgateRemember.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!host.isSuppressed()) {
                Prefs.putBool(p, Prefs.IGATE_REMEMBER, isChecked);
            }
        });
        cbTimerRemember.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!host.isSuppressed()) {
                Prefs.putBool(p, Prefs.TIMER_REMEMBER, isChecked);
            }
        });
        etPreCarrier.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!host.isSuppressed()) {
                    Prefs.put(p, Prefs.PRE_CARRIER, s.toString().trim());
                }
            }
        });
        etPreCarrier.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && !host.isSuppressed()) {
                normalizePreCarrier();
            }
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
                if (!host.isSuppressed()) {
                    Prefs.put(p, Prefs.CALLSIGN,
                            s.toString().trim().toUpperCase(Locale.US));
                    host.updateIdentityPreview();
                }
            }
        });
        etCallsign.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && !host.isSuppressed()) {
                String value = etCallsign.getText().toString().trim().toUpperCase(Locale.US);
                Prefs.put(p, Prefs.CALLSIGN, value);
                host.updateIdentityPreview();
            }
        });

        btnSaveSsid.setOnClickListener(v -> host.saveSsidFromField());

        btnIcon.setOnClickListener(v -> host.showIconPicker());
        tvPathExamples.setOnClickListener(v -> host.showPathPresets());
        tvSsidListLink.setOnClickListener(v -> host.showSsidDialog());

        etServer.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!host.isSuppressed()) {
                    Prefs.put(p, Prefs.SERVER, s.toString().trim());
                    tvTestStatus.setText("设置已修改，尚未测试。");
                }
            }
        });
        etPort.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!host.isSuppressed()) {
                    Prefs.put(p, Prefs.PORT, s.toString().trim());
                    tvTestStatus.setText("设置已修改，尚未测试。");
                }
            }
        });
        btnTestServer.setOnClickListener(v -> host.testServer());
        btnRestoreServer.setOnClickListener(v -> {
            host.withSuppress(() -> {
                etServer.setText(Prefs.DEF_SERVER);
                etPort.setText(Prefs.DEF_PORT);
            });
            Prefs.put(p, Prefs.SERVER, Prefs.DEF_SERVER);
            Prefs.put(p, Prefs.PORT, Prefs.DEF_PORT);
            tvTestStatus.setText("已恢复默认服务器，尚未测试。");
            Toast.makeText(activity, "已恢复默认服务器", Toast.LENGTH_SHORT).show();
        });

        cbFuzzy.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (host.isSuppressed()) {
                return;
            }
            Prefs.putBool(p, Prefs.FUZZY, isChecked);
            host.setFuzzyFieldsEnabled(isChecked);
        });
        etFuzzyRadius.addTextChangedListener(new SimpleWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                if (!host.isSuppressed()) {
                    Prefs.put(p, Prefs.FUZZY_RADIUS, s.toString().trim());
                }
            }
        });
        etFuzzyRadius.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && !host.isSuppressed()) {
                normalizeFuzzyRadius();
            }
        });
        cbOnlineAlt.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!host.isSuppressed()) {
                Prefs.putBool(p, Prefs.ONLINE_ALT, isChecked);
            }
        });
        cbAutoGeoid.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!host.isSuppressed()) {
                Prefs.putBool(p, Prefs.GPS_ELLIPSOID, isChecked);
                LocationHelper.resetAltitudeFilter();
                host.updateGeoidCalibrationAvailability();
            }
        });
    }

    /** Loads the settings page fields from preferences. */
    void loadFromPrefs() {
        boolean useNetwork = Prefs.useNetwork(p);
        boolean useAudio = Prefs.useAudio(p);
        if (!useNetwork && !useAudio) {
            useAudio = true;
        }
        cbUseNetwork.setChecked(useNetwork);
        cbUseAudio.setChecked(useAudio);
        cbAudioParse.setChecked(Prefs.audioParse(p));
        cbExhaustive.setChecked(Prefs.exhaustive(p));
        etPreCarrier.setText(Prefs.preCarrier(p));
        host.updateAudioControls(useAudio);
        etCallsign.setText(Prefs.callsign(p));
        etSsid.setText(Prefs.ssidText(p));
        host.applySsidConstraints();
        cbMessageDelay.setChecked(Prefs.msgDelayEnabled(p));
        etMessageDelaySeconds.setText(String.valueOf(Prefs.msgDelaySeconds(p)));
        cbMsgRetry.setChecked(Prefs.msgRetryEnabled(p));
        etMsgRetrySeconds.setText(String.valueOf(Prefs.msgRetryWaitSeconds(p)));
        String attemptsRaw = p.getString(Prefs.MSG_RETRY_ATTEMPTS, "");
        etMsgRetryAttempts.setText(attemptsRaw == null ? "" : attemptsRaw.trim());
        setRetryFieldsEnabled(Prefs.msgRetryEnabled(p));
        setMessageDelayFieldsEnabled(cbMessageDelay.isChecked());
        cbSendAck.setChecked(Prefs.sendAckEnabled(p));
        cbAutoReply.setChecked(Prefs.autoReplyEnabled(p));
        cbMsgNotify.setChecked(Prefs.msgNotifyEnabled(p));
        cbParseOnlyOwn.setChecked(Prefs.parseOnlyOwnMessagesEnabled(p));
        cbIgate.setChecked(Prefs.igateEnabled(p));
        cbIgateRemember.setChecked(Prefs.igateRemember(p));
        cbTimerRemember.setChecked(Prefs.timerRemember(p));
        etIgateCooldown.setText(String.valueOf(Prefs.igateCooldownSeconds(p)));
        etIgateInterval.setText(Prefs.igateInterval(p));
        etIgateComment.setText(Prefs.igateComment(p));
        cbIgateRfTx.setChecked(Prefs.igateRfTx(p));
        etIgateMaxHops.setText(Prefs.igateMaxHops(p));
        etIgateFilterKm.setText(Prefs.igateFilterKm(p));
        etIgateGlobalInterval.setText(Prefs.igateGlobalInterval(p));
        cbIgateWhitelist.setChecked(Prefs.igateWhitelist(p));
        cbIgateBlacklist.setChecked(Prefs.igateBlacklist(p));
        cbIgateGatePath.setChecked(Prefs.igateGatePath(p));
        cbIgateBeaconAudio.setChecked(Prefs.igateBeaconAudio(p));
        etRemoteTarget.setText(Prefs.remoteTarget(p));
        etRemotePause.setText(Prefs.remotePauseCode(p));
        etRemoteResume.setText(Prefs.remoteResumeCode(p));
        cbRemoteEnabled.setChecked(Prefs.remoteEnabled(p));
        if (cbIgateWhitelist.isChecked() && cbIgateBlacklist.isChecked()) {
            cbIgateBlacklist.setChecked(false);
        }
        etAutoReply.setText(Prefs.autoReplyText(p));
        etAutoReplyDelay.setText(String.valueOf(Prefs.autoReplyDelaySeconds(p)));
        btnIcon.setText(Icons.label(Prefs.icon(p)) + "   ▾");
        etServer.setText(Prefs.server(p));
        etPort.setText(Prefs.port(p));
        cbFuzzy.setChecked(Prefs.fuzzy(p));
        etFuzzyRadius.setText(Prefs.fuzzyRadius(p));
        cbOnlineAlt.setChecked(Prefs.onlineAltitude(p));
        cbAutoGeoid.setChecked(Prefs.gpsEllipsoid(p));
    }

    /** Persists the settings page fields. */
    void saveToPrefs() {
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
        Prefs.putBool(p, Prefs.EXHAUSTIVE, cbExhaustive.isChecked());
        Prefs.putBool(p, Prefs.MSG_DELAY_ENABLED, cbMessageDelay.isChecked());
        int delay = currentMessageDelaySeconds();
        Prefs.put(p, Prefs.MSG_DELAY_SECONDS, String.valueOf(delay));
        Prefs.putBool(p, Prefs.SEND_ACK_ENABLED, cbSendAck.isChecked());
        Prefs.putBool(p, Prefs.AUTO_REPLY_ENABLED, cbAutoReply.isChecked());
        Prefs.putBool(p, Prefs.MSG_NOTIFY_ENABLED, cbMsgNotify.isChecked());
        Prefs.putBool(p, Prefs.PARSE_ONLY_OWN_MESSAGES, cbParseOnlyOwn.isChecked());
        Prefs.putBool(p, Prefs.IGATE_ENABLED, cbIgate.isChecked());
        Prefs.putBool(p, Prefs.IGATE_REMEMBER, cbIgateRemember.isChecked());
        Prefs.putBool(p, Prefs.TIMER_REMEMBER, cbTimerRemember.isChecked());
        Prefs.put(p, Prefs.IGATE_COOLDOWN_SECONDS,
                String.valueOf(host.currentIgateCooldownSeconds()));
        Prefs.put(p, Prefs.IGATE_INTERVAL,
                etIgateInterval.getText().toString().trim());
        Prefs.put(p, Prefs.IGATE_COMMENT, etIgateComment.getText().toString());
        Prefs.putBool(p, Prefs.IGATE_RF_TX, cbIgateRfTx.isChecked());
        Prefs.put(p, Prefs.IGATE_MAX_HOPS, etIgateMaxHops.getText().toString().trim());
        Prefs.put(p, Prefs.IGATE_FILTER_KM, etIgateFilterKm.getText().toString().trim());
        Prefs.put(p, Prefs.IGATE_GLOBAL_INTERVAL,
                etIgateGlobalInterval.getText().toString().trim());
        Prefs.putBool(p, Prefs.IGATE_WHITELIST, cbIgateWhitelist.isChecked());
        Prefs.putBool(p, Prefs.IGATE_BLACKLIST, cbIgateBlacklist.isChecked());
        Prefs.putBool(p, Prefs.IGATE_GATE_PATH, cbIgateGatePath.isChecked());
        Prefs.putBool(p, Prefs.IGATE_BEACON_AUDIO, cbIgateBeaconAudio.isChecked());
        Prefs.put(p, Prefs.REMOTE_TARGET,
                etRemoteTarget.getText().toString().trim().toUpperCase(Locale.US));
        Prefs.put(p, Prefs.REMOTE_PAUSE_CODE, etRemotePause.getText().toString().trim());
        Prefs.put(p, Prefs.REMOTE_RESUME_CODE, etRemoteResume.getText().toString().trim());
        Prefs.putBool(p, Prefs.REMOTE_ENABLED, cbRemoteEnabled.isChecked());
        Prefs.put(p, Prefs.AUTO_REPLY_TEXT, etAutoReply.getText().toString());
        Prefs.put(p, Prefs.AUTO_REPLY_DELAY_SECONDS,
                String.valueOf(currentAutoReplyDelaySeconds()));
        host.persistUsage();
        Prefs.put(p, Prefs.PRE_CARRIER, etPreCarrier.getText().toString().trim());
    }

    /** Reads the delay field, falling back to the stored value when invalid. */
    int currentMessageDelaySeconds() {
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
        host.withSuppress(() -> {
            etAutoReplyDelay.setText(String.valueOf(value));
        });
        Prefs.put(p, Prefs.AUTO_REPLY_DELAY_SECONDS, String.valueOf(value));
    }

    private void normalizeRetryAttemptsField() {
        String raw = etMsgRetryAttempts.getText().toString().trim();
        if (raw.isEmpty()) {
            Prefs.put(p, Prefs.MSG_RETRY_ATTEMPTS, "");
            return;
        }
        int value = Prefs.msgRetryAttempts(p);
        Prefs.put(p, Prefs.MSG_RETRY_ATTEMPTS, String.valueOf(value));
        if (!String.valueOf(value).equals(raw)) {
            host.withSuppress(() -> etMsgRetryAttempts.setText(
                    String.valueOf(Prefs.msgRetryAttempts(p))));
        }
    }

    private void setRetryFieldsEnabled(boolean enabled) {
        if (etMsgRetrySeconds == null) {
            return;
        }
        etMsgRetrySeconds.setEnabled(enabled);
        etMsgRetrySeconds.setAlpha(enabled ? 1f : 0.4f);
        if (etMsgRetryAttempts != null) {
            etMsgRetryAttempts.setEnabled(enabled);
            etMsgRetryAttempts.setAlpha(enabled ? 1f : 0.4f);
        }
    }

    private void normalizeRetryWaitField() {
        int value = Prefs.msgRetryWaitSeconds(p);
        String current = etMsgRetrySeconds.getText().toString().trim();
        if (!String.valueOf(value).equals(current)) {
            host.withSuppress(() -> etMsgRetrySeconds.setText(
                    String.valueOf(Prefs.msgRetryWaitSeconds(p))));
        }
        Prefs.put(p, Prefs.MSG_RETRY_WAIT_SECONDS, String.valueOf(value));
    }

    private void setMessageDelayFieldsEnabled(boolean enabled) {
        etMessageDelaySeconds.setEnabled(enabled);
        etMessageDelaySeconds.setAlpha(enabled ? 1f : 0.4f);
        etMessageDelaySeconds.setTextColor(activity.getColor(
                enabled ? R.color.ink : R.color.muted));
    }

    private void normalizePreCarrier() {
        int value;
        try {
            value = Integer.parseInt(etPreCarrier.getText().toString().trim());
        } catch (NumberFormatException e) {
            value = 300;
        }
        final int finalValue = Math.max(0, Math.min(900, value));
        host.withSuppress(() -> {
            etPreCarrier.setText(String.valueOf(finalValue));
        });
        Prefs.put(p, Prefs.PRE_CARRIER, String.valueOf(finalValue));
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
        final int finalValue = value;
        host.withSuppress(() -> {
            etFuzzyRadius.setText(String.valueOf(finalValue));
        });
        Prefs.put(p, Prefs.FUZZY_RADIUS, String.valueOf(finalValue));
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
