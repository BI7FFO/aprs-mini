import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Paths;

import com.dsh.aprsmini.Egm96Grid;

/**
 * Checks the bundled EGM96 1-degree grid against independent reference values
 * from GeographicLib's GeoidEval (EGM96 model). A flipped latitude row order
 * fails the northern points immediately, which is exactly the bug this test
 * exists to catch.
 */
public final class Egm96SelfTest {

    private static int passed;
    private static int failed;

    private Egm96SelfTest() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length < 1) {
            System.out.println("usage: Egm96SelfTest <egm96_1deg.bin>");
            System.exit(2);
        }
        byte[] bytes = Files.readAllBytes(Paths.get(args[0]));
        int expectedLength = Egm96Grid.ROWS * Egm96Grid.COLS * 4;
        if (bytes.length != expectedLength) {
            System.out.println("FAIL  grid size " + bytes.length + " != " + expectedLength);
            System.exit(1);
        }
        float[] grid = new float[Egm96Grid.ROWS * Egm96Grid.COLS];
        FloatBuffer buffer = ByteBuffer.wrap(bytes)
                .order(ByteOrder.LITTLE_ENDIAN)
                .asFloatBuffer();
        buffer.get(grid);

        // Reference: GeographicLib GeoidEval, EGM96, bilinear.
        check(grid, 0.0, 0.0, 17.16, 0.6);
        check(grid, 40.71, -74.01, -32.77, 2.0);
        check(grid, 39.90, 116.40, -9.92, 2.0);
        check(grid, 22.32, 114.17, -2.18, 2.0);
        check(grid, 43.83, 87.62, -64.32, 2.0);
        check(grid, -33.87, 151.21, 21.95, 2.0);

        // The two hemispheres must not collide: if they do, the row order is wrong.
        double north = Egm96Grid.interpolate(grid, 40.71, -74.01);
        double south = Egm96Grid.interpolate(grid, -40.71, -74.01);
        if (Math.abs(north - south) < 10.0) {
            System.out.println("FAIL  north/south values collide at 74W");
            failed++;
        } else {
            System.out.println("PASS  north/south separation");
            passed++;
        }

        System.out.println("egm96 passed=" + passed + " failed=" + failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void check(float[] grid, double lat, double lon, double reference,
                              double tolerance) {
        double value = Egm96Grid.interpolate(grid, lat, lon);
        double delta = Math.abs(value - reference);
        if (Double.isNaN(value) || delta > tolerance) {
            System.out.printf("FAIL  %8.2f %8.2f got %.2f expected %.2f (%.2f)%n",
                    lat, lon, value, reference, delta);
            failed++;
        } else {
            System.out.printf("PASS  EGM96 %8.2f %8.2f = %.2f (ref %.2f)%n",
                    lat, lon, value, reference);
            passed++;
        }
    }
}
