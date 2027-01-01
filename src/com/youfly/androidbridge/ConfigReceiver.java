package com.youfly.androidbridge;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import org.json.JSONObject;

/** ADB control: CONFIG sets endpoint URL, DUMP_TREE requests a tree dump. */
public class ConfigReceiver extends BroadcastReceiver {
    private static final String TAG = "AndroidBridge";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if ("com.youfly.androidbridge.CONFIG".equals(action)) {
            String url = intent.getStringExtra("url");
            if (url != null && !url.isEmpty()) {
                Config.setUrl(context, url);
                Log.i(TAG, "config url set");
            }
            try {
                JSONObject body = new JSONObject();
                body.put("type", "bridge_hello");
                body.put("what", "config");
                Poster.post(context, body);
            } catch (Exception ignored) {}
        } else if ("com.youfly.androidbridge.START".equals(action)) {
            context.startForegroundService(
                    new Intent(context, CommandService.class));
        } else if ("com.youfly.androidbridge.DUMP_TREE".equals(action)) {
            if (TreeService.instance != null) {
                TreeService.instance.dumpTree();
            } else {
                Log.w(TAG, "dump requested but tree service not running");
                try {
                    JSONObject body = new JSONObject();
                    body.put("type", "tree_dump");
                    body.put("pkg", "");
                    body.put("nodes", new org.json.JSONArray());
                    body.put("error", "tree service not running");
                    Poster.post(context, body);
                } catch (Exception ignored) {}
            }
        }
    }
}
