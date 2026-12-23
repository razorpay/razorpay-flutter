package com.razorpay.razorpay_flutter;

import android.app.Activity;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.razorpay.Checkout;
import com.razorpay.CheckoutActivity;
import com.razorpay.EventCallback;
import com.razorpay.ExternalWalletListener;
import com.razorpay.PaymentData;
import com.razorpay.PaymentResultWithDataListener;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Queue;

import io.flutter.plugin.common.EventChannel;
import io.flutter.plugin.common.MethodChannel.Result;
import io.flutter.plugin.common.PluginRegistry.ActivityResultListener;

public class RazorpayDelegate implements ActivityResultListener, ExternalWalletListener, PaymentResultWithDataListener, EventCallback {

    private Activity activity;
    // Newest first: checkouts stack, so the last one opened finishes first.
    private final Deque<Result> pendingResults = new ArrayDeque<>();
    // Replies that arrived with no open() call waiting, kept for resync.
    private final Queue<Map<String, Object>> pendingReplies = new ArrayDeque<>();
    private final Runnable onReplyPending;

    // Response codes for communicating with plugin
    private static final int CODE_PAYMENT_SUCCESS = 0;
    private static final int CODE_PAYMENT_ERROR = 1;
    private static final int CODE_PAYMENT_EXTERNAL_WALLET = 2;

    // Payment error codes for communicating with plugin
    private static final int NETWORK_ERROR = 0;
    private static final int INVALID_OPTIONS = 1;
    private static final int PAYMENT_CANCELLED = 2;
    private static final int TLS_ERROR = 3;
    private static final int INCOMPATIBLE_PLUGIN = 4;
    private static final int UNKNOWN_ERROR = 100;
    private static final String TAG = "RazorpayFlutter";

    private String packageName;
    private EventChannel.EventSink merchantEventSink;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    RazorpayDelegate(Runnable onReplyPending) {
        this.onReplyPending = onReplyPending;
    }

    void setActivity(Activity activity) {
        this.activity = activity;
    }

    void setPackageName(String packageName){
        this.packageName = packageName;
    }

    void setMerchantEventSink(EventChannel.EventSink sink) {
        this.merchantEventSink = sink;
    }

    void subscribeToAnalyticsEvents(List<String> events, Result result) {
        try {
            Checkout checkout = Checkout.getInstance(activity);
            checkout.setEventCallback(this);
            if (events != null && !events.isEmpty()) {
                Method setSubscribed = Checkout.class.getDeclaredMethod("setSubscribedAnalyticsEvents", ArrayList.class);
                setSubscribed.setAccessible(true);
                setSubscribed.invoke(checkout, new ArrayList<>(events));
              }
        } catch (Exception e) {
            Log.w(TAG, "Failed to subscribe to analytics events: " + e.getMessage());
        }
        if (result != null) {
            result.success(null);
        }
    }

    void openCheckout(Map<String, Object> arguments, Result result) {
        JSONObject options = new JSONObject(arguments);
        if (activity.getPackageName().equalsIgnoreCase(packageName)){
            Intent intent = new Intent(activity, CheckoutActivity.class);
            intent.putExtra("OPTIONS", options.toString());
            intent.putExtra("FRAMEWORK", "flutter");
            activity.startActivityForResult(intent, Checkout.RZP_REQUEST_CODE);
            pendingResults.push(result);
        }
     }

    @Override
    public void onEvent(String payloadJson) {
        if (merchantEventSink == null) {
            return;
        }
        mainHandler.post(() -> {
            if (merchantEventSink != null) {
                merchantEventSink.success(payloadJson);
            }
        });
    }

    private void sendReply(Map<String, Object> data) {
        Result result = pendingResults.poll();
        if (result == null) {
            pendingReplies.add(data);
            onReplyPending.run();
            return;
        }
        result.success(data);
    }

    public void resync(Result result) {
        result.success(pendingReplies.poll());
    }

