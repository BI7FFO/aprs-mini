package com.dsh.aprsmini;

import android.content.SharedPreferences;
import android.os.Handler;

/**
 * Delayed-send state machine for the compose page.
 *
 * <p>Press send, get a countdown during which the button turns into "撤回", then
 * the packet goes out. Leaving the activity withdraws the pending message: the
 * addressee and body are stored as a draft and refilled next launch, so nothing
 * is silently dropped and nothing is silently sent.
 *
 * <p>All view updates go through {@link Host}, which keeps the timing rules
 * testable by reading and out of the activity.
 */
final class PendingMessageController {

    interface Host {
        void onComposingStateChanged(boolean pending, int remainingSeconds);

        void onDispatch(String to, String body, boolean useNetwork, boolean useAudio,
                        String messageId);

        void onWithdrawn(String to, String body);

        void onStatus(String text);

        void onDraftRestored();
    }

    private final Handler main;
    private final SharedPreferences prefs;
    private final Host host;

    private Runnable sendTask;
    private Runnable countdownTask;
    private String to;
    private String text;
    private String messageId;
    private boolean useNetwork;
    private boolean useAudio;
    private int remaining;

    PendingMessageController(Handler main, SharedPreferences prefs, Host host) {
        this.main = main;
        this.prefs = prefs;
        this.host = host;
    }

    boolean hasPending() {
        return sendTask != null;
    }

    /** Starts the countdown. Returns false when a countdown is already running. */
    boolean start(String to, String text, String messageId, boolean useNetwork,
                  boolean useAudio, int seconds) {
        if (sendTask != null) {
            return false;
        }
        this.to = to;
        this.text = text;
        this.messageId = messageId;
        this.useNetwork = useNetwork;
        this.useAudio = useAudio;
        this.remaining = seconds;

        sendTask = () -> {
            if (sendTask == null) {
                return;
            }
            String pendingTo = this.to;
            String pendingText = this.text;
            String pendingId = this.messageId;
            boolean pendingNetwork = this.useNetwork;
            boolean pendingAudio = this.useAudio;
            Runnable countdown = countdownTask;
            clearState();
            if (countdown != null) {
                main.removeCallbacks(countdown);
            }
            host.onComposingStateChanged(false, 0);
            host.onDispatch(pendingTo, pendingText, pendingNetwork, pendingAudio, pendingId);
        };

        countdownTask = new Runnable() {
            @Override
            public void run() {
                if (sendTask == null) {
                    return;
                }
                if (remaining > 0) {
                    remaining--;
                    host.onComposingStateChanged(true, remaining);
                    if (remaining > 0) {
                        main.postDelayed(this, 1000L);
                    }
                }
            }
        };

        host.onComposingStateChanged(true, remaining);
        main.postDelayed(sendTask, seconds * 1000L);
        main.postDelayed(countdownTask, 1000L);
        return true;
    }

    /** User pressed "撤回": cancel and put the text back into the fields. */
    void undo() {
        if (sendTask == null) {
            return;
        }
        main.removeCallbacks(sendTask);
        if (countdownTask != null) {
            main.removeCallbacks(countdownTask);
        }
        String pendingTo = to;
        String pendingText = text;
        clearState();
        host.onComposingStateChanged(false, 0);
        host.onWithdrawn(pendingTo == null ? "" : pendingTo,
                pendingText == null ? "" : pendingText);
        host.onStatus("已撤回，未发送。");
    }

    /**
     * Leaving the activity withdraws instead of cancelling: the draft keeps the
     * addressee and body so they reappear on the next launch.
     */
    void withdrawOnExit() {
        boolean hadPending = sendTask != null;
        String pendingTo = to;
        String pendingText = text;
        if (sendTask != null) {
            main.removeCallbacks(sendTask);
        }
        if (countdownTask != null) {
            main.removeCallbacks(countdownTask);
        }
        clearState();
        if (hadPending) {
            Prefs.stashMessageDraft(prefs, pendingTo, pendingText);
        }
    }

    /**
     * Leaving the foreground withdraws the pending send right away: the
     * addressee and body go back into the fields and into the draft.
     */
    void withdrawToBackground() {
        boolean hadPending = sendTask != null;
        String pendingTo = to;
        String pendingText = text;
        if (sendTask != null) {
            main.removeCallbacks(sendTask);
        }
        if (countdownTask != null) {
            main.removeCallbacks(countdownTask);
        }
        clearState();
        if (!hadPending) {
            return;
        }
        Prefs.stashMessageDraft(prefs, pendingTo, pendingText);
        host.onComposingStateChanged(false, 0);
        host.onWithdrawn(pendingTo == null ? "" : pendingTo,
                pendingText == null ? "" : pendingText);
        host.onStatus("已切到后台，延迟发送已撤回并回填。");
    }

    /** Refills the compose fields from a draft left by a withdrawn send. */
    boolean restoreDraft() {
        String draftTo = Prefs.messageDraftTo(prefs);
        String draftText = Prefs.messageDraftText(prefs);
        if (draftTo.isEmpty() && draftText.isEmpty()) {
            return false;
        }
        Prefs.clearMessageDraft(prefs);
        host.onWithdrawn(draftTo, draftText);
        host.onDraftRestored();
        host.onStatus("上次退出时未发出的消息已撤回并回填，可修改后重新发送。");
        return true;
    }

    private void clearState() {
        sendTask = null;
        countdownTask = null;
        to = null;
        text = null;
        messageId = null;
        useNetwork = false;
        useAudio = false;
        remaining = 0;
    }
}
