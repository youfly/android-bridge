package com.youfly.androidbridge;

import android.content.Context;
import android.content.SharedPreferences;

/** Shared config: notify endpoint URL on ai-agent (LAN). */
public class Config {
    private static final String PREFS = "bridge";
    public static final String DEFAULT_URL = "http://192.168.2.2:8788/notify";

    public static String url(Context ctx) {
        return prefs(ctx).getString("url", DEFAULT_URL);
    }

    public static void setUrl(Context ctx, String url) {
        prefs(ctx).edit().putString("url", url).apply();
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
