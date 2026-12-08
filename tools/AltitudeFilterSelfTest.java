import java.util.Random;

import com.dsh.aprsmini.AltitudeFilter;

/**
 * Desk test for the altitude Kalman filter: static averaging, jump rejection,
 * motion tracking, below-sea-level values and the restart-after-gap rule.
 */
public final class AltitudeFilterSelfTest {

    private static int passed;
    private static int failed;

    private AltitudeFilterSelfTest() {
    }

    public static void main(String[] args) {
        stationaryConverges();
        rejectsIsolatedJump();
        tracksMotion();
        keepsNegativeAltitude();
        restartsAfterGap();

        System.out.println("altitude passed=" + passed + " failed=" + failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void stationaryConverges() {
        AltitudeFilter filter = new AltitudeFilter();
        Random random = new Random(42);
        double value = Double.NaN;
        for (int i = 0; i <= 90; i++) {
            double measurement = 100.0 + random.nextGaussian() * 8.0;
            value = filter.update(i * 1000L, measurement, 8.0, 0.1);
        }
        boolean ok = Math.abs(value - 100.0) < 3.0;
        report("static averaging", ok, String.format("value=%.2f sigma=%.2f", value, filter.sigma()));
    }

    private static void rejectsIsolatedJump() {
        AltitudeFilter filter = new AltitudeFilter();
        for (int i = 0; i <= 30; i++) {
            filter.update(i * 1000L, 100.0, 8.0, 0.0);
        }
        double value = filter.update(31000L, 370.0, 8.0, 0.0);
        boolean ok = Math.abs(value - 100.0) < 10.0;
        report("isolated jump rejected", ok, String.format("value=%.2f", value));

        double recovered = Double.NaN;
        for (int i = 32; i <= 35; i++) {
            recovered = filter.update(i * 1000L, 370.0, 8.0, 0.0);
        }
        boolean followUp = Math.abs(recovered - 370.0) < 15.0;
        report("sustained change adopted", followUp, String.format("value=%.2f", recovered));
    }

    private static void tracksMotion() {
        AltitudeFilter filter = new AltitudeFilter();
        double value = Double.NaN;
        for (int i = 0; i <= 60; i++) {
            double truth = 100.0 + i * 1.0;
            value = filter.update(i * 1000L, truth, 10.0, 5.0);
        }
        boolean ok = Math.abs(value - 160.0) < 6.0;
        report("motion tracking", ok, String.format("value=%.2f", value));
    }

    private static void keepsNegativeAltitude() {
        AltitudeFilter filter = new AltitudeFilter();
        double value = filter.update(1000L, -154.0, 5.0, 0.0);
        value = filter.update(2000L, -154.5, 5.0, 0.0);
        boolean ok = Math.abs(value - (-154.0)) < 3.0;
        report("negative altitude", ok, String.format("value=%.2f", value));
    }

    private static void restartsAfterGap() {
        AltitudeFilter filter = new AltitudeFilter();
        filter.update(1000L, 100.0, 8.0, 0.0);
        double value = filter.update(400000L, 250.0, 8.0, 0.0);
        boolean ok = Math.abs(value - 250.0) < 0.01;
        report("gap restart", ok, String.format("value=%.2f", value));
    }

    private static void report(String name, boolean ok, String detail) {
        if (ok) {
            passed++;
            System.out.println("PASS  " + name + " (" + detail + ")");
        } else {
            failed++;
            System.out.println("FAIL  " + name + " (" + detail + ")");
        }
    }
}
