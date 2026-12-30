package io.github.divakar.admute;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ComponentName;
import android.content.Intent;
import android.os.IBinder;

public final class AdMuteService extends Service {
    private static final String CHANNEL = "ad_mute";
    private Monitor monitor;

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null && android.os.Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Ad Mute", NotificationManager.IMPORTANCE_LOW);
            manager.createNotificationChannel(channel);
        }
        monitor = Monitor.get(this, new ComponentName(this, AdMuteListener.class));
        monitor.start();
        startForeground(1, new Notification.Builder(this, CHANNEL)
                .setContentTitle("Ad Mute")
                .setContentText("Watching for ads in your streaming apps")
                .setSmallIcon(android.R.drawable.ic_media_pause)
                .build());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (monitor != null) monitor.stop();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
