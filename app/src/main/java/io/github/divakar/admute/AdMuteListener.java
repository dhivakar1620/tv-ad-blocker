package io.github.divakar.admute;

import android.app.Notification;
import android.content.ComponentName;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

public final class AdMuteListener extends NotificationListenerService {
    private Monitor monitor;

    @Override
    public void onCreate() {
        super.onCreate();
        monitor = Monitor.get(this, new ComponentName(this, AdMuteListener.class));
    }

    @Override
    public void onListenerConnected() {
        monitor.start();
    }

    @Override
    public void onListenerDisconnected() {
        requestRebind(new ComponentName(this, AdMuteListener.class));
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) return;
        monitor.notificationPosted(sbn.getPackageName(), text(sbn));
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn != null) monitor.notificationRemoved(sbn.getPackageName());
    }

    private static String text(StatusBarNotification sbn) {
        StringBuilder text = new StringBuilder();
        Notification notification = sbn.getNotification();
        if (notification.tickerText != null) text.append(notification.tickerText);
        Bundle extras = notification.extras;
        if (extras != null) {
            append(text, extras, Notification.EXTRA_TITLE);
            append(text, extras, Notification.EXTRA_TEXT);
            append(text, extras, Notification.EXTRA_SUB_TEXT);
            append(text, extras, Notification.EXTRA_BIG_TEXT);
            Object lines = extras.get(Notification.EXTRA_TEXT_LINES);
            if (lines instanceof CharSequence[]) {
                for (CharSequence line : (CharSequence[]) lines) text.append(' ').append(line);
            }
        }
        return text.toString();
    }

    private static void append(StringBuilder text, Bundle extras, String key) {
        CharSequence value = extras.getCharSequence(key);
        if (value != null) text.append(' ').append(value);
    }
}
