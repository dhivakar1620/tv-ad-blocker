package io.github.divakar.admute;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

final class MuteController {
    static final String TAG = "AdMute";
    private final AudioManager audio;
    private final SharedPreferences prefs;
    private final AdTracker tracker = new AdTracker(800, 1500);
    private final Handler handler = new Handler(Looper.getMainLooper());

    MuteController(Context context) {
        audio = context.getSystemService(AudioManager.class);
        prefs = Prefs.of(context);
    }

    void recover() {
        if (prefs.getBoolean(Prefs.MUTED_BY_US, false)) unmute();
    }

    void update(boolean ad, String pkg) {
        AdTracker.Action action = tracker.update(ad, SystemClock.uptimeMillis());
        if (action == AdTracker.Action.MUTE) {
            mute(pkg);
        } else if (action == AdTracker.Action.UNMUTE) {
            unmute();
        }
    }

    private void mute(String pkg) {
        if (isStreamMuted()) return;
        if (audio == null) return;
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0);
        prefs.edit().putBoolean(Prefs.MUTED_BY_US, true)
                .putString(Prefs.LAST_AD, pkg == null ? "" : pkg).apply();
        Log.i(TAG, "ad muted: " + pkg);
    }

    private void unmute() {
        prefs.edit().putBoolean(Prefs.MUTED_BY_US, false).apply();
        if (audio != null && isStreamMuted()) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0);
            Log.i(TAG, "ad unmuted");
        }
    }

    private boolean isStreamMuted() {
        if (audio == null) return false;
        try {
            return audio.isStreamMute(AudioManager.STREAM_MUSIC);
        } catch (RuntimeException e) {
            return false;
        }
    }

    boolean isMutedByUs() {
        return prefs.getBoolean(Prefs.MUTED_BY_US, false);
    }

    String lastAd() {
        return prefs.getString(Prefs.LAST_AD, "");
    }

    boolean canMute() {
        return audio != null && !audio.isVolumeFixed();
    }

    void unmuteNow() {
        tracker.reset();
        unmute();
    }

    void testMute() {
        mute("test");
        handler.postDelayed(() -> {
            if (!tracker.isMuted()) unmute();
        }, 3000);
    }
}
