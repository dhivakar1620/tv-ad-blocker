package io.github.divakar.admute;

import android.media.session.PlaybackState;

import java.util.regex.Pattern;

final class AdDetector {
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final Pattern STRONG = Pattern.compile(
            "\\b(advertisement|advertising|advert|sponsored|commercial[ -]break|ad[ -]break|"
                    + "promo(?:tion)?|anuncio|publicidad|reclame|werbung|pubblicita)\\b", FLAGS);
    private static final Pattern STRONG_OTHER = Pattern.compile(
            "广告|विज्ञापन|公開告|إعلان", FLAGS);
    private static final Pattern NUMBERED = Pattern.compile(
            "\\bad\\s*\\d+\\s*(?:of|/)\\s*\\d+\\b|\\b\\d+\\s*(?:of|/)\\s*\\d+\\s*ads?\\b", FLAGS);
    private static final Pattern ID_AD = Pattern.compile("(?:^|[/:._-])ads?(?:[/:._-]|$)", FLAGS);
    private static final long LIMITED_CONTROLS = PlaybackState.ACTION_SEEK_TO
            | PlaybackState.ACTION_FAST_FORWARD | PlaybackState.ACTION_REWIND
            | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SKIP_TO_QUEUE_ITEM;

    private AdDetector() {
    }

    static boolean isAd(Signal signal) {
        if (signal == null) return false;
        if (signal.adFlag) return true;
        if (!signal.playing) return false;
        String text = signal.allText();
        if (STRONG.matcher(text).find() || STRONG_OTHER.matcher(text).find()) return true;
        if (NUMBERED.matcher(text).find()) return true;
        if (ID_AD.matcher(signal.mediaId).find() || ID_AD.matcher(signal.mediaUri).find()) return true;
        return "in.startv.hotstar".equals(signal.pkg) && signal.playing
                && (signal.actions & LIMITED_CONTROLS) == 0;
    }
}
