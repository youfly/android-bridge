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

    /** Reject URLs with userinfo (@), non-ASCII or spaces: a stray paste
     *  into the settings field once corrupted the address this way. */
    public static boolean validUrl(String url) {
        if (url == null) return false;
        if (!url.startsWith("http://") && !url.startsWith("https://"))
            return false;
        for (int i = 0; i < url.length(); i++) {
            char c = url.charAt(i);
            if (c < 33 || c > 126 || c == '@') return false;
        }
        return true;
    }

    public static void setUrl(Context ctx, String url) {
        if (!validUrl(url)) return;
        prefs(ctx).edit().putString("url", url).apply();
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
