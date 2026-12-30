package io.github.divakar.admute;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.VpnService;
import android.os.Build;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.util.Log;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

public final class FilterVpnService extends VpnService {
    private static final String CHANNEL = "ad_mute_filter";
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);
    private static final String[] UPSTREAM_DNS = {"1.1.1.1", "8.8.8.8"};
    private ParcelFileDescriptor tunnel;
    private Thread worker;
    private volatile boolean active;
    private boolean scoped;
    private Set<String> vpnApps = new LinkedHashSet<>();

    static boolean isRunning() {
        return RUNNING.get();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null && Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Ad Mute DNS log",
                    NotificationManager.IMPORTANCE_LOW);
            manager.createNotificationChannel(channel);
        }
        startForeground(2, new Notification.Builder(this, CHANNEL)
                .setContentTitle("Ad Mute DNS log")
                .setContentText("Logging DNS names for ad research")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .build());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (VpnService.prepare(this) != null) {
            Prefs.setFilterLog(this, false);
            Prefs.setFilterError(this, "VPN consent is needed");
            stopSelf();
            return START_NOT_STICKY;
        }
        startTunnel();
        return START_STICKY;
    }

    private void startTunnel() {
        boolean nextScoped = Prefs.filterScoped(this);
        Set<String> nextApps = nextScoped ? Prefs.vpnTargets(this) : new LinkedHashSet<>();
        if (active && scoped == nextScoped && vpnApps.equals(nextApps)) return;
        if (active) stopTunnel();
        scoped = nextScoped;
        vpnApps = nextApps;
        try {
            Builder builder = new Builder();
            builder.setSession("Ad Mute DNS log");
            if (scoped) {
                int allowed = 0;
                for (String pkg : vpnApps) {
                    try {
                        builder.addAllowedApplication(pkg);
                        allowed++;
                    } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {
                    }
                }
                if (allowed == 0) throw new IOException("No selected apps are installed");
                Log.i(TunDnsHandler.TAG, "vpn scoped to " + allowed + " VPN apps: " + vpnApps);
            } else {
                try {
                    builder.addDisallowedApplication(getPackageName());
                } catch (android.content.pm.PackageManager.NameNotFoundException e) {
                    throw new IOException("Cannot exclude DNS resolver app from VPN", e);
                }
                try {
                    builder.addDisallowedApplication(Prefs.PACKAGES[1]);
                    Log.i(TunDnsHandler.TAG, "vpn excludes JioTV+ live TV");
                } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {
                }
            }
            builder.addAddress("10.8.0.2", 30);
            builder.setMtu(1500);
            for (String dns : UPSTREAM_DNS) {
                builder.addRoute(dns, 32);
                builder.addDnsServer(dns);
            }
            addCurrentDnsRoutes(builder);
            Intent configure = new Intent(this, MainActivity.class);
            builder.setConfigureIntent(PendingIntent.getActivity(this, 0, configure, PendingIntent.FLAG_IMMUTABLE));
            ParcelFileDescriptor fd = builder.establish();
            if (fd == null) throw new IOException("VPN tunnel was not created");
            tunnel = fd;
            active = true;
            RUNNING.set(true);
            Prefs.setFilterError(this, "");
            worker = new Thread(() -> readTunnel(fd), "AdMuteDns");
            worker.start();
            Log.i(TunDnsHandler.TAG, "vpn established for DNS logging");
        } catch (Exception e) {
            String message = e.getMessage() == null ? "VPN failed" : e.getMessage();
            Log.e(TunDnsHandler.TAG, "vpn failed: " + message, e);
            Prefs.setFilterError(this, message);
            active = false;
            RUNNING.set(false);
            stopSelf();
        }
    }

    private void addCurrentDnsRoutes(Builder builder) {
        ConnectivityManager manager = getSystemService(ConnectivityManager.class);
        if (manager == null) return;
        Network network = manager.getActiveNetwork();
        if (network == null) return;
        LinkProperties links = manager.getLinkProperties(network);
        if (links == null) return;
        for (InetAddress dns : links.getDnsServers()) {
            String host = dns.getHostAddress();
            if (host == null || host.indexOf(':') >= 0) continue;
            try {
                builder.addRoute(host, 32);
            } catch (IllegalArgumentException e) {
                Log.w(TunDnsHandler.TAG, "skipped dns route " + host);
            }
        }
    }

    private void readTunnel(ParcelFileDescriptor fd) {
        byte[] buffer = new byte[32768];
        try {
            FileInputStream input = new FileInputStream(fd.getFileDescriptor());
            FileOutputStream output = new FileOutputStream(fd.getFileDescriptor());
            while (active) {
                int count = input.read(buffer);
                if (count > 0) {
                    TunDnsHandler.handle(buffer, count, output, Prefs.filterBlock(this),
                            Prefs.customBlockHosts(this));
                } else if (count < 0) {
                    break;
                }
            }
        } catch (IOException e) {
            if (active) Log.w(TunDnsHandler.TAG, "vpn read stopped: " + e.getMessage());
        }
    }

    private void stopTunnel() {
        active = false;
        RUNNING.set(false);
        if (worker != null) {
            worker.interrupt();
            worker = null;
        }
        if (tunnel != null) {
            try {
                tunnel.close();
            } catch (IOException e) {
                Log.d(TunDnsHandler.TAG, "vpn close failed: " + e.getMessage());
            }
            tunnel = null;
        }
    }

    @Override
    public void onDestroy() {
        stopTunnel();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
