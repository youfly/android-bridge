package com.youfly.androidbridge;

import android.content.Context;
import android.util.Log;

import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Fire-and-forget JSON POST to ai-agent receiver, with one retry. */
public class Poster {
    private static final String TAG = "AndroidBridge";

    public static void post(final Context ctx, final JSONObject body) {
        new Thread(() -> {
            for (int attempt = 0; attempt < 2; attempt++) {
                try {
                    HttpURLConnection c = (HttpURLConnection)
                            new URL(Config.url(ctx)).openConnection();
                    c.setConnectTimeout(5000);
                    c.setReadTimeout(5000);
                    c.setRequestMethod("POST");
                    c.setRequestProperty("Content-Type", "application/json");
                    c.setDoOutput(true);
                    byte[] data = body.toString().getBytes(StandardCharsets.UTF_8);
                    try (OutputStream os = c.getOutputStream()) {
                        os.write(data);
                    }
                    int code = c.getResponseCode();
                    Log.i(TAG, "post " + body.optString("type") + " -> " + code);
                    if (code >= 200 && code < 300) return;
                } catch (Exception e) {
                    Log.w(TAG, "post failed: " + e.getMessage());
                }
                try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
            }
        }).start();
    }
}
