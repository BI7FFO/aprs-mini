package com.dsh.aprsmini;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/** Horizontal microphone level meter: neutral track, live fill, peak marker. */
public class LevelMeterView extends View {

    /** Default decode threshold, also the "reset" target. */
    public static final float DECODE_THRESHOLD = 0.15f;
    public static final float CLIP_THRESHOLD = 0.85f;
    /** Lowest threshold the user can drag to. */
    public static final float MIN_THRESHOLD = 0.03f;

    public interface OnThresholdChangedListener {
        void onThresholdChanged(float threshold);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private float level = 0f;
    private float peak = 0f;
    private float threshold = DECODE_THRESHOLD;
    private boolean dragging;
    private float downX;
    private OnThresholdChangedListener thresholdListener;

    public LevelMeterView(Context context) {
        this(context, null);
    }

    public LevelMeterView(Context context, AttributeSet attrs) {
        super(context, attrs);
        textPaint.setColor(0xFF6B7280);
        textPaint.setTextSize(dp(9));
        textPaint.setTypeface(android.graphics.Typeface.MONOSPACE);
        setClickable(true);
    }

    public static float clampThreshold(float value) {
        if (Float.isNaN(value)) {
            return DECODE_THRESHOLD;
        }
        // The red "clip" zone is not a usable threshold, so dragging stops there.
        return Math.max(MIN_THRESHOLD, Math.min(CLIP_THRESHOLD, value));
    }

    public void setOnThresholdChangedListener(OnThresholdChangedListener listener) {
        this.thresholdListener = listener;
    }

    public float getThreshold() {
        return threshold;
    }

    public void setThreshold(float value) {
        float next = clampThreshold(value);
        if (Math.abs(next - threshold) > 0.0005f) {
            threshold = next;
            invalidate();
        }
    }

    public void setLevel(float value) {
        float next = Math.max(0f, Math.min(1f, value));
        float nextPeak = Math.max(next, peak - 0.015f);
        if (Math.abs(next - level) > 0.003f || Math.abs(nextPeak - peak) > 0.003f) {
            level = next;
            peak = nextPeak;
            invalidate();
        }
    }

    public float getLevel() {
        return level;
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private float trackLeft() {
        return dp(2);
    }

    private float trackRight() {
        return getWidth() - dp(2);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) {
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = false;
                downX = event.getX();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging) {
                    // A plain tap must not move the threshold: require a drag.
                    if (Math.abs(event.getX() - downX) < dp(6)) {
                        return true;
                    }
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                updateThresholdFromX(event.getX());
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    dragging = false;
                    getParent().requestDisallowInterceptTouchEvent(false);
                    if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                        performClick();
                    }
                }
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private void updateThresholdFromX(float x) {
        float left = trackLeft();
        float right = trackRight();
        if (right <= left) {
            return;
        }
        float fraction = (x - left) / (right - left);
        setThreshold(fraction);
        if (thresholdListener != null) {
            thresholdListener.onThresholdChanged(threshold);
        }
    }

    private void drawLabel(Canvas canvas, String text, float preferredX,
                           float left, float right) {
        float width = textPaint.measureText(text);
        float x = Math.max(left, Math.min(preferredX, right - width));
        canvas.drawText(text, x, dp(10), textPaint);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float left = dp(2);
        float right = getWidth() - dp(2);
        float top = dp(14);
        float bottom = getHeight() - dp(4);
        if (right <= left || bottom <= top) {
            return;
        }
        float width = right - left;

        // Neutral rounded track.
        float radius = dp(4);
        RectF track = new RectF(left, top, right, bottom);
        Path trackPath = new Path();
        trackPath.addRoundRect(track, radius, radius, Path.Direction.CW);
        rect.set(track);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFE4E7EB);
        canvas.drawRoundRect(rect, radius, radius, paint);

        float stripTop = bottom - dp(2);
        float decodeX = left + width * threshold;
        float clipX = left + width * CLIP_THRESHOLD;

        // Everything inside the frame is clipped to the same rounded track.
        canvas.save();
        canvas.clipPath(trackPath);

        // Live fill: yellow below decode, green until clip, red above clip.
        float levelX = left + width * level;
        int fillColor = level < threshold ? 0xFFE0B93E
                : level > CLIP_THRESHOLD ? 0xFFD64545 : 0xFF2E9E5B;
        paint.setColor(fillColor);
        rect.set(left, top, Math.max(left + dp(2), levelX), bottom);
        canvas.drawRoundRect(rect, radius, radius, paint);

        // Thin zone strip at the bottom; clipped to the rounded frame.
        paint.setColor(0x99E0B93E);
        canvas.drawRect(left, stripTop, decodeX, bottom, paint);
        paint.setColor(0x992E9E5B);
        canvas.drawRect(decodeX, stripTop, clipX, bottom, paint);
        paint.setColor(0x99D64545);
        canvas.drawRect(clipX, stripTop, right, bottom, paint);

        // Peak hold marker, clipped inside the rounded frame.
        if (peak > 0.01f) {
            float peakX = left + width * peak;
            paint.setColor(0xFF374151);
            canvas.drawRect(peakX - dp(0.8f), top, peakX + dp(0.8f), stripTop, paint);
        }
        canvas.restore();

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1));
        paint.setColor(0xFF8A8F98);
        canvas.drawRoundRect(track, radius, radius, paint);

        // Clip ("爆表") line.
        paint.setColor(0xFFB04A4A);
        canvas.drawLine(clipX, top, clipX, bottom, paint);

        // Draggable decode threshold: blue line plus a small grip at the top.
        paint.setColor(0xFF1565C0);
        paint.setStrokeWidth(dp(dragging ? 2.5f : 1.8f));
        canvas.drawLine(decodeX, top - dp(4), decodeX, bottom, paint);
        Path grip = new Path();
        float gripY = top - dp(5);
        grip.moveTo(decodeX - dp(4), gripY);
        grip.lineTo(decodeX + dp(4), gripY);
        grip.lineTo(decodeX, gripY + dp(4));
        grip.close();
        paint.setStyle(Paint.Style.FILL);
        canvas.drawPath(grip, paint);

        textPaint.setColor(0xFF6B7280);
        drawLabel(canvas, "解析", decodeX + dp(2), left, right);
        drawLabel(canvas, "爆表", right - textPaint.measureText("爆表") - dp(2),
                left, right);
    }
}
