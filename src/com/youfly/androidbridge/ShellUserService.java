package com.youfly.androidbridge;

import com.youfly.androidbridge.aidl.IShellService;

/** Runs in Shizuku shell process (uid 2000, or 0 in root mode). */
public class ShellUserService extends IShellService.Stub {
    public ShellUserService() {}

    @Override
    public int exec(String[] argv) {
        try {
            Process p = Runtime.getRuntime().exec(argv);
            return p.waitFor();
        } catch (Exception e) {
            return -1;
        }
    }

    @Override
    public void destroy() {
        System.exit(0);
    }
}
