package com.razorpay.razorpay_flutter;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Queue;

import io.flutter.plugin.common.MethodChannel.Result;

/**
 * Matches checkout results with the Dart calls waiting for them.
 *
 * Owned by the plugin, not by {@link RazorpayDelegate}: Android can destroy and recreate the
 * activity while the customer is paying in another app, and the delegate is replaced with it.
 * Must only be used from the main thread.
 */
final class CheckoutResults {

    private final Runnable onUndelivered;
    // Newest first: checkouts stack on top of each other, so the last one opened finishes first.
    private final Deque<Result> waiting = new ArrayDeque<>();
    private final Queue<Map<String, Object>> undelivered = new ArrayDeque<>();

    /**
     * @param onUndelivered called when a result arrives that no Dart call is waiting for, so that
     *                      Dart can be told to collect it with {@link #takeUndelivered()}
     */
    CheckoutResults(Runnable onUndelivered) {
        this.onUndelivered = onUndelivered;
    }

    void await(Result result) {
        waiting.push(result);
    }

    void deliver(Map<String, Object> reply) {
        Result result = waiting.poll();
        if (result != null) {
            result.success(reply);
            return;
        }
        undelivered.add(reply);
        onUndelivered.run();
    }

    /** Returns the oldest undelivered result and forgets it, or null if there is none. */
    Map<String, Object> takeUndelivered() {
        return undelivered.poll();
    }
}
