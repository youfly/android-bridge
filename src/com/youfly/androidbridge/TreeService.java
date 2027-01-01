package com.youfly.androidbridge;

import android.accessibilityservice.AccessibilityService;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayDeque;

/**
 * Accessibility element-tree reader. On DUMP_TREE broadcast, walks the
 * active window and posts visible texts + bounds to ai-agent receiver
 * as {type:"tree_dump", pkg, nodes:[{text,desc,bounds}]}.
 * Read-only: no clicks, no gestures in v1.
 */
public class TreeService extends AccessibilityService {
    private static final String TAG = "AndroidBridge";
    public static TreeService instance;

    @Override
    protected void onServiceConnected() {
        instance = this;
        Log.i(TAG, "tree service connected");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // passive: only dump on demand
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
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
                        android.graphics.Rect r = new android.graphics.Rect();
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
