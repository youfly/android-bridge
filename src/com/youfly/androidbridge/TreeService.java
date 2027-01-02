package com.youfly.androidbridge;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Bitmap;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Build;
import android.util.Base64;
import android.util.Log;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.ArrayDeque;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Accessibility control channel (ADB replacement):
 * - dumpTree(): element tree (WeChat exposes none, kept for other apps)
 * - tap/swipe: dispatchGesture blind coordinates
 * - global: HOME / BACK
 * - screenshot(): accessibility takeScreenshot -> base64 JPEG post
 * - wake(): wake lock + dismiss keyguard via global action fallback
 */
public class TreeService extends AccessibilityService {
    private static final String TAG = "AndroidBridge";
    public static TreeService instance;
    private volatile String lastWindow = "";

    @Override
    protected void onServiceConnected() {
        instance = this;
        Log.i(TAG, "tree service connected");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType()
                == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && event.getPackageName() != null
                && !event.getPackageName().toString()
                        .startsWith("com.android.systemui")
                && !event.getPackageName().toString()
                        .contains("inputmethod")) {
            lastWindow = event.getPackageName() + "/"
                    + event.getClassName();
        }
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    public boolean tap(int x, int y) {
        return gesture(x, y, x, y, 80);
    }

    public boolean longPress(int x, int y) {
        return gesture(x, y, x, y, 900);
    }

    public boolean swipe(int x1, int y1, int x2, int y2, int ms) {
        return gesture(x1, y1, x2, y2, ms);
    }