    /** Flutter's codec rejects org.json types, so nested values become maps, lists and null. */
    private static Object toChannelValue(Object value) {
        if (value instanceof JSONObject) {
            JSONObject json = (JSONObject) value;
            Map<String, Object> map = new HashMap<>();
            Iterator<String> keys = json.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                map.put(key, toChannelValue(json.opt(key)));
            }
            return map;
        }
        if (value instanceof JSONArray) {
            JSONArray json = (JSONArray) value;
            List<Object> list = new ArrayList<>();
            for (int i = 0; i < json.length(); i++) {
                list.add(toChannelValue(json.opt(i)));
            }
            return list;
        }
        return JSONObject.NULL.equals(value) ? null : value;
    }

    private static int translateRzpPaymentError(int errorCode) {
        switch (errorCode) {
            case Checkout.NETWORK_ERROR:
                return NETWORK_ERROR;
            case Checkout.INVALID_OPTIONS:
                return INVALID_OPTIONS;
            case Checkout.PAYMENT_CANCELED:
                return PAYMENT_CANCELLED;
            case Checkout.TLS_ERROR:
                return TLS_ERROR;
            case Checkout.INCOMPATIBLE_PLUGIN:
                return INCOMPATIBLE_PLUGIN;
            default:
                return UNKNOWN_ERROR;
        }
    }

    @Override
    public void onPaymentError(int code, String message, PaymentData paymentData) {
        Map<String, Object> reply = new HashMap<>();
        reply.put("type", CODE_PAYMENT_ERROR);
        Map<String, Object> data = new HashMap<>();
        data.put("code", translateRzpPaymentError(code));
        try {
            JSONObject response = new JSONObject(message);
            JSONObject errorObj = response.getJSONObject("error");
            data.put("message", errorObj.optString("description", ""));
            JSONObject metadata = errorObj.optJSONObject("metadata");
            Map<String, String> metadataHash = new HashMap<>();
            if (metadata != null) {
                Iterator<String> metaKeys = metadata.keys();
                while (metaKeys.hasNext()) {
                    String key = metaKeys.next();
                    metadataHash.put(key, metadata.getString(key));
                }
            }
            errorObj.remove("metadata");
            Map<String, Object> resp = new HashMap<>();
            Iterator<String> keys = errorObj.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                resp.put(key, toChannelValue(errorObj.get(key)));
            }
            resp.put("metadata", metadataHash);
            resp.put("email", paymentData != null ? paymentData.getUserEmail() : null);
            resp.put("contact", paymentData != null ? paymentData.getUserContact() : null);
            data.put("responseBody", resp);
        } catch (Exception e) {
            data.put("message", message);
            Map<String, Object> resp = new HashMap<>();
            resp.put("description", message);
            data.put("responseBody", resp);
        }
        reply.put("data", data);
        sendReply(reply);
    }

    @Override
    public void onPaymentSuccess(String paymentId, PaymentData paymentData) {
        Map<String, Object> reply = new HashMap<>();
        reply.put("type", CODE_PAYMENT_SUCCESS);

        Map<String, Object> data = new HashMap<>();
        data.put("razorpay_payment_id", paymentData != null ? paymentData.getPaymentId() : paymentId);
        if (paymentData != null) {
            data.put("razorpay_order_id", paymentData.getOrderId());
            data.put("razorpay_signature", paymentData.getSignature());
            JSONObject extra = paymentData.getData();
            if (extra != null && extra.has("razorpay_subscription_id")) {
                data.put("razorpay_subscription_id", extra.optString("razorpay_subscription_id"));
            }
        }
        reply.put("data", data);
        sendReply(reply);
    }

    @Override
    public boolean onActivityResult(int requestCode, int resultCode, Intent data) {
        try{
            Method merchantActivityResult = Checkout.class.getMethod("merchantActivityResult", Activity.class, Integer.class, Integer.class, Intent.class, PaymentResultWithDataListener.class, ExternalWalletListener.class);
            merchantActivityResult.invoke(null,activity, requestCode, resultCode, data, this, this);
        }catch (Exception e){
            Checkout.handleActivityResult(activity, requestCode, resultCode, data, this, this);
        }
        return true;
    }

    @Override
    public void onExternalWalletSelected(String walletName, PaymentData paymentData) {
        Map<String, Object> reply = new HashMap<>();
        reply.put("type", CODE_PAYMENT_EXTERNAL_WALLET);

        Map<String, Object> data = new HashMap<>();
        data.put("external_wallet", walletName);
        reply.put("data", data);

        sendReply(reply);
    }

}
