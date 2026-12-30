package io.github.divakar.admute;

import java.util.Locale;
import java.util.Set;

final class DomainRules {
    private static final String[] AD_HINTS = {
            "ad.", "ads.", "adservice", "advert", "doubleclick", "googlesyndication",
            "googleadservices", "adnxs", "amazon-adsystem", "scorecardresearch", "moatads",
            "taboola", "outbrain", "criteo", "pubmatic", "rubiconproject", "openx", "bidder",
            "tremorhub", "doubleverify", "adsrvr", "tps.dv.tech", "adsafeprotected",
            "mfilterit", "mediacontent.in", "playstream.media", "track", "telemetry",
            "imasdk", "shifu", "hesads", "npaw", "youboranqs"
    };
    private static final String[] BLOCK_HOSTS = {
            "hesads.akamaized.net",
            "pagead2.googlesyndication.com",
            "ad.doubleclick.net",
            "doubleclick.net",
            "googlesyndication.com",
            "pubmatic.com",
            "adsafeprotected.com",
            "creatives.mediacontent.in",
            "servx.playstream.media",
            "mfilterit.org",
            "sb.scorecardresearch.com",
            "events.tremorhub.com",
            "doubleverify.com",
            "adsrvr.org",
            "tps.dv.tech",
            "imasdk.googleapis.com",
            "shifu.hotstarext.com",
            "lma.npaw.com",
            "vtrk.dv.tech",
            "youboranqs01.com"
    };

    private DomainRules() {
    }

    static boolean looksLikeAd(String host) {
        if (host == null || host.isEmpty()) return false;
        String lower = host.toLowerCase(Locale.ROOT);
        for (String hint : AD_HINTS) {
            if (lower.contains(hint)) return true;
        }
        return false;
    }

    static String tag(String host) {
        return looksLikeAd(host) ? "AD?" : "";
    }

    static boolean blocked(String host) {
        return blocked(host, null);
    }

    static boolean blocked(String host, Set<String> custom) {
        if (host == null || host.isEmpty()) return false;
        String lower = host.toLowerCase(Locale.ROOT);
        if (custom != null) {
            for (String suffix : custom) {
                if (suffix == null || suffix.isEmpty()) continue;
                String candidate = suffix.toLowerCase(Locale.ROOT);
                if (lower.equals(candidate) || lower.endsWith("." + candidate)) return true;
            }
        }
        if (lower.startsWith("hesads") && lower.endsWith(".akamaized.net")) return true;
        for (String suffix : BLOCK_HOSTS) {
            if (lower.equals(suffix) || lower.endsWith("." + suffix)) return true;
        }
        return false;
    }
}
