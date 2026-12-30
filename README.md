# Ad Mute

Mutes the TV's media sound while a streaming app is playing an advert, then unmutes when the programme
comes back. It watches media sessions and notification text from the apps you tick in its screen. The muting
part has no network access and sends nothing anywhere. A separate, off-by-default **Network ad filter (POC)**
row can log the plaintext DNS names the TV asks for around JioHotstar adverts, and an optional test row can
return NXDOMAIN for hosts captured during a real advert. It writes to logcat and sends no telemetry.
For the [Clean Your TV](https://github.com/Gathin23/cleanyourtv) launcher it declares a
[module card](https://github.com/Gathin23/cleanyourtv/blob/main/docs/modules.md): once you answer **Show card** its tile reads "Ad Mute" with an amber glow.
On any other Android TV home the `com.gathin.tvhome.*` manifest entries are ignored and it is an ordinary app.

![Ad Mute on a TV](screenshot.jpg)

| Row | What it does |
|---|---|
| **Notification access** | Opens Android's notification-access screen. Ad Mute needs this to read media sessions and the ad labels some apps post in notifications. `install.sh` grants it over ADB, so no TV UI step is needed. |
| **Auto mute ads** | The on/off switch. On by default; turn it off if you want the TV to play adverts at normal volume. |
| **Debug logging** | Writes what each app's session says to logcat (`adb logcat -s AdMute`). Off by default. |
| **Network ad filter (POC)** | Off by default. Once you accept Android's VPN dialog, it logs plaintext DNS names seen on the TV to `adb logcat -s FilterVpn`. Nothing is blocked, redirected or stored; the value shows how many queries were seen. |
| **VPN only for selected apps** | Off by default. Off routes DNS from every app except JioTV+ live TV through the VPN; On routes it only through the separate `VPN: app` rows below. Changing it while the VPN is on restarts the VPN. ZEE5 bypasses per-app routing on this TV, so leave this Off when testing ZEE5. |
| **Block captured ad hosts (test)** | Off by default and only works while the VPN logger is on. Returns NXDOMAIN for hosts captured during the JioHotstar and ZEE5 test adverts. It stays on unless a watched app reports a playback error. |
| **Ad host suggestions** | Lists ad-like DNS hosts seen around an advert that plays, even if they were not on the built-in list. Tap to review: **Block now** adds them to the VPN's custom restriction list immediately, **Clear** dismisses them. The ad-only report also goes to `adb logcat -s AdMuteAdHosts` and `Android/data/io.github.divakar.admute/files/ad-hosts.log`. |
| **JioHotstar, JioTV+, ZEE5, SonyLIV, Sun NXT** | The apps watched by the muter. Each has its own on/off row. JioTV+ is live TV: it is turned off by default and is never routed through the VPN. |
| **VPN: JioHotstar / JioTV+ / ZEE5 / SonyLIV / Sun NXT** | A second row per app controls only VPN routing. On means that app's DNS goes through the VPN when scoped mode is On. Only JioHotstar starts On; JioTV+ is fixed Off so live TV opens normally. |
| **Test mute / Unmute now** | Mutes and unmutes for two seconds so you can check the TV reacts, without waiting for an advert. |

When an advert is detected the sound is muted for as long as the ad lasts, with an 800 ms confirmation delay
before muting and a 1.5 s grace period before unmuting, so a brief metadata gap does not cut the programme back
in. If the app is force-stopped or its session disappears, the mute is released. A mute left by a previous run is
cleared on start.

## Permissions

| Permission | Why |
|---|---|
| Notification listener (`BIND_NOTIFICATION_LISTENER_SERVICE`) | Reads media-session metadata (title, subtitle, description, media id and the ad flag when an app publishes one) and notification text from the apps you select. The listener is enabled and allowed over ADB by `install.sh`; it is not given access to notification contents from any other app. |
| Foreground service (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`) | Keeps the session watcher alive while Auto mute ads is on, with a quiet, non-removable notification. |
| Start at boot (`RECEIVE_BOOT_COMPLETED`) | Restarts the watcher after a reboot or an update, but only if Auto mute ads was left on. |
| VPN service (`BIND_VPN_SERVICE`, `android.net.VpnService`) | Only for the off-by-default logging POC. Android shows its own consent dialog the first time you turn it on. DNS is intercepted TV-wide by default, or only for ticked apps when that option is On. By default no ad request is blocked or rewritten; the separate test row can return NXDOMAIN for captured hosts. |
| Internet (`INTERNET`) | Lets the logging POC answer each DNS query using Android's own resolver, then return the reply to the app. In TV-wide mode the add-on is excluded from its own VPN so the resolver cannot loop back into the logger; in scoped mode it is outside the allowlist. Muting needs no network. |
| Network state (`ACCESS_NETWORK_STATE`) | Lets the logging POC add the TV's current DNS servers to its routes so DNS queries are not missed. |

Muting the media stream needs no permission. With the logging POC off, nothing leaves the TV. With it on, DNS
names are logged for every app that asks the TV's resolver, and the add-on opens no network sockets of its own;
there are no accounts, telemetry, ads or third-party libraries. Settings stay in the app's own storage (backups
are off).

## Build and install

JDK 17, Android SDK platform 34 with build-tools 34.0.0, and `adb` on your PATH. From the repo root:

```bash
TV_HOST=<tv ip> ./install.sh
```

It builds the app, installs it over ADB, enables the notification listener, allows it with the TV's notification
service (needed on some Android TV builds), permits auto-start, and opens the screen. On Clean Your TV, press
Home to answer **Show card**; on other launchers it just appears in the app drawer. Android cannot grant a VPN
through ADB, so to use the logging POC open the screen, select **Network ad filter (POC)** and accept the VPN
dialog with the remote. To build only: `./gradlew assembleRelease`; the JVM tests run with
`./gradlew testReleaseUnitTest`. Windows users can run `install.ps1 -TvHost <tv ip>`.

To remove it: `TV_HOST=<tv ip> ./install.sh --uninstall`.

The release APK is signed with the debug key so it installs over ADB for sideloading; it is not a Play Store
signing key. Prebuilt APKs are attached to [GitHub Releases](https://github.com/dhivakar1620/tv-ad-blocker/releases).

## Limits

- **Detection is a best guess.** Android has no system-wide "advertisement" signal. The add-on uses the ad flag
  when an app publishes one, otherwise looks for ad-like text in session metadata and notifications, and on
  JioHotstar also uses the fact that an advert removes seek and skip controls. It can miss an advert or, less
  often, mute a programme whose title contains a word like "ad". Debug logging shows what it saw.
- **Only the apps you tick.** Sessions from everything else are ignored. JioTV+ starts off because it is live TV; turn its mute row back on only if you want ads there muted.
- **Ads cannot be skipped here.** JioHotstar's ad session removes `ACTION_SEEK_TO`, fast-forward and play/pause, so public media controls cannot jump through an advert. The add-on only mutes it.
- **The DNS logger alone is not an ad blocker.** It records hostnames only and answers from Android's resolver. The optional test row can return NXDOMAIN for a small local list of hosts seen during JioHotstar and ZEE5 test adverts plus any hosts you add via **Ad host suggestions**; it is not a general filter list. HTTPS, DNS over HTTPS/TLS and TLS SNI are not visible to it. Hostnames marked `AD?` are hints from a local list, not proof that a request is an advert. In TV-wide mode every app except JioTV+ has its DNS logged; in scoped mode only the VPN app rows enter the VPN, which misses ZEE5 on this TV. JioTV+ is always outside the VPN.
- **One VPN at a time.** Android allows one VPN per user profile. Turn the logger off before using another VPN app; if another VPN is active, the Android dialog will replace it.
- **Music unmuted after the ad.** The mute targets `STREAM_MUSIC` only; alarm, ring and system sounds are never
  touched. If sound goes through HDMI ARC or an amplifier, the TV may report a fixed volume and the mute may have
  no effect; use the amplifier's own controls.
- **Notification access is powerful.** It is granted only to this app's listener component, and the add-on never
  stores or sends notification text. Turn off Auto mute ads, or uninstall, to stop it.
- **Memory managers** on 1 GB TVs can stop the foreground service. Open the screen again to restart it.

## Tested on

Skyworth SWTV-20AE (Android TV 10), over ADB: install, notification listener allowed and bound, the screen and
its card prompt, the watcher starting with active media sessions, and the JVM tests for the detector, the
mute/unmute timing, DNS parsing and domain hints, plus enabling the VPN logger and confirming JioHotstar opens
without a connection timeout while DNS replies are returned. A controlled JioHotstar advert was captured with
`FilterVpn` and `AdMute` logs: `pagead2.googlesyndication.com`, `hesads.akamaized.net`, `ad.doubleclick.net`,
`enduser.adsrvr.org` and related measurement hosts appeared before the ad, which lasted about 20 seconds. With
the test blocking row on, the same playback started without an `AdMute` ad session and kept playing. A ZEE5
advert was captured in TV-wide mode: `pubads.g.doubleclick.net`, `vid.pubmatic.com`,
`securepubads.g.doubleclick.net`, `unified.adsafeprotected.com`, `ad.doubleclick.net`,
`creatives.mediacontent.in` and related hosts appeared; `zee5vod.akamaized.net` is content and is not blocked.
Blocking no longer turns itself off on a normal pause or stop; it only reverts if a watched app reports
`STATE_ERROR`. On JioHotstar 26.12.07.0 (December 2026), a captured pre-roll advert additionally queried
`imasdk.googleapis.com`, `hesads-qa-pp.akamaized.net`, `shifu.hotstarext.com`, `vtrk.dv.tech`, `lma.npaw.com`
and `youboranqs01.com`; version 0.3 blocks these (and any `hesads*.akamaized.net` host) so the advert is skipped
instead of playing muted, while `hses*` content streams stay unblocked. Version 0.4 adds the ad-only
`AdMuteAdHosts` log and in-app **Ad host suggestions** so newly seen ad hosts can be restricted in the VPN
without rebuilding. Ad detection was not verified with sound on a real advert: the test TV stays muted because
a baby sleeps nearby.

## Upstream

Built as a standalone app from the `ad-mute` add-on of
[Clean Your TV](https://github.com/Gathin23/cleanyourtv) (MIT, © 2026 Gathin); its module-card hooks and
layout conventions come from that project. Licensed under [MIT](LICENSE), © 2026 divakar.

## Maintainer

divakar
