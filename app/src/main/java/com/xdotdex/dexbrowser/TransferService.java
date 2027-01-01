package com.xdotdex.dexbrowser;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/** Keeps the in-app Transfer screen's process alive in the background
 *  so a running transfer is not killed when the user switches apps. */
public class TransferService extends Service {
    static final String ACTION_STOP = "com.xdotdex.dexbrowser.TRANSFER_STOP";

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            nm.createNotificationChannel(new NotificationChannel(
                "dex_transfer", "File Transfer",
                NotificationManager.IMPORTANCE_LOW));
        }
        Intent open = new Intent(this, TransferActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 7, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, "dex_transfer")
            : new Notification.Builder(this);
        Notification n = b
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("Dexter Drop Transfer")
            .setContentText("Transfer running in background — tap to open")
            .setContentIntent(pi)
            .setOngoing(true)
            .build();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(42, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(42, n);
        }
        return START_STICKY;
    }
}
