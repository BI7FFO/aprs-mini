package com.dsh.aprsmini;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.GpsStatus;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * One-shot location acquisition. There is deliberately no long-lived location
 * listener: the app asks for a fix only when the user relocates or a beacon is
 * about to be built.
 */
public final class LocationHelper {

    public static final long DEFAULT_TIMEOUT_MS = 16000L;
    private static final long NETWORK_FALLBACK_MS = 7000L;
    private static final long FRESH_ACCEPT_MS = 120000L;
    private static final long TIMEOUT_CACHE_MS = 120000L;

    private LocationHelper() {
    }

    public static final class Fix {
        public final double lat;
        public final double lon;
        public final double altitude;
        public final String altitudeSource;
        /** One-sigma vertical uncertainty of {@link #altitude}, NaN when unknown. */
        public final double altitudeSigma;
        public final double speedMps;
        public final double bearing;
        public final double accuracy;
        public final long time;
        public final String provider;
        public final boolean cached;

        Fix(double lat, double lon, double altitude, String altitudeSource,
            double altitudeSigma, double speedMps, double bearing, double accuracy,
            long time, String provider, boolean cached) {
            this.lat = lat;
            this.lon = lon;
            this.altitude = altitude;
            this.altitudeSource = altitudeSource;
            this.altitudeSigma = altitudeSigma;
            this.speedMps = speedMps;
            this.bearing = bearing;
            this.accuracy = accuracy;
            this.time = time;
            this.provider = provider;
            this.cached = cached;
        }

        public boolean hasAltitude() {
            return !Double.isNaN(altitude) && !Double.isInfinite(altitude);
        }

        public boolean hasAltitudeSigma() {
            return !Double.isNaN(altitudeSigma) && !Double.isInfinite(altitudeSigma)
                    && altitudeSigma > 0.0;
        }

        public boolean hasSpeed() {
            return !Double.isNaN(speedMps) && !Double.isInfinite(speedMps);
        }

        public boolean hasBearing() {
            return !Double.isNaN(bearing) && !Double.isInfinite(bearing);
        }

        public long ageMs() {
            return Math.max(0L, System.currentTimeMillis() - time);
        }

        public String altitudeText() {
            if (!hasAltitude()) {
                return "";
            }
            if (Math.abs(altitude - Math.rint(altitude)) < 0.05) {
                return String.valueOf(Math.round(altitude));
            }
            return String.format(java.util.Locale.US, "%.1f", altitude);
        }

        /** One-sigma vertical accuracy as "±9", or an empty string. */
        public String altitudeSigmaText() {
            if (!hasAltitudeSigma()) {
                return "";
            }
            return "±" + Math.round(altitudeSigma);
        }
    }

    public interface Callback {
        void onFix(Fix fix);

        void onError(String message);
    }

    public interface CalibrationCallback {
        void onCalibrated(double offsetMeters);

        void onError(String message);
    }

    public interface LiveCallback {
        void onFix(Fix fix);
    }

    private static LiveSession liveSession;
    private static volatile Fix lastLiveFix;

    public static Fix freshLiveFix(long maxAgeMs) {
        Fix fix = lastLiveFix;
        if (fix == null || fix.ageMs() > Math.max(1000L, maxAgeMs)) {
            return null;
        }
        return fix;
    }

    public static void startLive(Context context, LiveCallback callback) {
        Runnable start = () -> {
            if (liveSession != null) {
                return;
            }
            if (!hasAny(context)) {
                return;
            }
            LiveSession session = new LiveSession(context.getApplicationContext(), callback);
            liveSession = session;
            session.start();
        };
        if (Looper.myLooper() == Looper.getMainLooper()) {
            start.run();
        } else {
            new Handler(Looper.getMainLooper()).post(start);
        }
    }

    public static void stopLive() {
        Runnable stop = () -> {
            LiveSession session = liveSession;
            liveSession = null;
            if (session != null) {
                session.stop();
            }
        };
        if (Looper.myLooper() == Looper.getMainLooper()) {
            stop.run();
        } else {
            new Handler(Looper.getMainLooper()).post(stop);
        }
    }

