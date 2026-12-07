package com.dsh.aprsmini;

import android.app.Activity;
import android.content.SharedPreferences;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Owns the microphone level meter's decode threshold ("解析" marker).
 *
 * <p>The meter lets the user drag the threshold; this class keeps the value in
 * {@link Prefs}, mirrors it into the header label and handles the reset link.
 * Kept out of the activity because it is pure view wiring plus one preference.
 */
final class SquelchController {

    private final Activity activity;
    private final LevelMeterView meter;
    private final TextView summary;
    private final TextView reset;
    private final SharedPreferences prefs;

    SquelchController(Activity activity, LevelMeterView meter, TextView summary,
                      TextView reset, SharedPreferences prefs) {
        this.activity = activity;
        this.meter = meter;
        this.summary = summary;
        this.reset = reset;
        this.prefs = prefs;
    }

    void bind() {
        if (meter == null) {
            return;
        }
        meter.setThreshold(Prefs.squelch(prefs));
        meter.setOnThresholdChangedListener(value -> {
            Prefs.setSquelch(prefs, value);
            refreshSummary();
        });
        if (reset != null) {
            reset.setOnClickListener(v -> {
                meter.setThreshold(LevelMeterView.DECODE_THRESHOLD);
                Prefs.setSquelch(prefs, LevelMeterView.DECODE_THRESHOLD);
                refreshSummary();
                Toast.makeText(activity, "解析阈值已重置", Toast.LENGTH_SHORT).show();
            });
        }
        refreshSummary();
    }

    void applyEnabled(boolean enabled) {
        if (reset != null) {
            reset.setEnabled(enabled);
            reset.setAlpha(enabled ? 1f : 0.38f);
        }
    }

    void refreshSummary() {
        if (summary == null || meter == null) {
            return;
        }
        summary.setText("麦克风电平（仅音频接收解析） · 阈值 "
                + Math.round(meter.getThreshold() * 100) + "%");
    }
}
