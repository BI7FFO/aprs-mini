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
        public final double speedMps;
        public final double bearing;
        public final double accuracy;
        public final long time;
        public final String provider;
        public final boolean cached;

        Fix(double lat, double lon, double altitude, String altitudeSource,
            double speedMps, double bearing, double accuracy, long time,
            String provider, boolean cached) {
            this.lat = lat;
            this.lon = lon;
            this.altitude = altitude;
            this.altitudeSource = altitudeSource;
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

    private static double correctGpsAltitude(Context context, double lat, double lon,
                                               double altitude) {
        if (Prefs.autoGeoid(Prefs.sp(context))) {
            double geoid = Egm96Geoid.height(context, lat, lon);
            if (!Double.isNaN(geoid) && !Double.isInfinite(geoid)) {
                return altitude - geoid;
            }
            return altitude;
        }
        return altitude + Prefs.getDouble(
                Prefs.sp(context), Prefs.GPS_GEOID_OFFSET, 0.0);
    }

    public static void calibrateGeoid(Context context, double knownAltitudeMeters,
                                       CalibrationCallback callback) {
        if (callback == null) {
            return;
        }
        if (Double.isNaN(knownAltitudeMeters) || Double.isInfinite(knownAltitudeMeters)) {
            callback.onError("已知海拔无效");
            return;
        }
        Context app = context.getApplicationContext();
        double raw = Double.NaN;
        synchronized (RAW_GPS_LOCK) {
            long age = System.currentTimeMillis() - lastRawGpsAltitudeAt;
            if (lastRawGpsAltitudeAt > 0 && age <= 120000L) {
                raw = lastRawGpsAltitude;
            }
        }
        if (Double.isNaN(raw)) {
            LocationManager lm = (LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
            if (lm != null) {
                try {
                    Location last = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
                    if (last != null && last.hasAltitude()) {
                        raw = last.getAltitude();
                    }
                } catch (SecurityException ignored) {
                } catch (RuntimeException ignored) {
                }
            }
        }
        if (Double.isNaN(raw) || Double.isInfinite(raw)) {
            callback.onError("最近没有 GPS 原始海拔，请到开阔处定位后再试");
            return;
        }
        double offset = knownAltitudeMeters - raw;
        Prefs.putDouble(Prefs.sp(app), Prefs.GPS_GEOID_OFFSET, offset);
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

    private static Fix fromLocation(Location location, boolean cached) {
        double alt = location.hasAltitude() ? location.getAltitude() : Double.NaN;
        String source = location.hasAltitude() ? "GPS" : null;
        double speed = location.hasSpeed() ? location.getSpeed() : Double.NaN;
        double bearing = location.hasBearing() ? location.getBearing() : Double.NaN;
        double acc = location.hasAccuracy() ? location.getAccuracy() : Double.NaN;
        return new Fix(location.getLatitude(), location.getLongitude(), alt, source,
                speed, bearing, acc, location.getTime(), location.getProvider(), cached);
    }

    private static final Object RAW_GPS_LOCK = new Object();
    private static double lastRawGpsAltitude = Double.NaN;
    private static long lastRawGpsAltitudeAt;

    private static void rememberRawGpsAltitude(Location location) {
        if (location == null || !location.hasAltitude()) {
            return;
        }
        if (!LocationManager.GPS_PROVIDER.equals(location.getProvider())) {
            return;
        }
        synchronized (RAW_GPS_LOCK) {
            lastRawGpsAltitude = location.getAltitude();
            lastRawGpsAltitudeAt = System.currentTimeMillis();
        }
    }

    private static final Object ALT_SMOOTH_LOCK = new Object();
    private static double lastSmoothedAltitude = Double.NaN;
    private static long lastSmoothedAltitudeAt;
    private static int altitudeOutlierCount;

    /**
     * Automatic altitude only: reject short-term GPS jumps and smooth the rest.
     * Manual altitude never passes through this method.
     */
    private static Fix smoothAutomaticAltitude(Fix fix) {
        if (fix == null || !fix.hasAltitude()) {
            return fix;
        }
        double raw = fix.altitude;
        if (raw < -500 || raw > 30000) {
            return fix;
        }
        double output;
        synchronized (ALT_SMOOTH_LOCK) {
            long now = System.currentTimeMillis();
            long gap = now - lastSmoothedAltitudeAt;
            if (!Double.isNaN(lastSmoothedAltitude)
                    && lastSmoothedAltitudeAt > 0 && gap <= 180000L) {
                double diff = raw - lastSmoothedAltitude;
                if (Math.abs(diff) > 120.0) {
                    altitudeOutlierCount++;
                    output = altitudeOutlierCount >= 3 ? raw : lastSmoothedAltitude;
                    if (altitudeOutlierCount >= 3) {
                        altitudeOutlierCount = 0;
                    }
                } else {
                    altitudeOutlierCount = 0;
                    double alpha = gap <= 30000L ? 0.25 : 0.10;
                    output = lastSmoothedAltitude + diff * alpha;
                }
            } else {
                altitudeOutlierCount = 0;
                output = raw;
            }
            if (output < 0) {
                output = 0;
            }
            lastSmoothedAltitude = output;
            lastSmoothedAltitudeAt = now;
        }
        if (Math.abs(output - raw) < 0.05) {
            return fix;
        }
        return new Fix(fix.lat, fix.lon, output, fix.altitudeSource,
                fix.speedMps, fix.bearing, fix.accuracy, fix.time,
                fix.provider, fix.cached);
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
        return fromLocation(best, true);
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
            return new Fix(fix.lat, fix.lon, altitude, "气压", fix.speedMps,
                    fix.bearing, fix.accuracy, fix.time, fix.provider, fix.cached);
        }

        private Fix buildFix(Location location) {
            rememberRawGpsAltitude(location);
            double alt = Double.NaN;
            String source = null;
            double speed = Double.NaN;
            double bearing = Double.NaN;
            if (wantAltitude) {
                alt = location.hasAltitude() ? location.getAltitude() : Double.NaN;
                source = location.hasAltitude() ? "GPS" : null;
            }
            if (wantMotion) {
                speed = location.hasSpeed() ? location.getSpeed() : Double.NaN;
                bearing = location.hasBearing() ? location.getBearing() : Double.NaN;
            }
            long now = System.currentTimeMillis();
            boolean freshNmea = nmea.updatedAt > 0 && now - nmea.updatedAt < 15000L;
            if (freshNmea) {
                if (wantAltitude && !Double.isNaN(nmea.altitudeMeters)) {
                    alt = nmea.altitudeMeters;
                    source = "NMEA";
                }
                if (wantMotion) {
                    if (Double.isNaN(speed) && !Double.isNaN(nmea.speedKnots)) {
                        speed = NmeaParser.knotsToMetersPerSecond(nmea.speedKnots);
                    }
                    if (Double.isNaN(bearing) && !Double.isNaN(nmea.courseDegrees)) {
                        bearing = nmea.courseDegrees;
                    }
                }
            }
            if (wantAltitude && "GPS".equals(source) && !Double.isNaN(alt)) {
                alt = correctGpsAltitude(context, location.getLatitude(),
                        location.getLongitude(), alt);
            }
            if (wantMotion) {
                bearing = HeadingHelper.resolve(context, location.getLatitude(),
                        location.getLongitude(), alt, location.getTime(), bearing, speed,
                        location.hasAccuracy() ? location.getAccuracy() : Double.NaN);
            }
            double acc = location.hasAccuracy() ? location.getAccuracy() : Double.NaN;
            return new Fix(location.getLatitude(), location.getLongitude(), alt, source,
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
            boolean hasFreshNmeaAltitude = nmea.updatedAt > 0
                    && System.currentTimeMillis() - nmea.updatedAt < 15000L
                    && !Double.isNaN(nmea.altitudeMeters);
            boolean needsNmea = nmeaRegistered
                    && ((wantAltitude && !hasFreshNmeaAltitude)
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
            Fix finalFix = smoothAutomaticAltitude(withBarometer(fix));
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
            rememberRawGpsAltitude(location);
            long age = Math.max(0L, System.currentTimeMillis() - location.getTime());
            if (age > MAX_FIX_AGE_MS) {
                return;
            }
            double speed = location.hasSpeed() ? location.getSpeed() : Double.NaN;
            double bearing = location.hasBearing() ? location.getBearing() : Double.NaN;
            double altitude = location.hasAltitude() ? location.getAltitude() : Double.NaN;
            String altitudeSource = location.hasAltitude() ? "GPS" : null;
            long now = System.currentTimeMillis();
            boolean freshNmea = nmea.updatedAt > 0 && now - nmea.updatedAt < 5000L;
            if (freshNmea) {
                if (Double.isNaN(speed) && !Double.isNaN(nmea.speedKnots)) {
                    speed = NmeaParser.knotsToMetersPerSecond(nmea.speedKnots);
                }
                if (Double.isNaN(bearing) && !Double.isNaN(nmea.courseDegrees)) {
                    bearing = nmea.courseDegrees;
                }
                if (!Double.isNaN(nmea.altitudeMeters)) {
                    altitude = nmea.altitudeMeters;
                    altitudeSource = "NMEA";
                }
            }
            if ("GPS".equals(altitudeSource) && !Double.isNaN(altitude)) {
                altitude = correctGpsAltitude(context, location.getLatitude(),
                        location.getLongitude(), altitude);
            }
            bearing = HeadingHelper.resolve(context, location.getLatitude(),
                    location.getLongitude(), altitude, location.getTime(), bearing, speed,
                    location.hasAccuracy() ? location.getAccuracy() : Double.NaN);
            double acc = location.hasAccuracy() ? location.getAccuracy() : Double.NaN;
            Fix fix = smoothAutomaticAltitude(new Fix(location.getLatitude(),
                    location.getLongitude(), altitude, altitudeSource, speed, bearing,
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
