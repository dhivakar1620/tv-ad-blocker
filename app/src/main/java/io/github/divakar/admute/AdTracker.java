package io.github.divakar.admute;

final class AdTracker {
    enum Action {NONE, MUTE, UNMUTE}

    private final long onDelay;
    private final long offDelay;
    private long adSince = -1;
    private long contentSince = -1;
    private boolean muted;

    AdTracker(long onDelay, long offDelay) {
        this.onDelay = onDelay;
        this.offDelay = offDelay;
    }

    Action update(boolean ad, long now) {
        if (ad) {
            if (adSince < 0) adSince = now;
            contentSince = -1;
            if (!muted && now - adSince >= onDelay) {
                muted = true;
                return Action.MUTE;
            }
            return Action.NONE;
        }
        if (contentSince < 0) contentSince = now;
        adSince = -1;
        if (muted && now - contentSince >= offDelay) {
            muted = false;
            return Action.UNMUTE;
        }
        return Action.NONE;
    }

    boolean isMuted() {
        return muted;
    }

    void reset() {
        adSince = -1;
        contentSince = -1;
        muted = false;
    }
}
