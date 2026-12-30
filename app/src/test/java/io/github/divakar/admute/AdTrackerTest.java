package io.github.divakar.admute;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AdTrackerTest {
    private final AdTracker tracker = new AdTracker(800, 1500);

    @Test
    public void waitsBeforeMuting() {
        assertEquals(AdTracker.Action.NONE, tracker.update(true, 100));
        assertEquals(AdTracker.Action.NONE, tracker.update(true, 899));
        assertEquals(AdTracker.Action.MUTE, tracker.update(true, 900));
        assertEquals(AdTracker.Action.NONE, tracker.update(true, 1000));
        assertTrue(tracker.isMuted());
    }

    @Test
    public void waitsBeforeRestoring() {
        tracker.update(true, 0);
        tracker.update(true, 800);
        assertEquals(AdTracker.Action.NONE, tracker.update(false, 900));
        assertEquals(AdTracker.Action.NONE, tracker.update(false, 2399));
        assertEquals(AdTracker.Action.UNMUTE, tracker.update(false, 2400));
        assertFalse(tracker.isMuted());
    }

    @Test
    public void aFlipFlopRestartsBothTimers() {
        tracker.update(true, 0);
        tracker.update(true, 800);
        tracker.update(false, 900);
        tracker.update(true, 1000);
        assertEquals(AdTracker.Action.NONE, tracker.update(false, 1100));
        assertEquals(AdTracker.Action.UNMUTE, tracker.update(false, 2600));
    }

    @Test
    public void resetForgetsMutedState() {
        tracker.update(true, 0);
        tracker.update(true, 800);
        tracker.reset();
        assertFalse(tracker.isMuted());
        assertEquals(AdTracker.Action.NONE, tracker.update(false, 900));
    }
}