    private boolean gesture(int x1, int y1, int x2, int y2, int ms) {
        Path path = new Path();
        path.moveTo(x1, y1);
        path.lineTo(x2, y2);
        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, ms))
                .build();
        final CountDownLatch latch = new CountDownLatch(1);
        final boolean[] ok = {false};
        boolean dispatched = dispatchGesture(g,
                new GestureResultCallback() {
                    @Override
                    public void onCompleted(GestureDescription d) {
                        ok[0] = true;
                        latch.countDown();
                    }

                    @Override
                    public void onCancelled(GestureDescription d) {
                        latch.countDown();
                    }
                }, null);
        if (!dispatched) return false;
        try {
            latch.await(3, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
        }
        return ok[0];
    }

    public boolean setClipboard(String b64) {
        try {
            String text = new String(android.util.Base64.decode(
                    b64, android.util.Base64.DEFAULT),
                    java.nio.charset.StandardCharsets.UTF_8);
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager)
                            getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("", text));
            android.content.ClipData back = cm.getPrimaryClip();
            return back != null && back.getItemCount() > 0
                    && text.equals(String.valueOf(
                            back.getItemAt(0).getText()));
        } catch (Exception e) {
            return false;
        }
    }

    public boolean setTextFocused(String b64) {
        try {
            String text = new String(android.util.Base64.decode(
                    b64, android.util.Base64.DEFAULT),
                    java.nio.charset.StandardCharsets.UTF_8);
            AccessibilityNodeInfo node = findFocus(
                    AccessibilityNodeInfo.FOCUS_INPUT);
            if (node == null) {
                AccessibilityNodeInfo root = getRootInActiveWindow();
                if (root != null) {
                    java.util.ArrayDeque<AccessibilityNodeInfo> q =
                            new java.util.ArrayDeque<>();
                    q.add(root);
                    while (!q.isEmpty() && node == null) {
                        AccessibilityNodeInfo n = q.poll();
                        if (n.isEditable()) node = n;
                        for (int i = 0; i < n.getChildCount(); i++) {
                            AccessibilityNodeInfo c = n.getChild(i);
                            if (c != null) q.add(c);
                        }
                    }
                }
            }
            if (node == null) return false;
            android.os.Bundle args = new android.os.Bundle();
            args.putCharSequence(
                    AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                    text);
            return node.performAction(
                    AccessibilityNodeInfo.ACTION_SET_TEXT, args);
        } catch (Exception e) {
            return false;
        }
    }

    public boolean pasteFocused() {
        AccessibilityNodeInfo node = findFocus(
                AccessibilityNodeInfo.FOCUS_INPUT);
        if (node == null) return false;
        return node.performAction(AccessibilityNodeInfo.ACTION_PASTE);
    }

    public boolean global(String action) {
        if ("home".equals(action)) {
            return performGlobalAction(GLOBAL_ACTION_HOME);
        } else if ("back".equals(action)) {
            return performGlobalAction(GLOBAL_ACTION_BACK);
        } else if ("lock".equals(action)) {
            return performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
        }
        return false;
    }

    /** Foreground package/class per window, newline joined. */
    public String foreground() {
        StringBuilder sb = new StringBuilder();
        for (android.view.accessibility.AccessibilityWindowInfo w
                : getWindows()) {
            AccessibilityNodeInfo root = w.getRoot();
            if (root == null) continue;
            sb.append(root.getPackageName()).append("/")
                    .append(root.getClassName()).append("\n");
        }
        sb.append(lastWindow).append("\n");
        return sb.toString();
    }

    public void screenshot(final String id) {
        if (Build.VERSION.SDK_INT < 30) {
            postResult(id, false, "screenshot unsupported");
            return;
        }
        takeScreenshot(Display.DEFAULT_DISPLAY, getMainExecutor(),
                new TakeScreenshotCallback() {
                    @Override
                    public void onSuccess(ScreenshotResult result) {
                        try {
                            Bitmap bmp = Bitmap.wrapHardwareBuffer(
                                    result.getHardwareBuffer(),
                                    result.getColorSpace());
                            Bitmap copy = bmp.copy(Bitmap.Config.ARGB_8888, false);
                            ByteArrayOutputStream out = new ByteArrayOutputStream();
                            copy.compress(Bitmap.CompressFormat.JPEG, 80, out);
                            JSONObject body = new JSONObject();
                            body.put("type", "screenshot");
                            body.put("id", id);
                            body.put("jpeg_b64", Base64.encodeToString(
                                    out.toByteArray(), Base64.NO_WRAP));
                            Poster.post(TreeService.this, body);
                        } catch (Exception e) {
                            postResult(id, false, "screenshot encode: "
                                    + e.getMessage());
                        }
                    }

                    @Override
                    public void onFailure(int errorCode) {
                        postResult(id, false, "screenshot error " + errorCode);
                    }
                });
    }

    public interface BitmapCallback {
        void onBitmap(Bitmap bmp);
    }

    public void screenshotBitmap(BitmapCallback cb) {
        if (Build.VERSION.SDK_INT < 30) { cb.onBitmap(null); return; }
        takeScreenshot(Display.DEFAULT_DISPLAY, getMainExecutor(),
                new TakeScreenshotCallback() {
                    @Override
                    public void onSuccess(ScreenshotResult result) {
                        try {
                            Bitmap bmp = Bitmap.wrapHardwareBuffer(
                                    result.getHardwareBuffer(),
                                    result.getColorSpace());
                            cb.onBitmap(bmp.copy(
                                    Bitmap.Config.ARGB_8888, false));
                        } catch (Exception e) {
                            cb.onBitmap(null);
                        }
                    }

                    @Override
                    public void onFailure(int errorCode) {
                        cb.onBitmap(null);
                    }
                });
    }

    public void ocrFind(String id, String word, boolean tapIt) {
        screenshotBitmap(bmp -> {
            if (bmp == null) { postResult(id, false, "screenshot fail"); return; }
            Ocr.recognize(bmp, hits -> {
                Ocr.Hit hit = Ocr.find(hits, word);
                try {
                    JSONObject body = Ocr.resultJson(id, hit != null,
                            hit != null ? "found" : "not found");
                    if (hit != null) {
                        body.put("x", hit.x);
                        body.put("y", hit.y);
                        if (tapIt) {
                            new Thread(() -> tap(hit.x, hit.y)).start();
                        }
                    }
                    Poster.post(this, body);
                } catch (Exception ignored) {}
            });
        });
    }

    public void ocrTexts(String id, int[] region) {
        screenshotBitmap(bmp -> {
            if (bmp == null) { postResult(id, false, "screenshot fail"); return; }
            Bitmap use = bmp;
            int offX = 0, offY = 0;
            if (region != null && region.length == 4) {
                int x = Math.max(0, region[0]);
                int y = Math.max(0, region[1]);
                int w = Math.min(region[2], bmp.getWidth()) - x;
                int h = Math.min(region[3], bmp.getHeight()) - y;
                if (w > 0 && h > 0) {
                    use = Bitmap.createBitmap(bmp, x, y, w, h);
                    offX = x; offY = y;
                }
            }
            final int fx = offX, fy = offY;
            Ocr.recognize(use, hits -> {
                for (Ocr.Hit hit : hits) { hit.x += fx; hit.y += fy; }
                try {
                    JSONObject body = Ocr.resultJson(id, true, "texts");
                    body.put("hits", Ocr.hitsJson(hits));
                    Poster.post(this, body);
                } catch (Exception ignored) {}
            });
        });
    }

    public void waitText(String id, String word, int timeoutSec) {
        new Thread(() -> {
            long deadline = System.currentTimeMillis()
                    + timeoutSec * 1000L;
            while (System.currentTimeMillis() < deadline) {
                final java.util.concurrent.CountDownLatch latch =
                        new java.util.concurrent.CountDownLatch(1);
                final boolean[] found = {false};
                screenshotBitmap(bmp -> {
                    if (bmp == null) { latch.countDown(); return; }
                    Ocr.recognize(bmp, hits -> {
                        found[0] = Ocr.find(hits, word) != null;
                        latch.countDown();
                    });
                });
                try { latch.await(5, TimeUnit.SECONDS); }
                catch (InterruptedException ignored) {}
                if (found[0]) { postResult(id, true, "found"); return; }
                try { Thread.sleep(800); }
                catch (InterruptedException ignored) {}
            }
            postResult(id, false, "timeout");
        }).start();
    }

    public void postResult(String id, boolean ok, String msg) {
        try {
            JSONObject body = new JSONObject();
            body.put("type", "cmd_result");
            body.put("id", id);
            body.put("ok", ok);
            body.put("msg", msg);
            Poster.post(this, body);
        } catch (Exception ignored) {
        }
    }

    public void dumpTree() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        try {
            JSONObject body = new JSONObject();
            body.put("type", "tree_dump");
            JSONArray nodes = new JSONArray();
            String pkg = "";
            if (root != null) {
                pkg = root.getPackageName() == null
                        ? "" : root.getPackageName().toString();
                ArrayDeque<AccessibilityNodeInfo> q = new ArrayDeque<>();
                q.add(root);
                int count = 0;
                while (!q.isEmpty() && count < 500) {
                    AccessibilityNodeInfo node = q.poll();
                    count++;
                    CharSequence text = node.getText();
                    CharSequence desc = node.getContentDescription();
                    if ((text != null && text.length() > 0)
                            || (desc != null && desc.length() > 0)) {
                        Rect r = new Rect();
                        node.getBoundsInScreen(r);
                        JSONObject o = new JSONObject();
                        o.put("text", text == null ? "" : text.toString());
                        o.put("desc", desc == null ? "" : desc.toString());
                        o.put("bounds", r.left + "," + r.top + ","
                                + r.right + "," + r.bottom);
                        o.put("clickable", node.isClickable());
                        nodes.put(o);
                    }
                    for (int i = 0; i < node.getChildCount(); i++) {
                        AccessibilityNodeInfo child = node.getChild(i);
                        if (child != null) q.add(child);
                    }
                }
            }
            body.put("pkg", pkg);
            body.put("nodes", nodes);
            Poster.post(this, body);
        } catch (Exception e) {
            Log.w(TAG, "dump failed: " + e.getMessage());
        }
    }
}
