package io.github.divakar.admute;

final class Signal {
    final String pkg;
    final boolean playing;
    final boolean error;
    final boolean adFlag;
    final String title;
    final String subtitle;
    final String description;
    final String mediaId;
    final String mediaUri;
    final long actions;
    String notification;

    Signal(String pkg, boolean playing, boolean adFlag, String title, String subtitle,
           String description, String mediaId, String mediaUri, String notification) {
        this(pkg, playing, adFlag, title, subtitle, description, mediaId, mediaUri, notification, 0, false);
    }

    Signal(String pkg, boolean playing, boolean adFlag, String title, String subtitle,
           String description, String mediaId, String mediaUri, String notification, long actions) {
        this(pkg, playing, adFlag, title, subtitle, description, mediaId, mediaUri, notification, actions, false);
    }

    Signal(String pkg, boolean playing, boolean adFlag, String title, String subtitle,
           String description, String mediaId, String mediaUri, String notification, long actions, boolean error) {
        this.pkg = pkg == null ? "" : pkg;
        this.playing = playing;
        this.error = error;
        this.adFlag = adFlag;
        this.title = text(title);
        this.subtitle = text(subtitle);
        this.description = text(description);
        this.mediaId = text(mediaId);
        this.mediaUri = text(mediaUri);
        this.notification = text(notification);
        this.actions = actions;
    }

    String allText() {
        return title + " " + subtitle + " " + description + " " + notification;
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }
}
