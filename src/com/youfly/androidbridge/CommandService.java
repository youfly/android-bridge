package com.youfly.androidbridge;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Foreground service holding an SSE long connection to ai-agent.
 * GET {base}/stream pushes {id, action, ...}; reconnects on drop. Actions:
 * tap{x,y} swipe{x1,y1,x2,y2,ms} longpress{x,y} global{what}
 * screenshot launch{pkg} clip{text_b64} wake
 * Results posted back as cmd_result / screenshot.
 */
public class CommandService extends Service {
    private static final String TAG = "AndroidBridge";
    private volatile boolean running = false;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        running = false;
        super.onDestroy();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(1, buildNotification());
        if (!running) {
            running = true;
            new Thread(this::streamLoop).start();
        }
        return START_STICKY;
    }

    private Notification buildNotification() {
        NotificationManager nm = (NotificationManager)
                getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(
                "bridge", "Android Bridge",
                NotificationManager.IMPORTANCE_MIN));
        return new Notification.Builder(this, "bridge")
                .setContentTitle("Android Bridge")
                .setContentText("running")
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .build();
    }

    private String base() {
        String url = Config.url(this);
        int i = url.lastIndexOf('/');
        return i > 0 ? url.substring(0, i) : url;
    }

    /** SSE long connection to ai-agent; reconnects with backoff. */
    private void streamLoop() {
        long backoff = 1000;
        while (running) {
            try {
                HttpURLConnection c = (HttpURLConnection)
                        new URL(base() + "/stream").openConnection();
                c.setConnectTimeout(5000);
                c.setReadTimeout(45000);  // server pings every 15s
                if (c.getResponseCode() != 200) throw new Exception("http");
                backoff = 1000;
                Log.i(TAG, "stream connected");
                try (BufferedReader r = new BufferedReader(
                        new InputStreamReader(c.getInputStream(),
                                StandardCharsets.UTF_8))) {
                    String line;
                    while (running && (line = r.readLine()) != null) {
                        if (line.startsWith("data: ")) {
                            execute(new JSONObject(line.substring(6)));
                        }
                    }
                }
                throw new Exception("stream closed");
            } catch (Exception e) {
                Log.w(TAG, "stream failed: " + e.getMessage());
                try { Thread.sleep(backoff); } catch (InterruptedException ignored) {}
                backoff = Math.min(backoff * 2, 30000);
            }
        }
    }

    private void execute(JSONObject cmd) {
        String id = cmd.optString("id", "");
        String action = cmd.optString("action", "");
        TreeService ts = TreeService.instance;
        try {
            switch (action) {
                case "tap":
                    result(id, ts != null && ts.tap(
                            cmd.getInt("x"), cmd.getInt("y")), action);
                    break;
                case "longpress":
                    result(id, ts != null && ts.longPress(
                            cmd.getInt("x"), cmd.getInt("y")), action);
                    break;
                case "swipe":
                    result(id, ts != null && ts.swipe(
                            cmd.getInt("x1"), cmd.getInt("y1"),
                            cmd.getInt("x2"), cmd.getInt("y2"),
                            cmd.optInt("ms", 300)), action);
                    break;
                case "setclip":
                    result(id, ts != null && ts.setClipboard(
                            cmd.getString("text_b64")), action);
                    break;
                case "settext":
                    result(id, ts != null && ts.setTextFocused(
                            cmd.getString("text_b64")), action);
                    break;
                case "ocr_find":
                    if (ts != null) ts.ocrFind(id, cmd.getString("word"), false);
                    else result(id, false, "no tree service");
                    break;
                case "tap_text":
                    if (ts != null) ts.ocrFind(id, cmd.getString("word"), true);
                    else result(id, false, "no tree service");
                    break;
                case "ocr_texts": {
                    int[] region = null;
                    org.json.JSONArray r = cmd.optJSONArray("region");
                    if (r != null && r.length() == 4) {
                        region = new int[]{r.getInt(0), r.getInt(1),
                                r.getInt(2), r.getInt(3)};
                    }
                    if (ts != null) ts.ocrTexts(id, region);
                    else result(id, false, "no tree service");
                    break;
                }
                case "wait_text":
                    if (ts != null) ts.waitText(id, cmd.getString("word"),
                            cmd.optInt("timeout", 10));
                    else result(id, false, "no tree service");
                    break;
                case "paste":
                    result(id, ts != null && ts.pasteFocused(), action);
                    break;
                case "global":
                    result(id, ts != null && ts.global(
                            cmd.optString("what", "home")), action);
                    break;
                case "screenshot":
                    if (ts != null) ts.screenshot(id);
                    else result(id, false, "no tree service");
                    break;
                case "launch": {
                    Intent i = getPackageManager().getLaunchIntentForPackage(
                            cmd.getString("pkg"));
                    if (i == null && "com.tencent.mm".equals(cmd.getString("pkg"))) {
                        i = new Intent(Intent.ACTION_MAIN);
                        i.setClassName("com.tencent.mm",
                                "com.tencent.mm.ui.LauncherUI");
                    }
                    if (i != null) {
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(i);
                        result(id, true, action);
                    } else {
                        result(id, false, "no launch intent");
                    }
                    break;
                }
                case "clip": {
                    Intent i = new Intent(this, ClipActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    i.putExtra("text_b64", cmd.getString("text_b64"));
                    if (ts != null) ts.startActivity(i);
                    else startActivity(i);
                    result(id, true, action);
                    break;
                }
                case "wake": {
                    PowerManager pm = (PowerManager)
                            getSystemService(Context.POWER_SERVICE);
                    PowerManager.WakeLock wl = pm.newWakeLock(
                            PowerManager.SCREEN_BRIGHT_WAKE_LOCK
                                    | PowerManager.ACQUIRE_CAUSES_WAKEUP,
                            "androidbridge:wake");
                    wl.acquire(180000);
                    result(id, true, action);
                    break;
                }
                case "foreground":
                    result(id, ts != null,
                            ts != null ? ts.foreground() : "no tree service");
                    break;
                case "shell": {
                    org.json.JSONArray a = cmd.getJSONArray("argv");
                    String[] argv = new String[a.length()];
                    for (int i = 0; i < a.length(); i++) {
                        argv[i] = a.getString(i);
                    }
                    int rc = ShizukuHelper.exec(this, argv);
                    result(id, rc == 0,
                            rc == -3 ? "shizuku not ready"
                                    : "shell rc=" + rc);
                    break;
                }
                default:
                    result(id, false, "unknown action " + action);
            }
        } catch (Exception e) {
            result(id, false, action + ": " + e.getMessage());
        }
    }

    private void result(String id, boolean ok, String msg) {
        if (TreeService.instance != null) {
            TreeService.instance.postResult(id, ok, msg);
        } else {
            try {
                JSONObject body = new JSONObject();
                body.put("type", "cmd_result");
                body.put("id", id);
                body.put("ok", ok);
                body.put("msg", msg);
                Poster.post(this, body);
            } catch (Exception ignored) {}
        }
    }
}
