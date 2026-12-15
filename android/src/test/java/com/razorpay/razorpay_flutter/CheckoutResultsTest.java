package com.razorpay.razorpay_flutter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import io.flutter.plugin.common.MethodChannel.Result;

public class CheckoutResultsTest {

    private static final Map<String, Object> SUCCESS = Collections.singletonMap("type", 0);
    private static final Map<String, Object> CANCELLED = Collections.singletonMap("type", 1);

    private int announcements = 0;
    private final CheckoutResults results = new CheckoutResults(() -> announcements++);

    @Test
    public void deliversToTheWaitingCall() {
        FakeResult call = new FakeResult();
        results.await(call);

        results.deliver(SUCCESS);

        assertEquals(Collections.singletonList(SUCCESS), call.replies);
        assertEquals(0, announcements);
        assertNull(results.takeUndelivered());
    }

    @Test
    public void deliversPaymentMadeAfterASecondCheckoutWasCancelled() {
        FakeResult first = new FakeResult();
        FakeResult second = new FakeResult();
        results.await(first);
        results.await(second);

        results.deliver(CANCELLED);
        results.deliver(SUCCESS);

        assertEquals(Collections.singletonList(CANCELLED), second.replies);
        assertEquals(Collections.singletonList(SUCCESS), first.replies);
    }

    @Test
    public void announcesAndKeepsResultsNobodyIsWaitingFor() {
        results.deliver(SUCCESS);
        results.deliver(CANCELLED);

        assertEquals(2, announcements);
        assertEquals(Arrays.asList(SUCCESS, CANCELLED),
            Arrays.asList(results.takeUndelivered(), results.takeUndelivered()));
        assertNull(results.takeUndelivered());
    }

    /** Like the real one, rejects a second reply. */
    private static final class FakeResult implements Result {
        final List<Object> replies = new ArrayList<>();

        @Override
        public void success(Object reply) {
            if (!replies.isEmpty()) {
                throw new IllegalStateException("Reply already submitted");
            }
            replies.add(reply);
        }

        @Override
        public void error(String code, String message, Object details) {
            throw new AssertionError(code);
        }

        @Override
        public void notImplemented() {
            throw new AssertionError("notImplemented");
        }
    }
}
