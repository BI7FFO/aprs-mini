package com.dsh.aprsmini;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

/** Reads the system compass (rotation vector, falling back to orientation). */
final class CompassHelper {

    private static final long MAX_HEADING_AGE_MS = 5000L;
    private static SensorManager manager;
    private static Sensor sensor;
    private static SensorEventListener listener;
    private static volatile double heading = Double.NaN;
    private static volatile long updatedAt;
    private static volatile int accuracy = -1;

    private CompassHelper() {
    }

    static synchronized void start(Context context) {
        if (listener != null) {
            return;
        }
        SensorManager sm = (SensorManager) context.getApplicationContext()
                .getSystemService(Context.SENSOR_SERVICE);
        if (sm == null) {
            return;
        }
        Sensor s = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        if (s == null) {
            s = sm.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR);
        }
        if (s == null) {
            s = sm.getDefaultSensor(Sensor.TYPE_ORIENTATION);
        }
        if (s == null) {
            return;
        }
        SensorEventListener l = new SensorEventListener() {
            @Override
            public void onSensorChanged(SensorEvent event) {
                double raw = Double.NaN;
                if (event.sensor.getType() == Sensor.TYPE_ORIENTATION) {
                    if (event.values.length > 0) {
                        raw = event.values[0];
                    }
                } else if (event.values.length >= 3) {
                    float[] rotation = new float[9];
                    float[] orientation = new float[3];
                    SensorManager.getRotationMatrixFromVector(rotation, event.values);
                    SensorManager.getOrientation(rotation, orientation);
                    raw = Math.toDegrees(orientation[0]);
                }
                accuracy = event.accuracy;
                if (!HeadingMath.isValid(raw)) {
                    return;
                }
                raw = HeadingMath.normalize(raw);
                double previous = heading;
                if (HeadingMath.isValid(previous)
                        && System.currentTimeMillis() - updatedAt < 1500L) {
                    heading = HeadingMath.circularLowPass(previous, raw, 0.25);
                } else {
                    heading = raw;
                }
                updatedAt = System.currentTimeMillis();
            }

            @Override
            public void onAccuracyChanged(Sensor sensor, int sensorAccuracy) {
                accuracy = sensorAccuracy;
            }
        };
        try {
            if (sm.registerListener(l, s, SensorManager.SENSOR_DELAY_UI)) {
                manager = sm;
                sensor = s;
                listener = l;
                heading = Double.NaN;
                updatedAt = 0L;
                accuracy = -1;
            }
        } catch (RuntimeException ignored) {
            manager = null;
            sensor = null;
            listener = null;
        }
    }

    static synchronized void stop() {
        if (manager != null && listener != null) {
            try {
                manager.unregisterListener(listener);
            } catch (RuntimeException ignored) {
            }
        }
        manager = null;
        sensor = null;
        listener = null;
        heading = Double.NaN;
        updatedAt = 0L;
        accuracy = -1;
    }

    static double heading() {
        if (updatedAt <= 0L
                || System.currentTimeMillis() - updatedAt > MAX_HEADING_AGE_MS) {
            return Double.NaN;
        }
        return heading;
    }

    /** SensorManager accuracy, or -1 when the platform did not report it. */
    static int accuracy() {
        return accuracy;
    }
}
