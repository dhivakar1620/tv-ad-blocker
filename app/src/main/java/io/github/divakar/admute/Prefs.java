package io.github.divakar.admute;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

final class Prefs {
    static final String FILE = "ad_mute";
    static final String ENABLED = "enabled";
    static final String TARGETS = "targets";
    static final String DEBUG = "debug";
    static final String MUTED_BY_US = "muted_by_us";
    static final String LAST_AD = "last_ad";
    static final String FILTER_LOG = "filter_log";
    static final String FILTER_SCOPED = "filter_scoped";
    static final String VPN_TARGETS = "vpn_targets";
    static final String LIVE_TV_MIGRATED = "live_tv_migrated";
    static final String FILTER_BLOCK = "filter_block";
    static final String FILTER_PENDING = "filter_pending";
    static final String FILTER_ERROR = "filter_error";
    static final String AD_SUGGESTIONS = "ad_suggestions";
    static final String CUSTOM_BLOCK_HOSTS = "custom_block_hosts";

    static final String[] PACKAGES = {
            "in.startv.hotstar",
            "com.jio.media.jiotvplus",
            "com.sonyliv",
            "com.suntv.sunnxt",
            "com.graymatrix.did"
    };
    static final String[] LABELS = {
            "JioHotstar",
            "JioTV+",
            "SonyLIV",
            "Sun NXT",
            "ZEE5"
    };

    private Prefs() {
    }

    static SharedPreferences of(Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static boolean enabled(Context context) {
        return of(context).getBoolean(ENABLED, true);
    }

    static boolean debug(Context context) {
        return of(context).getBoolean(DEBUG, false);
    }

    static boolean filterLog(Context context) {
        return of(context).getBoolean(FILTER_LOG, false);
    }

    static void setFilterLog(Context context, boolean value) {
        of(context).edit().putBoolean(FILTER_LOG, value).apply();
    }

    static boolean filterScoped(Context context) {
        return of(context).getBoolean(FILTER_SCOPED, false);
    }

    static void setFilterScoped(Context context, boolean value) {
        of(context).edit().putBoolean(FILTER_SCOPED, value).apply();
    }

    static boolean filterBlock(Context context) {
        return of(context).getBoolean(FILTER_BLOCK, false);
    }

    static void setFilterBlock(Context context, boolean value) {
        of(context).edit().putBoolean(FILTER_BLOCK, value).apply();
    }

    static boolean filterPending(Context context) {
        return of(context).getBoolean(FILTER_PENDING, false);
    }

    static void setFilterPending(Context context, boolean value) {
        of(context).edit().putBoolean(FILTER_PENDING, value).apply();
    }

    static String filterError(Context context) {
        return of(context).getString(FILTER_ERROR, "");
    }

    static void setFilterError(Context context, String message) {
        of(context).edit().putString(FILTER_ERROR, message == null ? "" : message).apply();
    }

    static Set<String> targets(Context context) {
        Set<String> defaults = new LinkedHashSet<>(Arrays.asList(PACKAGES));
        return new LinkedHashSet<>(of(context).getStringSet(TARGETS, defaults));
    }

    static Set<String> vpnTargets(Context context) {
        Set<String> defaults = new LinkedHashSet<>(Arrays.asList(PACKAGES[0]));
        return new LinkedHashSet<>(of(context).getStringSet(VPN_TARGETS, defaults));
    }

    static void migrateLiveTv(Context context) {
        SharedPreferences prefs = of(context);
        if (prefs.getBoolean(LIVE_TV_MIGRATED, false)) return;
        Set<String> watched = targets(context);
        Set<String> vpn = vpnTargets(context);
        watched.remove(PACKAGES[1]);
        vpn.remove(PACKAGES[1]);
        prefs.edit()
                .putStringSet(TARGETS, watched)
                .putStringSet(VPN_TARGETS, vpn)
                .putBoolean(LIVE_TV_MIGRATED, true)
                .apply();
    }

    static void toggleVpnTarget(Context context, String pkg) {
        if (PACKAGES[1].equals(pkg)) return;
        Set<String> next = vpnTargets(context);
        if (!next.remove(pkg)) next.add(pkg);
        of(context).edit().putStringSet(VPN_TARGETS, next).apply();
    }

    static boolean isTarget(Context context, String pkg) {
        return pkg != null && targets(context).contains(pkg);
    }

    static void toggleTarget(Context context, String pkg) {
        Set<String> next = targets(context);
        if (!next.remove(pkg)) next.add(pkg);
        of(context).edit().putStringSet(TARGETS, next).apply();
    }

    static Set<String> adSuggestions(Context context) {
        return new LinkedHashSet<>(of(context).getStringSet(AD_SUGGESTIONS, Collections.<String>emptySet()));
    }

    static void setAdSuggestions(Context context, Set<String> hosts) {
        of(context).edit().putStringSet(AD_SUGGESTIONS, hosts).apply();
    }

    static void clearAdSuggestions(Context context) {
        setAdSuggestions(context, Collections.<String>emptySet());
    }

    static Set<String> customBlockHosts(Context context) {
        return new LinkedHashSet<>(of(context).getStringSet(CUSTOM_BLOCK_HOSTS, Collections.<String>emptySet()));
    }

    static void addCustomBlockHosts(Context context, Set<String> hosts) {
        Set<String> next = customBlockHosts(context);
        next.addAll(hosts);
        of(context).edit().putStringSet(CUSTOM_BLOCK_HOSTS, next).apply();
    }

    static void clearCustomBlockHosts(Context context) {
        of(context).edit().putStringSet(CUSTOM_BLOCK_HOSTS, Collections.<String>emptySet()).apply();
    }
}
