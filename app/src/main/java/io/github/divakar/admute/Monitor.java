package io.github.divakar.admute;

import android.annotation.SuppressLint;
import android.content.ComponentName;
import android.content.Context;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class Monitor {
    private static final String ADVERTISEMENT_KEY = "android.media.metadata.ADVERTISEMENT";
    private static Monitor instance;
    private final Context context;
    private final ComponentName self;
    private final Map<MediaSession.Token, MediaController> controllers = new HashMap<>();
    private final Map<MediaSession.Token, ControllerCallback> callbacks = new HashMap<>();
    private final Map<MediaSession.Token, Signal> signals = new HashMap<>();
    private final Map<String, String> notifications = new HashMap<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final MediaSessionManager.OnActiveSessionsChangedListener sessionListener = this::sessionsChanged;
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            refresh();
            handler.postDelayed(this, 500);
        }
    };
    private AudioManager audio;
    private AudioManager.AudioPlaybackCallback playbackCallback;
    private MediaSessionManager sessions;
    private MuteController mute;
    private boolean running;

    private Monitor(Context context, ComponentName self) {
        this.context = context.getApplicationContext();
        this.self = self;
    }

    static synchronized Monitor get(Context context, ComponentName self) {
        if (instance == null) instance = new Monitor(context, self);
        return instance;
    }

    void start() {
        if (running) return;
        running = true;
        mute = new MuteController(context);
        mute.recover();
        audio = context.getSystemService(AudioManager.class);
        sessions = (MediaSessionManager) context.getSystemService(Context.MEDIA_SESSION_SERVICE);
        if (sessions != null) {
            try {
                sessions.addOnActiveSessionsChangedListener(sessionListener, self, handler);
                sessionsChanged(sessions.getActiveSessions(self));
                Log.i(MuteController.TAG, "monitor started with " + signals.size() + " sessions");
            } catch (SecurityException e) {
                Log.w(MuteController.TAG, "media sessions unavailable: " + e.getMessage());
            }
        }
        if (Prefs.debug(context) && audio != null) {
            playbackCallback = new AudioManager.AudioPlaybackCallback() {
                @Override
                public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> configs) {
                    for (AudioPlaybackConfiguration config : configs) {
                        Log.d(MuteController.TAG, "audio usage=" + config.getAudioAttributes().getUsage()
                                + " content=" + config.getAudioAttributes().getContentType()
                                + " flags=" + config.getAudioAttributes().getFlags());
                    }
                }
            };
            audio.registerAudioPlaybackCallback(playbackCallback, handler);
        }
        handler.post(tick);
    }

    void stop() {
        running = false;
        handler.removeCallbacks(tick);
        if (playbackCallback != null && audio != null) {
            audio.unregisterAudioPlaybackCallback(playbackCallback);
            playbackCallback = null;
        }
        if (sessions != null) {
            try {
                sessions.removeOnActiveSessionsChangedListener(sessionListener);
            } catch (SecurityException e) {
                Log.w(MuteController.TAG, "could not detach media sessions: " + e.getMessage());
            }
            sessions = null;
        }
        for (Map.Entry<MediaSession.Token, MediaController> entry : controllers.entrySet()) {
            entry.getValue().unregisterCallback(callbacks.get(entry.getKey()));
        }
        controllers.clear();
        callbacks.clear();
        signals.clear();
        if (mute != null) mute.update(false, "");
    }

    void notificationPosted(String pkg, String text) {
        if (pkg == null || !Prefs.isTarget(context, pkg)) return;
        notifications.put(pkg, text);
        evaluate();
    }

    void notificationRemoved(String pkg) {
        if (pkg == null) return;
        notifications.remove(pkg);
        evaluate();
    }

    private void sessionsChanged(List<MediaController> active) {
        if (!running) return;
        List<MediaController> list = active == null ? new ArrayList<>() : active;
        Set<MediaSession.Token> live = new HashSet<>();
        for (MediaController controller : list) {
            MediaSession.Token token = controller.getSessionToken();
            if (token == null) continue;
            live.add(token);
            if (!controllers.containsKey(token)) {
                ControllerCallback callback = new ControllerCallback(token);
                controllers.put(token, controller);
                callbacks.put(token, callback);
                controller.registerCallback(callback, handler);
            }
            read(controller);
        }
        for (Iterator<Map.Entry<MediaSession.Token, MediaController>> it = controllers.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<MediaSession.Token, MediaController> entry = it.next();
            if (!live.contains(entry.getKey())) {
                entry.getValue().unregisterCallback(callbacks.get(entry.getKey()));
                callbacks.remove(entry.getKey());
                signals.remove(entry.getKey());
                it.remove();
            }
        }
        evaluate();
    }

    private void refresh() {
        if (sessions == null || self == null || !running) return;
        try {
            sessionsChanged(sessions.getActiveSessions(self));
        } catch (SecurityException e) {
            Log.w(MuteController.TAG, "could not refresh media sessions: " + e.getMessage());
        }
    }

    @SuppressLint("WrongConstant")
    private void read(MediaController controller) {
        MediaSession.Token token = controller.getSessionToken();
        if (token == null) return;
        MediaMetadata metadata = controller.getMetadata();
        PlaybackState state = controller.getPlaybackState();
        boolean playing = state != null && state.getState() == PlaybackState.STATE_PLAYING;
        boolean error = state != null && state.getState() == PlaybackState.STATE_ERROR;
        boolean flag = metadata != null && metadata.getLong(ADVERTISEMENT_KEY) != 0;
        String pkg = controller.getPackageName();
        Signal signal = new Signal(pkg, playing, flag,
                value(metadata, MediaMetadata.METADATA_KEY_TITLE),
                value(metadata, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
                value(metadata, MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION),
                value(metadata, MediaMetadata.METADATA_KEY_MEDIA_ID),
                value(metadata, MediaMetadata.METADATA_KEY_MEDIA_URI),
                notifications.get(pkg), state == null ? 0 : state.getActions(), error);
        signals.put(token, signal);
    }

    private void evaluate() {
        if (mute == null || !running) return;
        if (!Prefs.enabled(context)) {
            mute.update(false, "");
            return;
        }
        boolean ad = false;
        boolean targetError = false;
        String pkg = "";
        for (Signal signal : signals.values()) {
            if (!Prefs.isTarget(context, signal.pkg)) continue;
            signal.notification = notifications.get(signal.pkg);
            if (signal.error) targetError = true;
            if (AdDetector.isAd(signal)) {
                ad = true;
                pkg = signal.pkg;
                break;
            }
        }
        AdHostLog.onAd(context, ad, pkg);
        checkBlockPlayback(targetError);
        if (Prefs.debug(context)) {
            Log.d(MuteController.TAG, "sessions=" + signals.size() + " ad=" + ad + " package=" + pkg);
        }
        mute.update(ad, pkg);
    }

    private void checkBlockPlayback(boolean targetError) {
        if (!Prefs.filterBlock(context) || !targetError) return;
        Prefs.setFilterBlock(context, false);
        Prefs.setFilterError(context, "Blocking reverted: playback error");
        Log.i(MuteController.TAG, "blocking auto-reverted: playback error");
    }

    private static String value(MediaMetadata metadata, String key) {
        return metadata == null ? "" : metadata.getString(key);
    }

    private final class ControllerCallback extends MediaController.Callback {
        private final MediaSession.Token token;

        ControllerCallback(MediaSession.Token token) {
            this.token = token;
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            MediaController controller = controllers.get(token);
            if (controller != null) read(controller);
            evaluate();
        }

        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            MediaController controller = controllers.get(token);
            if (controller != null) read(controller);
            evaluate();
        }

        @Override
        public void onSessionDestroyed() {
            refresh();
        }
    }
}
