package com.youfly.androidbridge;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import org.json.JSONObject;

/**
 * Event-driven WeChat notification forwarding (replaces ADB polling).
 * Only com.tencent.mm; posts {type:"wechat_notify", title, text, when}
 * to ai-agent receiver, which assigns seq/binding and forwards to hub.
 */
public class NotifyListener extends NotificationListenerService {
    private static final String TAG = "AndroidBridge";
    private static final String WECHAT = "com.tencent.mm";

    @Override
    public void onListenerConnected() {
        Log.i(TAG, "notify listener connected");
        try {
            JSONObject body = new JSONObject();
            body.put("type", "bridge_hello");
            body.put("what", "notify");
            Poster.post(this, body);
        } catch (Exception ignored) {}
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || !WECHAT.equals(sbn.getPackageName())) return;
        Notification n = sbn.getNotification();
        if (n == null) return;
        Bundle ex = n.extras;
        String title = str(ex, Notification.EXTRA_TITLE);
        String text = str(ex, Notification.EXTRA_TEXT);
        if (text == null) text = str(ex, Notification.EXTRA_BIG_TEXT);
        if (title == null && text == null) return;
        try {
            JSONObject body = new JSONObject();
            body.put("type", "wechat_notify");
            body.put("title", title == null ? "" : title);
            body.put("text", text == null ? "" : text);
            body.put("when", sbn.getPostTime());
            Poster.post(this, body);
        } catch (Exception e) {
            Log.w(TAG, "notify build failed: " + e.getMessage());
        }
    }

    private static String str(Bundle ex, String key) {
        if (ex == null) return null;
        CharSequence cs = ex.getCharSequence(key);
        return cs == null ? null : cs.toString();
    }
}
