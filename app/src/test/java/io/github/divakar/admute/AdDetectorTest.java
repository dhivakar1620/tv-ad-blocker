package io.github.divakar.admute;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AdDetectorTest {
    private static Signal signal(boolean playing, boolean flag, String title, String mediaId, String uri, String note) {
        return new Signal("in.startv.hotstar", playing, flag, title, "", "", mediaId, uri, note, 7339995);
    }

    @Test
    public void advertisementFlagIsEnough() {
        assertTrue(AdDetector.isAd(signal(false, true, "", "", "", "")));
    }

    @Test
    public void nothingPlayingIsNotAnAd() {
        assertFalse(AdDetector.isAd(signal(false, false, "Advertisement", "", "", "")));
    }

    @Test
    public void strongTextIsAnAd() {
        assertTrue(AdDetector.isAd(signal(true, false, "Advertisement", "", "", "")));
        assertTrue(AdDetector.isAd(signal(true, false, "", "", "", "Sponsored")));
        assertTrue(AdDetector.isAd(signal(true, false, "commercial break", "", "", "")));
    }

    @Test
    public void numberedAdCountdownIsAnAd() {
        assertTrue(AdDetector.isAd(signal(true, false, "Ad 1 of 2", "", "", "")));
        assertTrue(AdDetector.isAd(signal(true, false, "2 of 3 ads", "", "", "")));
    }

    @Test
    public void adMediaIdentifierIsAnAd() {
        assertTrue(AdDetector.isAd(signal(true, false, "", "spotify:ad:42", "", "")));
        assertTrue(AdDetector.isAd(signal(true, false, "", "", "https://ads.example.com/v.mp4", "")));
    }

    @Test
    public void ordinaryTitlesAreNotAds() {
        assertFalse(AdDetector.isAd(signal(true, false, "The Adamsons", "show:42", "https://example.com/v.mp4", "")));
        assertFalse(AdDetector.isAd(signal(true, false, "Ad", "show:42", "", "")));
        assertFalse(AdDetector.isAd(signal(true, false, "The Daily Show", "show:42", "", "")));
    }

    @Test
    public void otherLanguagesAreAds() {
        assertTrue(AdDetector.isAd(signal(true, false, "विज्ञापन", "", "", "")));
        assertTrue(AdDetector.isAd(signal(true, false, "广告", "", "", "")));
    }

    @Test
    public void hotstarAdLosesSeekAndSkipActions() {
        Signal ad = new Signal("in.startv.hotstar", true, false, "The Pursuit: F1 Academy",
                "", "", "", "", "", 7335555);
        assertTrue(AdDetector.isAd(ad));
    }

    @Test
    public void hotstarContentKeepsSeekAndSkipActions() {
        Signal content = new Signal("in.startv.hotstar", true, false, "The Pursuit: F1 Academy",
                "", "", "", "", "", 7339995);
        assertFalse(AdDetector.isAd(content));
    }

    @Test
    public void nullIsHandled() {
        assertFalse(AdDetector.isAd(null));
    }
}
