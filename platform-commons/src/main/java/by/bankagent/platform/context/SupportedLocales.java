package by.bankagent.platform.context;

import java.util.List;
import java.util.Locale;

/** Languages of user-facing texts: Russian by default, English on request. */
public final class SupportedLocales {

    public static final Locale RUSSIAN = Locale.of("ru");
    public static final Locale DEFAULT = RUSSIAN;
    public static final List<Locale> ALL = List.of(RUSSIAN, Locale.ENGLISH);

    private SupportedLocales() {
    }

    /** The supported locale with the same language, or the default one. */
    public static Locale nearest(Locale requested) {
        return ALL.stream()
                .filter(locale -> locale.getLanguage().equals(requested.getLanguage()))
                .findFirst()
                .orElse(DEFAULT);
    }
}
