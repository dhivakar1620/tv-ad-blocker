package io.github.divakar.admute;

import org.junit.Test;

import java.util.Collections;
import java.util.LinkedHashSet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DomainRulesTest {
    @Test
    public void adHostnamesAreTagged() {
        assertTrue(DomainRules.looksLikeAd("ads.example.com"));
        assertTrue(DomainRules.looksLikeAd("pagead2.googlesyndication.com"));
        assertTrue(DomainRules.looksLikeAd("HOTSTARADS.example.com"));
        assertTrue(DomainRules.looksLikeAd("imasdk.googleapis.com"));
        assertTrue(DomainRules.looksLikeAd("hesads-qa-pp.akamaized.net"));
        assertTrue(DomainRules.looksLikeAd("shifu.hotstarext.com"));
        assertEquals("AD?", DomainRules.tag("ads.example.com"));
    }

    @Test
    public void ordinaryHostnamesAreNotTagged() {
        assertFalse(DomainRules.looksLikeAd("cdn.hotstar.com"));
        assertFalse(DomainRules.looksLikeAd("example.com"));
        assertEquals("", DomainRules.tag("cdn.hotstar.com"));
    }

    @Test
    public void capturedAdHostsAreBlocked() {
        assertTrue(DomainRules.blocked("pagead2.googlesyndication.com"));
        assertTrue(DomainRules.blocked("sg2-bid.adsrvr.org"));
        assertTrue(DomainRules.blocked("maestro-ae1.tps.dv.tech"));
        assertTrue(DomainRules.blocked("tpsc-video-as.doubleverify.com"));
        assertTrue(DomainRules.blocked("pubads.g.doubleclick.net"));
        assertTrue(DomainRules.blocked("vid.pubmatic.com"));
        assertTrue(DomainRules.blocked("unified.adsafeprotected.com"));
        assertTrue(DomainRules.blocked("creatives.mediacontent.in"));
        assertTrue(DomainRules.blocked("wafs.mfilterit.org"));
        assertTrue(DomainRules.blocked("imasdk.googleapis.com"));
        assertTrue(DomainRules.blocked("hesads-qa-pp.akamaized.net"));
        assertTrue(DomainRules.blocked("shifu.hotstarext.com"));
        assertTrue(DomainRules.blocked("lma.npaw.com"));
        assertTrue(DomainRules.blocked("vtrk.dv.tech"));
        assertTrue(DomainRules.blocked("infinity-c35.youboranqs01.com"));
    }

    @Test
    public void ordinaryHostsAreNotBlocked() {
        assertFalse(DomainRules.blocked("hses9.hotstar.com"));
        assertFalse(DomainRules.blocked("cdn.hotstar.com"));
        assertFalse(DomainRules.blocked("zee5vod.akamaized.net"));
        assertFalse(DomainRules.blocked("spapi.zee5.com"));
        assertFalse(DomainRules.blocked(null));
    }

    @Test
    public void customHostsAreBlockedWithoutChangingDefaults() {
        assertTrue(DomainRules.blocked("newads.example.net", new LinkedHashSet<>(Collections.singleton("example.net"))));
        assertFalse(DomainRules.blocked("hses9.hotstar.com", new LinkedHashSet<>(Collections.singleton("example.net"))));
        assertFalse(DomainRules.blocked("hses9.hotstar.com", Collections.<String>emptySet()));
        assertTrue(DomainRules.blocked("imasdk.googleapis.com"));
    }

    @Test
    public void nullHostnameIsSafe() {
        assertFalse(DomainRules.looksLikeAd(null));
        assertEquals("", DomainRules.tag(null));
    }
}
