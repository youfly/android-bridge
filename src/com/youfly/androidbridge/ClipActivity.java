package com.youfly.androidbridge;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.util.Base64;

import java.nio.charset.StandardCharsets;

/** Clipboard writer (from clip-helper): writes base64 text on window focus. */
public class ClipActivity extends Activity {
    private boolean done = false;

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus || done) return;
        done = true;
        String b64 = getIntent() != null
                ? getIntent().getStringExtra("text_b64") : null;
        if (b64 != null && !b64.isEmpty()) {
            try {
                String text = new String(
                        Base64.decode(b64, Base64.DEFAULT),
                        StandardCharsets.UTF_8);
                ClipboardManager cm = (ClipboardManager)
                        getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("", text));
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        finish();
    }
}
