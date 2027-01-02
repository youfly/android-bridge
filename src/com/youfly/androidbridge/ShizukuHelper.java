package com.youfly.androidbridge;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.IBinder;
import android.util.Log;

import com.youfly.androidbridge.aidl.IShellService;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import rikka.shizuku.Shizuku;

/** Whitelisted shell injection via Shizuku UserService. */
public class ShizukuHelper {
    private static final String TAG = "AndroidBridge";
    private static final Set<String> ALLOWED = new HashSet<>(Arrays.asList(
            "input keyevent 279",
            "input keycombination 113 29",
            "input keyevent 67",
            "wm dismiss-keyguard"));

    private static IShellService service;
    private static boolean binding = false;

    private static final ServiceConnection CONN = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            service = IShellService.Stub.asInterface(binder);
            binding = false;
            Log.i(TAG, "shizuku user service connected");
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            service = null;
            binding = false;
        }
    };

    public static boolean ready() {
        try {
            return Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission()
                            == PackageManager.PERMISSION_GRANTED;
        } catch (Exception e) {
            return false;
        }
    }

    public static void requestPermission(int code) {
        try {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11()) {
                Shizuku.requestPermission(code);
            }
        } catch (Exception ignored) {}
    }

    private static synchronized void bind(Context ctx) {
        if (service != null || binding || !ready()) return;
        binding = true;
        Shizuku.UserServiceArgs args = new Shizuku.UserServiceArgs(
                new ComponentName(ctx, ShellUserService.class))
                .daemon(false)
                .processNameSuffix("shell")
                .debuggable(false)
                .version(1);
        Shizuku.bindUserService(args, CONN);
    }

    /** Returns exit code, -2 not allowed, -3 not ready. */
    public static int exec(Context ctx, String[] argv) {
        if (!ALLOWED.contains(String.join(" ", argv))) return -2;
        if (!ready()) return -3;
        bind(ctx);
        for (int i = 0; i < 50 && service == null; i++) {
            try { Thread.sleep(100); } catch (InterruptedException ignored) {}
        }
        if (service == null) return -3;
        try {
            return service.exec(argv);
        } catch (Exception e) {
            service = null;
            return -3;
        }
    }
}
