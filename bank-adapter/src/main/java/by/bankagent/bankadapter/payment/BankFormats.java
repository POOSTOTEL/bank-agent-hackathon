package by.bankagent.bankadapter.payment;

import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;

/** Formats of dates in document requisites. */
final class BankFormats {

    static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd.MM.uuuu").withResolverStyle(ResolverStyle.STRICT);
    static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("dd.MM.uuuu HH:mm:ss").withResolverStyle(ResolverStyle.STRICT);

    private BankFormats() {
    }
}
