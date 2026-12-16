package com.razorpay.razorpay_flutter;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Converts org.json values into ones Flutter's message codec can send to Dart. */
final class JsonValues {

    private JsonValues() {
    }

    /**
     * Returns objects as maps and arrays as lists, at any depth, and JSON null as null. Other
     * values are returned as they are. The codec throws on JSONObject and JSONArray.
     */
    static Object toCodecValue(Object value) {
        if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            Map<String, Object> map = new HashMap<>();
            Iterator<String> keys = object.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                map.put(key, toCodecValue(object.opt(key)));
            }
            return map;
        }
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            List<Object> list = new ArrayList<>();
            for (int i = 0; i < array.length(); i++) {
                list.add(toCodecValue(array.opt(i)));
            }
            return list;
        }
        return value == JSONObject.NULL ? null : value;
    }
}
