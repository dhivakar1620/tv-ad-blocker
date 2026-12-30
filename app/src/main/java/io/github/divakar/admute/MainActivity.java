package io.github.divakar.admute;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Set;

public final class MainActivity extends Activity {
    private static final int REQUEST_VPN = 42;

    private LinearLayout rows;
    private TextView status;
    private MuteController mute;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Prefs.migrateLiveTv(this);
        mute = new MuteController(this);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(0xFF0D1117);
        page.setPadding(px(48), px(32), px(48), px(24));
        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextSize(28);
        title.setTextColor(0xFFFFFFFF);
        status = new TextView(this);
        status.setTextSize(15);
        status.setTextColor(0xFF8B949E);
        status.setPadding(0, 0, 0, px(16));
        page.addView(title);
        page.addView(status);
        ScrollView scroll = new ScrollView(this);
        rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows);
        page.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(page);
    }

    @Override
    protected void onResume() {
        super.onResume();
        build();
        if (Prefs.enabled(this)) {
            Intent service = new Intent(this, AdMuteService.class);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(service);
            else startService(service);
        }
        if (Prefs.filterLog(this) && !FilterVpnService.isRunning()) startFilter();
    }

    private void build() {
        int focused = rows.indexOfChild(rows.getFocusedChild());
        rows.removeAllViews();
        boolean bound = listenerEnabled();
        boolean on = Prefs.enabled(this);
        status.setText(bound
                ? (on ? "Listening for ads in the selected apps." : "Muting is off.")
                : "Notification access is off, so no ads can be detected.");

        Row first = null;
        if (!bound) {
            first = add(new Row(this, "Allow notification access",
                    "Needed to read media sessions and ad labels. OK opens the TV setting.", this::openAccess));
            first.setValue("Off");
        }
        Row enable = add(new Row(this, "Auto mute ads",
                "Silence the selected apps while an ad plays, then restore the sound.", () -> {
                    Prefs.of(this).edit().putBoolean(Prefs.ENABLED, !on).apply();
                    if (!on && mute.isMutedByUs()) mute.unmuteNow();
                    build();
                }));
        enable.setValue(on ? "On" : "Off");
        if (first == null) first = enable;

        Row debug = add(new Row(this, "Debug logging",
                "Writes each media session and ad decision to logcat, tag AdMute.", () -> {
                    Prefs.of(this).edit().putBoolean(Prefs.DEBUG, !Prefs.debug(this)).apply();
                    build();
                }));
        debug.setValue(Prefs.debug(this) ? "On" : "Off");

        Row filter = add(new Row(this, "Network ad filter (POC)", filterDetail(), this::toggleFilter));
        filter.setValue(filterState());

        Row scoped = add(new Row(this, "VPN only for selected apps", scopedDetail(), this::toggleScoped));
        scoped.setValue(Prefs.filterScoped(this) ? "On" : "Off");

        Row block = add(new Row(this, "Block captured ad hosts (test)", blockDetail(), this::toggleBlock));
        block.setValue(Prefs.filterBlock(this) ? "On" : "Off");

        Set<String> suggestions = Prefs.adSuggestions(this);
        Set<String> custom = Prefs.customBlockHosts(this);
        Row suggested = add(new Row(this, "Ad host suggestions",
                suggestions.isEmpty()
                        ? (custom.isEmpty()
                                ? "New ad hosts appear here after an advert plays. Tap for the ad-only log."
                                : custom.size() + " custom hosts restricted. Tap to review or clear.")
                        : "Tap to review new hosts: " + String.join(", ", suggestions),
                this::showSuggestions));
        suggested.setValue(suggestions.isEmpty()
                ? (custom.isEmpty() ? "0 new" : custom.size() + " blocked")
                : suggestions.size() + " new");

        java.util.Set<String> targets = Prefs.targets(this);
        java.util.Set<String> vpnTargets = Prefs.vpnTargets(this);
        for (int i = 0; i < Prefs.PACKAGES.length; i++) {
            final int index = i;
            String pkg = Prefs.PACKAGES[i];
            boolean selected = targets.contains(pkg);
            Row row = add(new Row(this, Prefs.LABELS[i], pkg, () -> {
                Prefs.toggleTarget(this, pkg);
                build();
            }));
            row.setValue(selected ? "On" : "Off");
            if (!selected) row.setDetail(pkg + " - off");

            boolean live = Prefs.PACKAGES[1].equals(pkg);
            Row vpnRow = add(new Row(this, "VPN: " + Prefs.LABELS[index],
                    live ? "Live TV is kept outside the VPN so it opens normally."
                            : "Only apps with this On send DNS through the VPN when scoped mode is On.",
                    live ? null : () -> {
                        Prefs.toggleVpnTarget(this, pkg);
                        if (Prefs.filterLog(this) && Prefs.filterScoped(this)) startFilter();
                        build();
                    }));
            vpnRow.setValue(!live && vpnTargets.contains(pkg) ? "On" : "Off");
        }

        if (!mute.canMute()) {
            add(new Row(this, "Volume is fixed on this TV",
                    "The TV sends audio to an amplifier or soundbar, so media volume cannot be muted here.", null));
        } else {
            add(new Row(this, "Test a 3-second mute",
                    "Mutes the TV speakers now and restores them after three seconds.", mute::testMute));
        }
        if (mute.isMutedByUs()) {
            Row stuck = add(new Row(this, "Unmute the TV",
                    "The last ad mute was not restored. OK lifts it.", () -> {
                        mute.unmuteNow();
                        build();
                    }));
            stuck.setValue("Muted: " + mute.lastAd());
        }

        View keep = focused >= 0 && focused < rows.getChildCount() ? rows.getChildAt(focused) : null;
        (keep != null && keep.isFocusable() ? keep : first).requestFocus();
    }

    private String filterDetail() {
        String error = Prefs.filterError(this);
        if (error != null && !error.isEmpty()) return "VPN error: " + error;
        if (Prefs.filterBlock(this)) {
            return "Blocking captured ad hosts (FilterVpn). Blocked: " + TunDnsHandler.blockedCount()
                    + ". Stays on unless playback reports an error.";
        }
        String scope = Prefs.filterScoped(this) ? "from the VPN apps" : "from all apps";
        return "Logs plaintext DNS names " + scope + " to logcat (FilterVpn), no blocking. Queries: "
                + TunDnsHandler.queryCount();
    }

    private String filterState() {
        if (Prefs.filterPending(this)) return "Consent";
        if (!Prefs.filterLog(this)) return "Off";
        return FilterVpnService.isRunning() ? "On" : "Starting";
    }

    private String scopedDetail() {
        return Prefs.filterScoped(this)
                ? "Routes the VPN only through the VPN app rows below. JioTV+ stays outside. Applies immediately."
                : "Routes DNS from every app except JioTV+ live TV through the VPN (TV-wide).";
    }

    private void toggleScoped() {
        boolean next = !Prefs.filterScoped(this);
        Prefs.setFilterScoped(this, next);
        Prefs.setFilterError(this, "");
        if (Prefs.filterLog(this)) startFilter();
        build();
    }

    private String blockDetail() {
        if (!Prefs.filterLog(this)) return "Start the VPN logger first. Reverts only on a playback error.";
        return "Returns NXDOMAIN for hosts captured during the test ad. Reverts only on a playback error.";
    }

    private void toggleBlock() {
        if (!Prefs.filterLog(this)) {
            Prefs.setFilterError(this, "Start the VPN logger before blocking");
            build();
            return;
        }
        Prefs.setFilterError(this, "");
        Prefs.setFilterBlock(this, !Prefs.filterBlock(this));
        build();
    }

    private void showSuggestions() {
        Set<String> suggestions = Prefs.adSuggestions(this);
        Set<String> custom = Prefs.customBlockHosts(this);
        StringBuilder message = new StringBuilder("New ad hosts seen during adverts:\n");
        if (suggestions.isEmpty()) message.append("(none)\n");
        else for (String host : suggestions) message.append(host).append('\n');
        if (!custom.isEmpty()) {
            message.append("\nRestricted in the VPN by you:\n");
            for (String host : custom) message.append(host).append('\n');
        }
        message.append("\nAd-only logcat: adb logcat -s AdMuteAdHosts\n");
        message.append("Saved log: Android/data/io.github.divakar.admute/files/ad-hosts.log");
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                .setTitle("Ad host suggestions")
                .setMessage(message.toString())
                .setNegativeButton("Close", null);
        if (!suggestions.isEmpty()) {
            dialog.setPositiveButton("Block now", (d, which) -> {
                Prefs.addCustomBlockHosts(this, suggestions);
                Prefs.clearAdSuggestions(this);
                Log.i(AdHostLog.TAG, "user blocked hosts=" + suggestions);
                build();
            });
            dialog.setNeutralButton("Clear", (d, which) -> {
                Prefs.clearAdSuggestions(this);
                build();
            });
        }
        dialog.show();
    }

    private void toggleFilter() {
        if (Prefs.filterPending(this)) {
            Prefs.setFilterPending(this, false);
            build();
            return;
        }
        if (Prefs.filterLog(this)) {
            Prefs.setFilterLog(this, false);
            Prefs.setFilterBlock(this, false);
            stopService(new Intent(this, FilterVpnService.class));
            build();
            return;
        }
        Intent consent = VpnService.prepare(this);
        if (consent != null) {
            Prefs.setFilterPending(this, true);
            startActivityForResult(consent, REQUEST_VPN);
            return;
        }
        startFilter();
    }

    private void startFilter() {
        Prefs.setFilterError(this, "");
        Prefs.setFilterLog(this, true);
        Intent service = new Intent(this, FilterVpnService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(service);
        else startService(service);
        build();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_VPN) return;
        Prefs.setFilterPending(this, false);
        if (resultCode == RESULT_OK) startFilter();
        else build();
    }

    private boolean listenerEnabled() {
        String flat = new ComponentName(this, AdMuteListener.class).flattenToString();
        String enabled = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return enabled != null && enabled.contains(flat);
    }

    private void openAccess() {
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        } catch (Exception e) {
            Intent settings = new Intent(Settings.ACTION_SETTINGS);
            startActivity(settings);
        }
    }

    private Row add(Row row) {
        rows.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private int px(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }
}