    public static boolean hasFine(Context context) {
        return context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean hasCoarse(Context context) {
        return context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean hasAny(Context context) {
        return hasFine(context) || hasCoarse(context);
    }

    /** Android 10+ needs a separate background location grant. */
    public static boolean hasBackground(Context context) {
        if (Build.VERSION.SDK_INT < 29) {
            return hasAny(context);
        }
        return context.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean isLocationEnabled(Context context) {
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) {
            return false;
        }
        try {
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                return lm.isLocationEnabled();
            }
            return lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ---- Altitude pipeline -------------------------------------------------

    /** Source labels shown in the UI and stored with records. */
    public static final String ALT_SOURCE_GPS = "GPS";
    public static final String ALT_SOURCE_NMEA = "NMEA";
    public static final String ALT_SOURCE_MSL = "系统MSL";
    public static final String ALT_SOURCE_BARO = "气压";

    private static final AltitudeFilter ALTITUDE_FILTER = new AltitudeFilter();

    private static final Object ALT_BASE_LOCK = new Object();
    /** Datum-corrected altitude before the local calibration offset. */
    private static double lastBaseAltitude = Double.NaN;
    private static long lastBaseAltitudeAt;

    /** Drops the smoothed estimate, e.g. after a calibration or a settings change. */
    public static void resetAltitudeFilter() {
        ALTITUDE_FILTER.reset();
    }

    private static double clampSigma(double sigma) {
        if (Double.isNaN(sigma) || Double.isInfinite(sigma) || sigma <= 0.0) {
            return Double.NaN;
        }
        return Math.max(1.0, Math.min(60.0, sigma));
    }

    /**
     * One-sigma vertical accuracy of a platform fix. Android exposes a separate
     * vertical accuracy since API 26; older or sparser fixes only carry the
     * horizontal one, which is inflated because GNSS vertical error is typically
     * 1.5-3x the horizontal error.
     */
    private static double verticalSigma(Location location) {
        if (location == null) {
            return Double.NaN;
        }
        double vertical = Double.NaN;
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                if (location.hasVerticalAccuracy()) {
                    vertical = location.getVerticalAccuracyMeters();
                }
            } catch (RuntimeException ignored) {
            }
        }
        if (vertical > 0.0 && !Double.isInfinite(vertical)) {
            return clampSigma(vertical);
        }
        double horizontal = location.hasAccuracy() ? location.getAccuracy() : Double.NaN;
        if (horizontal > 0.0 && !Double.isInfinite(horizontal)) {
            return clampSigma(horizontal * 2.5);
        }
        return 15.0;
    }

    /** Mean-sea-level altitude provided by the platform since API 34, or NaN. */
    private static double platformMslAltitude(Location location) {
        if (location == null || Build.VERSION.SDK_INT < 34) {
            return Double.NaN;
        }
        try {
            return location.hasMslAltitude() ? location.getMslAltitudeMeters() : Double.NaN;
        } catch (RuntimeException e) {
            return Double.NaN;
        }
    }

    private static double platformMslSigma(Location location) {
        if (location == null || Build.VERSION.SDK_INT < 34) {
            return Double.NaN;
        }
        try {
            if (!location.hasMslAltitudeAccuracy()) {
                return Double.NaN;
            }
            return clampSigma(location.getMslAltitudeAccuracyMeters());
        } catch (RuntimeException e) {
            return Double.NaN;
        }
    }

    /**
     * Converts an ellipsoidal height into a mean-sea-level height when the user
     * says this device reports ellipsoidal heights. NMEA and the API 34 MSL value
     * are already mean-sea-level, so they never take this path.
     */
    private static double toMeanSeaLevel(Context context, double lat, double lon,
                                         double altitude, String source) {
        if (!ALT_SOURCE_GPS.equals(source) || !Prefs.gpsEllipsoid(Prefs.sp(context))) {
            return altitude;
        }
        double geoid = Egm96Geoid.height(context, lat, lon);
        if (Double.isNaN(geoid) || Double.isInfinite(geoid)) {
            return altitude;
        }
        return altitude - geoid;
    }

    /** Datum correction plus the persisted local calibration offset. */
    private static double applyAltitudeCorrections(Context context, double lat, double lon,
                                                   double altitude, String source) {
        double value = toMeanSeaLevel(context, lat, lon, altitude, source);
        synchronized (ALT_BASE_LOCK) {
            lastBaseAltitude = value;
            lastBaseAltitudeAt = System.currentTimeMillis();
        }
        if (ALT_SOURCE_BARO.equals(source)) {
            // The barometer keeps its own offset; the GPS offset must not stack on it.
            return value;
        }
        return value + Prefs.getDouble(Prefs.sp(context), Prefs.GPS_GEOID_OFFSET, 0.0);
    }

    /** A single altitude measurement with its uncertainty and provenance. */
    static final class AltitudeObservation {
        double value = Double.NaN;
        double sigma = Double.NaN;
        String source = null;

        boolean hasValue() {
            return !Double.isNaN(value) && !Double.isInfinite(value);
        }
    }

    /**
     * Picks the best altitude of one fix: platform MSL (API 34) beats fresh NMEA,
     * which beats the platform's own altitude. The platform value is treated as
     * mean-sea-level unless the user declared it ellipsoidal.
     */
    private static AltitudeObservation pickAltitude(Context context, Location location,
                                                    NmeaParser.Data nmea, boolean nmeaFresh) {
        AltitudeObservation observation = new AltitudeObservation();
        if (location == null) {
            return observation;
        }
        double msl = platformMslAltitude(location);
        if (!Double.isNaN(msl)) {
            observation.value = msl;
            observation.sigma = platformMslSigma(location);
            observation.source = ALT_SOURCE_MSL;
            if (Double.isNaN(observation.sigma)) {
                observation.sigma = verticalSigma(location);
            }
        } else if (nmeaFresh && nmea != null && !Double.isNaN(nmea.altitudeMeters)) {
            observation.value = nmea.altitudeMeters;
            observation.sigma = NmeaParser.verticalSigmaMeters(nmea.verticalDop);
            observation.source = ALT_SOURCE_NMEA;
            if (Double.isNaN(observation.sigma)) {
                observation.sigma = verticalSigma(location);
            }
        } else if (location.hasAltitude()) {
            observation.value = location.getAltitude();
            observation.sigma = verticalSigma(location);
            observation.source = ALT_SOURCE_GPS;
        }
        if (observation.hasValue()) {
            observation.value = applyAltitudeCorrections(context,
                    location.getLatitude(), location.getLongitude(),
                    observation.value, observation.source);
        }
        return observation;
    }

    /** Runs one measurement through the shared Kalman filter. */
    private static Fix refineAltitude(Fix fix) {
        if (fix == null || !fix.hasAltitude()) {
            return fix;
        }
        long time = fix.time > 0L ? fix.time : System.currentTimeMillis();
        double speed = fix.hasSpeed() ? fix.speedMps : Double.NaN;
        double smoothed = ALTITUDE_FILTER.update(time, fix.altitude, fix.altitudeSigma, speed);
        double sigma = ALTITUDE_FILTER.sigma();
        return new Fix(fix.lat, fix.lon, smoothed, fix.altitudeSource, sigma,
                fix.speedMps, fix.bearing, fix.accuracy, fix.time, fix.provider, fix.cached);
    }

    /**
     * Stores the local offset between the automatic altitude and a known value.
     * This is the fixed-station calibration: everything after it keeps working
     * from the corrected reference, no barometer required.
     */
    public static void calibrateKnownAltitude(Context context, double knownAltitudeMeters,
                                              CalibrationCallback callback) {
        if (callback == null) {
            return;
        }
        if (Double.isNaN(knownAltitudeMeters) || Double.isInfinite(knownAltitudeMeters)
                || knownAltitudeMeters < -500 || knownAltitudeMeters > 30000) {
            callback.onError("已知海拔范围 -500–30000 m");
            return;
        }
        Context app = context.getApplicationContext();
        double base = Double.NaN;
        synchronized (ALT_BASE_LOCK) {
            long age = System.currentTimeMillis() - lastBaseAltitudeAt;
            if (lastBaseAltitudeAt > 0 && age <= 300000L) {
                base = lastBaseAltitude;
            }
        }
        if (Double.isNaN(base) || Double.isInfinite(base)) {
            LocationManager lm = (LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
            if (lm != null) {
                try {
                    Location last = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
                    if (last != null && last.hasAltitude()) {
                        base = toMeanSeaLevel(app, last.getLatitude(), last.getLongitude(),
                                last.getAltitude(), ALT_SOURCE_GPS);
                    }
                } catch (SecurityException ignored) {
                } catch (RuntimeException ignored) {
                }
            }
        }
        if (Double.isNaN(base) || Double.isInfinite(base)) {
            callback.onError("最近没有可用的自动海拔，请到开阔处定位后再试");
            return;
        }
        double offset = knownAltitudeMeters - base;
        Prefs.putDouble(Prefs.sp(app), Prefs.GPS_GEOID_OFFSET, offset);
        ALTITUDE_FILTER.reset();
        callback.onCalibrated(offset);
    }

    public static void calibrateBarometer(Context context, double knownAltitudeMeters,
                                          CalibrationCallback callback) {
        if (callback == null) {
            return;
        }
        if (Double.isNaN(knownAltitudeMeters) || Double.isInfinite(knownAltitudeMeters)) {
            callback.onError("已知海拔无效");
            return;
        }
        Context app = context.getApplicationContext();
        SensorManager sm = (SensorManager) app.getSystemService(Context.SENSOR_SERVICE);
        Sensor sensor = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_PRESSURE);
        if (sm == null || sensor == null) {
            callback.onError("本机没有气压计");
            return;
        }
        Handler handler = new Handler(Looper.getMainLooper());
        final boolean[] finished = {false};
        final SensorEventListener[] listenerRef = new SensorEventListener[1];
        final Runnable[] timeoutRef = new Runnable[1];
        listenerRef[0] = new SensorEventListener() {
            @Override
            public void onSensorChanged(SensorEvent event) {
                if (finished[0] || event == null
                        || event.sensor.getType() != Sensor.TYPE_PRESSURE
                        || event.values.length == 0) {
                    return;
                }
                float hpa = event.values[0];
                if (hpa < 300f || hpa > 1100f) {
                    return;
                }
                finished[0] = true;
                try {
                    sm.unregisterListener(listenerRef[0]);
                } catch (RuntimeException ignored) {
                }
                handler.removeCallbacks(timeoutRef[0]);
                double standard = SensorManager.getAltitude(
                        SensorManager.PRESSURE_STANDARD_ATMOSPHERE, hpa);
                double offset = knownAltitudeMeters - standard;
                Prefs.putDouble(Prefs.sp(app), Prefs.BARO_ALT_OFFSET, offset);
                callback.onCalibrated(offset);
            }

            @Override
            public void onAccuracyChanged(Sensor sensor, int accuracy) {
            }
        };
        timeoutRef[0] = () -> {
            if (finished[0]) {
                return;
            }
            finished[0] = true;
            try {
                sm.unregisterListener(listenerRef[0]);
            } catch (RuntimeException ignored) {
            }
            callback.onError("没有读到气压计数据，请稍后重试");
        };
        boolean registered;
        try {
            registered = sm.registerListener(listenerRef[0], sensor,
                    SensorManager.SENSOR_DELAY_NORMAL, handler);
        } catch (RuntimeException e) {
            registered = false;
        }
        if (!registered) {
            callback.onError("无法启动气压计");
            return;
        }
        handler.postDelayed(timeoutRef[0], 3000L);
    }

    private static Fix fromLocation(Context context, Location location, boolean cached) {
        AltitudeObservation observation = pickAltitude(context, location, null, false);
        double speed = location.hasSpeed() ? location.getSpeed() : Double.NaN;
        double bearing = location.hasBearing() ? location.getBearing() : Double.NaN;
        double acc = location.hasAccuracy() ? location.getAccuracy() : Double.NaN;
        return new Fix(location.getLatitude(), location.getLongitude(),
                observation.value, observation.source, observation.sigma,
                speed, bearing, acc, location.getTime(), location.getProvider(), cached);
    }

    /** Best cached fix, without turning on or subscribing to any provider. */
    public static Fix bestLastKnown(Context context) {
        if (!hasAny(context)) {
            return null;
        }
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) {
            return null;
        }
        Location best = null;
        List<String> providers = new ArrayList<>();
        if (hasFine(context) && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            providers.add(LocationManager.GPS_PROVIDER);
        }
        if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
            providers.add(LocationManager.NETWORK_PROVIDER);
        }
        if (lm.isProviderEnabled(LocationManager.PASSIVE_PROVIDER)) {
            providers.add(LocationManager.PASSIVE_PROVIDER);
        }
        for (String provider : providers) {
            try {
                Location candidate = lm.getLastKnownLocation(provider);
                if (candidate != null && (best == null || candidate.getTime() > best.getTime())) {
                    best = candidate;
                }
            } catch (SecurityException ignored) {
                // Permission can be revoked mid-session.
            }
        }
        if (best == null) {
            return null;
        }
        return fromLocation(context, best, true);
    }

    public static void requestOnce(Context context, long timeoutMs, Callback callback) {
        requestOnce(context, timeoutMs, true, true, callback);
    }

    public static void requestOnce(Context context, long timeoutMs,
                                   boolean wantAltitude, boolean wantMotion,
                                   Callback callback) {
        Context app = context.getApplicationContext();
        Runnable start = () -> new OneShot(app, timeoutMs, wantAltitude, wantMotion,
                callback).start();
        if (Looper.myLooper() == Looper.getMainLooper()) {
            start.run();
        } else {
            new Handler(Looper.getMainLooper()).post(start);
        }
    }

    /** Blocking one-shot used only by the beacon worker thread. */
    public static Fix acquireBlocking(Context context, long timeoutMs, String[] errorOut) {
        return acquireBlocking(context, timeoutMs, true, true, errorOut);
    }

    public static Fix acquireBlocking(Context context, long timeoutMs,
                                      boolean wantAltitude, boolean wantMotion,
                                      String[] errorOut) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            throw new IllegalStateException("acquireBlocking 不能在主线程调用");
        }
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Fix> fixRef = new AtomicReference<>();
        AtomicReference<String> errorRef = new AtomicReference<>("定位超时");
        requestOnce(context, timeoutMs, wantAltitude, wantMotion, new Callback() {
            @Override
            public void onFix(Fix fix) {
                fixRef.set(fix);
                latch.countDown();
            }

            @Override
            public void onError(String message) {
                errorRef.set(message);
                latch.countDown();
            }
        });
        try {
            if (!latch.await(timeoutMs + 2500L, TimeUnit.MILLISECONDS)) {
                if (errorOut != null) {
                    errorOut[0] = "定位超时";
                }
                return null;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (errorOut != null) {
                errorOut[0] = "定位被中断";
            }
            return null;
        }
        Fix fix = fixRef.get();
        if (fix == null && errorOut != null) {
            errorOut[0] = errorRef.get();
        }
        return fix;
    }

    private static final class OneShot implements LocationListener {
        private static final long NMEA_WAIT_MS = 900L;
        private final Context context;
        private final long timeoutMs;
        private final boolean wantAltitude;
        private final boolean wantMotion;
        private final Callback callback;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final List<String> requested = new ArrayList<>();
        private final NmeaParser.Data nmea = new NmeaParser.Data();
        private LocationManager lm;
        private GpsStatus.NmeaListener nmeaListener;
        private boolean nmeaRegistered;
        private SensorManager sensorManager;
        private Sensor pressureSensor;
        private SensorEventListener pressureListener;
        private boolean pressureRegistered;
        private float pressureHpa = Float.NaN;
        private boolean waitingForNmea;
        private Location pendingLocation;
        private boolean done;
        private boolean networkRequested;

        OneShot(Context context, long timeoutMs, boolean wantAltitude,
                boolean wantMotion, Callback callback) {
            this.context = context;
            this.timeoutMs = Math.max(5000L, timeoutMs);
            this.wantAltitude = wantAltitude;
            this.wantMotion = wantMotion;
            this.callback = callback;
        }

        void start() {
            if (done) {
                return;
            }
            if (!hasAny(context)) {
                finishError("未授予定位权限");
                return;
            }
            lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) {
                finishError("系统定位服务不可用");
                return;
            }
            boolean fine = hasFine(context);
            boolean gpsEnabled = false;
            boolean networkEnabled = false;
            try {
                gpsEnabled = fine && lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
                networkEnabled = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
            } catch (RuntimeException ignored) {
                // Fall through to the explicit error below.
            }
            if (!gpsEnabled && !networkEnabled) {
                if (isLocationEnabled(context)) {
                    finishError("没有可用的定位提供者，请打开 GPS 或网络定位");
                } else {
                    finishError("系统定位未开启，请先在系统设置中打开定位");
                }
                return;
            }

            handler.postDelayed(this::onTimeout, timeoutMs);
            if (wantAltitude) {
                registerBarometer();
            }
            if (gpsEnabled) {
                registerNmea();
                request(LocationManager.GPS_PROVIDER);
                if (networkEnabled) {
                    handler.postDelayed(this::requestNetworkFallback, NETWORK_FALLBACK_MS);
                }
            } else {
                requestNetworkFallback();
            }
        }

        @SuppressWarnings("deprecation")
        private void registerNmea() {
            if (nmeaRegistered || lm == null || (!wantAltitude && !wantMotion)) {
                return;
            }
            try {
                nmeaListener = (timestamp, sentence) -> handler.post(() -> {
                    if (done) {
                        return;
                    }
                    NmeaParser.parse(sentence, nmea);
                });
                lm.addNmeaListener(nmeaListener);
                nmeaRegistered = true;
            } catch (RuntimeException ignored) {
                nmeaRegistered = false;
            }
        }

        private void removeNmea() {
            if (lm != null && nmeaListener != null && nmeaRegistered) {
                try {
                    lm.removeNmeaListener(nmeaListener);
                } catch (RuntimeException ignored) {
                }
            }
            nmeaRegistered = false;
            nmeaListener = null;
        }

        private void registerBarometer() {
            if (pressureRegistered) {
                return;
            }
            try {
                sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
                if (sensorManager == null) {
                    return;
                }
                pressureSensor = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE);
                if (pressureSensor == null) {
                    return;
                }
                pressureListener = new SensorEventListener() {
                    @Override
                    public void onSensorChanged(SensorEvent event) {
                        if (event.sensor.getType() == Sensor.TYPE_PRESSURE
                                && event.values.length > 0) {
                            pressureHpa = event.values[0];
                        }
                    }

                    @Override
                    public void onAccuracyChanged(Sensor sensor, int accuracy) {
                    }
                };
                pressureRegistered = sensorManager.registerListener(pressureListener,
                        pressureSensor, SensorManager.SENSOR_DELAY_NORMAL,
                        handler);
            } catch (RuntimeException ignored) {
                pressureRegistered = false;
            }
        }

        private void removeBarometer() {
            if (sensorManager != null && pressureListener != null && pressureRegistered) {
                try {
                    sensorManager.unregisterListener(pressureListener);
                } catch (RuntimeException ignored) {
                }
            }
            pressureRegistered = false;
            pressureListener = null;
            pressureSensor = null;
            sensorManager = null;
        }

        private Fix withBarometer(Fix fix) {
            if (!wantAltitude || fix == null || fix.hasAltitude()
                    || Float.isNaN(pressureHpa) || pressureHpa < 300f || pressureHpa > 1100f) {
                return fix;
            }
            double altitude = SensorManager.getAltitude(
                    SensorManager.PRESSURE_STANDARD_ATMOSPHERE, pressureHpa);
            if (Double.isNaN(altitude) || Double.isInfinite(altitude)
                    || altitude < -500 || altitude > 10000) {
                return fix;
            }
            altitude += Prefs.getDouble(Prefs.sp(context), Prefs.BARO_ALT_OFFSET, 0.0);
            // Pressure altitude drifts with the weather even right after calibration.
            return new Fix(fix.lat, fix.lon, altitude, ALT_SOURCE_BARO, 30.0, fix.speedMps,
                    fix.bearing, fix.accuracy, fix.time, fix.provider, fix.cached);
        }

        private Fix buildFix(Location location) {
            double speed = Double.NaN;
            double bearing = Double.NaN;
            if (wantMotion) {
                speed = location.hasSpeed() ? location.getSpeed() : Double.NaN;
                bearing = location.hasBearing() ? location.getBearing() : Double.NaN;
            }
            long now = System.currentTimeMillis();
            boolean freshNmea = nmea.updatedAt > 0 && now - nmea.updatedAt < 15000L;
            AltitudeObservation observation = wantAltitude
                    ? pickAltitude(context, location, nmea, freshNmea)
                    : new AltitudeObservation();
            if (wantMotion && freshNmea) {
                if (Double.isNaN(speed) && !Double.isNaN(nmea.speedKnots)) {
                    speed = NmeaParser.knotsToMetersPerSecond(nmea.speedKnots);
                }
                if (Double.isNaN(bearing) && !Double.isNaN(nmea.courseDegrees)) {
                    bearing = nmea.courseDegrees;
                }
            }
            if (wantMotion) {
                bearing = HeadingHelper.resolve(context, location.getLatitude(),
                        location.getLongitude(), observation.value, location.getTime(),
                        bearing, speed,
                        location.hasAccuracy() ? location.getAccuracy() : Double.NaN);
            }
            double acc = location.hasAccuracy() ? location.getAccuracy() : Double.NaN;
            return new Fix(location.getLatitude(), location.getLongitude(),
                    observation.value, observation.source, observation.sigma,
                    speed, bearing, acc, location.getTime(), location.getProvider(), false);
        }

        private void requestNetworkFallback() {
            if (done || networkRequested) {
                return;
            }
            try {
                if (lm != null && lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                    networkRequested = true;
                    request(LocationManager.NETWORK_PROVIDER);
                }
            } catch (RuntimeException ignored) {
                // Timeout will surface the failure.
            }
        }

        private void request(String provider) {
            if (done || requested.contains(provider)) {
                return;
            }
            try {
                lm.requestLocationUpdates(provider, 0L, 0f, this, Looper.getMainLooper());
                requested.add(provider);
            } catch (SecurityException e) {
                if (requested.isEmpty()) {
                    finishError("没有定位权限，无法获取坐标");
                }
            } catch (RuntimeException e) {
                if (requested.isEmpty()) {
                    finishError("无法启动定位：" + e.getMessage());
                }
            }
        }

        private void onTimeout() {
            if (done) {
                return;
            }
            Fix cached = bestLastKnown(context);
            if (cached != null && cached.ageMs() <= TIMEOUT_CACHE_MS) {
                finish(cached);
            } else {
                finishError("定位超时。请到开阔处，或检查系统定位是否开启");
            }
        }

        @Override
        public void onLocationChanged(Location location) {
            if (done || location == null) {
                return;
            }
            long age = Math.max(0L, System.currentTimeMillis() - location.getTime());
            if (age > FRESH_ACCEPT_MS) {
                return;
            }
            pendingLocation = location;
            Fix candidate = buildFix(location);
            boolean hasPlatformMsl = Build.VERSION.SDK_INT >= 34 && location.hasMslAltitude();
            boolean hasFreshNmeaAltitude = nmea.updatedAt > 0
                    && System.currentTimeMillis() - nmea.updatedAt < 15000L
                    && !Double.isNaN(nmea.altitudeMeters);
            boolean needsNmea = nmeaRegistered
                    && ((wantAltitude && !hasFreshNmeaAltitude && !hasPlatformMsl)
                    || (wantMotion && (!candidate.hasSpeed() || !candidate.hasBearing())));
            boolean needsBarometer = wantAltitude && !candidate.hasAltitude()
                    && pressureRegistered;
            if (needsNmea || needsBarometer) {
                waitingForNmea = true;
                handler.postDelayed(this::finishPending, NMEA_WAIT_MS);
            } else {
                finish(candidate);
            }
        }

        private void finishPending() {
            if (done) {
                return;
            }
            waitingForNmea = false;
            if (pendingLocation != null) {
                finish(buildFix(pendingLocation));
            } else {
                onTimeout();
            }
        }

        @Override
        public void onProviderDisabled(String provider) {
            // Keep waiting for another provider or the timeout.
        }

        @Override
        public void onProviderEnabled(String provider) {
        }

        @Override
        public void onStatusChanged(String provider, int status, Bundle extras) {
        }

        private void finish(Fix fix) {
            if (done) {
                return;
            }
            done = true;
            waitingForNmea = false;
            handler.removeCallbacksAndMessages(null);
            if (lm != null) {
                try {
                    lm.removeUpdates(this);
                } catch (RuntimeException ignored) {
                }
            }
            removeNmea();
            Fix finalFix = refineAltitude(withBarometer(fix));
            removeBarometer();
            requested.clear();
            callback.onFix(finalFix);
        }

        private void finishError(String message) {
            if (done) {
                return;
            }
            done = true;
            waitingForNmea = false;
            handler.removeCallbacksAndMessages(null);
            if (lm != null) {
                try {
                    lm.removeUpdates(this);
                } catch (RuntimeException ignored) {
                }
            }
            removeNmea();
            removeBarometer();
            requested.clear();
            callback.onError(message);
        }
    }

    /**
     * Foreground-only live updates for the speed/course fields. This does not
     * run in the background; timer sends still use the one-shot path.
     */
    private static final class LiveSession implements LocationListener {
        private static final long MAX_FIX_AGE_MS = 30000L;
        private static final long LIVE_MIN_TIME_MS = 1000L;
        private final Context context;
        private final LiveCallback callback;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final NmeaParser.Data nmea = new NmeaParser.Data();
        private LocationManager lm;
        private GpsStatus.NmeaListener nmeaListener;
        private boolean nmeaRegistered;
        private boolean running;

        LiveSession(Context context, LiveCallback callback) {
            this.context = context;
            this.callback = callback;
        }

        @SuppressWarnings("deprecation")
        void start() {
            if (running) {
                return;
            }
            lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) {
                return;
            }
            running = true;
            if (hasFine(context)) {
                try {
                    nmeaListener = (timestamp, sentence) -> handler.post(() -> {
                        if (running) {
                            NmeaParser.parse(sentence, nmea);
                        }
                    });
                    lm.addNmeaListener(nmeaListener);
                    nmeaRegistered = true;
                } catch (RuntimeException ignored) {
                    nmeaRegistered = false;
                }
            }
            request(LocationManager.GPS_PROVIDER);
            request(LocationManager.NETWORK_PROVIDER);
        }

        private void request(String provider) {
            if (!running || lm == null) {
                return;
            }
            try {
                if (!lm.isProviderEnabled(provider)) {
                    return;
                }
                lm.requestLocationUpdates(provider, LIVE_MIN_TIME_MS, 0f,
                        this, Looper.getMainLooper());
            } catch (RuntimeException ignored) {
                // A missing provider or revoked permission simply stops this source.
            }
        }

        void stop() {
            running = false;
            handler.removeCallbacksAndMessages(null);
            if (lm != null) {
                try {
                    lm.removeUpdates(this);
                } catch (RuntimeException ignored) {
                }
            }
            if (lm != null && nmeaListener != null && nmeaRegistered) {
                try {
                    lm.removeNmeaListener(nmeaListener);
                } catch (RuntimeException ignored) {
                }
            }
            nmeaRegistered = false;
            nmeaListener = null;
            lm = null;
        }

        @Override
        public void onLocationChanged(Location location) {
            if (!running || location == null) {
                return;
            }
            long age = Math.max(0L, System.currentTimeMillis() - location.getTime());
            if (age > MAX_FIX_AGE_MS) {
                return;
            }
            double speed = location.hasSpeed() ? location.getSpeed() : Double.NaN;
            double bearing = location.hasBearing() ? location.getBearing() : Double.NaN;
            long now = System.currentTimeMillis();
            boolean freshNmea = nmea.updatedAt > 0 && now - nmea.updatedAt < 5000L;
            AltitudeObservation observation = pickAltitude(context, location, nmea, freshNmea);
            if (freshNmea) {
                if (Double.isNaN(speed) && !Double.isNaN(nmea.speedKnots)) {
                    speed = NmeaParser.knotsToMetersPerSecond(nmea.speedKnots);
                }
                if (Double.isNaN(bearing) && !Double.isNaN(nmea.courseDegrees)) {
                    bearing = nmea.courseDegrees;
                }
            }
            bearing = HeadingHelper.resolve(context, location.getLatitude(),
                    location.getLongitude(), observation.value, location.getTime(),
                    bearing, speed,
                    location.hasAccuracy() ? location.getAccuracy() : Double.NaN);
            double acc = location.hasAccuracy() ? location.getAccuracy() : Double.NaN;
            Fix fix = refineAltitude(new Fix(location.getLatitude(),
                    location.getLongitude(), observation.value, observation.source,
                    observation.sigma, speed, bearing,
                    acc, location.getTime(), location.getProvider(), false));
            lastLiveFix = fix;
            callback.onFix(fix);
        }

        @Override
        public void onProviderDisabled(String provider) {
        }

        @Override
        public void onProviderEnabled(String provider) {
        }

        @Override
        public void onStatusChanged(String provider, int status, Bundle extras) {
        }
    }
}
