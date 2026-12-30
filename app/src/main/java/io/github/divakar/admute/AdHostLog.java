package io.github.divakar.admute;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Compact, ad-only DNS report: one entry per advert that actually plays. */
final class AdHostLog {
    static final String TAG = "AdMuteAdHosts";
    private static final long LOOKBACK_MS = 15_000L;
    private static final int MAX_SUGGESTIONS = 50;
    private static final int MAX_UNTAGGED = 16;
    private static final long MAX_FILE_BYTES = 64 * 1024L;

    private static final Set<String> loggedForAd = new LinkedHashSet<>();
    private static long adStartMs = -1;
    private static String adPackage = "";

    private AdHostLog() {
    }

    static synchronized void onAd(Context context, boolean ad, String pkg) {
        long now = System.currentTimeMillis();
        if (ad) {
            if (adStartMs < 0) {
                adStartMs = now;
                adPackage = pkg == null ? "" : pkg;
                loggedForAd.clear();
                report(context, adPackage, now - LOOKBACK_MS, now, "ad start");
            }
            return;
        }
        if (adStartMs < 0) return;
        long start = adStartMs;
        String app = adPackage;
        adStartMs = -1;
        adPackage = "";
        report(context, app, start - LOOKBACK_MS, now,
                "ad end duration=" + ((now - start) / 1000) + "s");
    }

    private static void report(Context context, String pkg, long from, long to, String event) {
        if (!FilterVpnService.isRunning()) return;
        Set<String> custom = Prefs.customBlockHosts(context);
        Set<String> adHosts = TunDnsHandler.hostsBetween(from, to, true, custom);
        Set<String> untagged = TunDnsHandler.hostsBetween(from, to, false, custom);
        List<String> fresh = new ArrayList<>();
        for (String host : adHosts) {
            if (loggedForAd.add(host)) {
                fresh.add(host);
                Log.i(TAG, "AD host=" + host + " app=" + pkg + " " + event);
            }
        }
        List<String> sample = new ArrayList<>();
        for (String host : untagged) {
            if (sample.size() >= MAX_UNTAGGED) break;
            if (loggedForAd.add(host)) sample.add(host);
        }
        if (!sample.isEmpty()) Log.i(TAG, "untagged candidates app=" + pkg + " hosts=" + sample);
        if (fresh.isEmpty() && sample.isEmpty()) return;

        String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date());
        String line = time + " | " + event + " | app=" + pkg
                + " | new_ad_hosts=" + (fresh.isEmpty() ? "-" : String.join(",", fresh))
                + " | untagged=" + (sample.isEmpty() ? "-" : String.join(",", sample)) + "\n";
        writeFile(context, line);

        if (!adHosts.isEmpty()) {
            Set<String> suggestions = Prefs.adSuggestions(context);
            suggestions.addAll(adHosts);
            suggestions.removeAll(custom);
            while (suggestions.size() > MAX_SUGGESTIONS) {
                suggestions.remove(suggestions.iterator().next());
            }
            Prefs.setAdSuggestions(context, suggestions);
        }
    }

    private static void writeFile(Context context, String line) {
        File dir = context.getExternalFilesDir(null);
        if (dir == null) return;
        File file = new File(dir, "ad-hosts.log");
        if (file.length() > MAX_FILE_BYTES) {
            // Keep the tail rather than growing forever on a TV.
            file.delete();
        }
        try (FileOutputStream out = new FileOutputStream(file, true)) {
            out.write(line.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            Log.w(TAG, "could not write ad host log: " + e.getMessage());
        }
    }
}
