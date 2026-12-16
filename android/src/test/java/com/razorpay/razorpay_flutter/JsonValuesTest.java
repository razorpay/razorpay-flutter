package com.razorpay.razorpay_flutter;

import static org.junit.Assert.assertEquals;

import org.json.JSONObject;
import org.junit.Test;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import io.flutter.plugin.common.StandardMessageCodec;

public class JsonValuesTest {

    @Test
    public void nestedErrorSurvivesTheMessageCodec() throws Exception {
        JSONObject error = new JSONObject("{"
            + "\"code\":\"BAD_REQUEST_ERROR\","
            + "\"field\":null,"
            + "\"reason\":{\"code\":\"cancelled\",\"retry\":false},"
            + "\"actions\":[{\"type\":\"retry\",\"after\":null},[1,2]]"
            + "}");

        Map<String, Object> reason = new HashMap<>();
        reason.put("code", "cancelled");
        reason.put("retry", false);
        Map<String, Object> action = new HashMap<>();
        action.put("type", "retry");
        action.put("after", null);
        Map<String, Object> expected = new HashMap<>();
        expected.put("code", "BAD_REQUEST_ERROR");
        expected.put("field", null);
        expected.put("reason", reason);
        expected.put("actions", Arrays.asList(action, Arrays.asList(1, 2)));

        assertEquals(expected, sendToDart(JsonValues.toCodecValue(error)));
    }

    @Test
    public void emptyContainersAreKept() throws Exception {
        assertEquals(Collections.emptyMap(), sendToDart(JsonValues.toCodecValue(new JSONObject())));
    }

    private static Object sendToDart(Object value) {
        ByteBuffer message = StandardMessageCodec.INSTANCE.encodeMessage(value);
        message.flip();
        return StandardMessageCodec.INSTANCE.decodeMessage(message);
    }
}
