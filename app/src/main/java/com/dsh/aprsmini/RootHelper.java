package com.dsh.aprsmini;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * Root capability probe.
 *
 * <p>Why the app asks for root: the privileged features this project wants to
 * add later (a system-level "tap the status bar to jump the records list back to
 * the top" overlay, and keeping the beacon timer alive on ROMs that kill
 * background services) must run a helper outside the app sandbox. Until such a
 * feature is switched on nothing is executed as root; this class only answers
 * "may the app run something as root, right now?".
 *
 * <p>Result mapping:
 * <ul>
 *   <li>{@link State#GRANTED} - {@code su} ran and reported {@code uid=0};</li>
 *   <li>{@link State#DENIED} - {@code su} exists but the request failed (the
 *       user pressed Deny in Magisk, or the grant was revoked);</li>
 *   <li>{@link State#NO_ROOT} - no {@code su} binary, or no answer within the
 *       timeout (unrooted phone, or the prompt was never answered).</li>
 * </ul>
 */
final class RootHelper {

    enum State {
        UNKNOWN,
        GRANTED,
        DENIED,
        NO_ROOT
    }

    /** How long to wait for Magisk to answer before treating it as "no root". */
    private static final long TIMEOUT_MS = 9000L;

    private RootHelper() {
    }

    /** Runs {@code su -c id} with a timeout and classifies the outcome. */
    static State check() {
        Process process = null;
        try {
            process = Runtime.getRuntime().exec(new String[]{"su", "-c", "id"});
        } catch (IOException e) {
            // No su binary on PATH: the phone is simply not rooted.
            return State.NO_ROOT;
        }
        try {
            if (!process.waitFor(TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                process.destroy();
                // No feedback (no prompt shown, or the user is still deciding).
                return State.NO_ROOT;
            }
            int code = process.exitValue();
            String output = readAll(process);
            if (code == 0 && output.contains("uid=0")) {
                return State.GRANTED;
            }
            if (code == 0) {
                // su answered but without root: treat as missing capability.
                return State.NO_ROOT;
            }
            return State.DENIED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return State.NO_ROOT;
        } finally {
            if (process != null) {
                process.destroy();
            }
        }
    }

    private static String readAll(Process process) {
        StringBuilder out = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                out.append(line).append('\n');
            }
        } catch (IOException ignored) {
        }
        return out.toString();
    }
}
