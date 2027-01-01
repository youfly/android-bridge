package com.youfly.androidbridge;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Start command polling on boot; also used via ADB to start manually. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        context.startForegroundService(
                new Intent(context, CommandService.class));
    }
}
