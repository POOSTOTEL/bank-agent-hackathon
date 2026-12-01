package by.bankagent.mock.document;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;

import by.bankagent.mock.common.BankMockProperties;
import org.springframework.stereotype.Component;

/** Dates and times of documents in the bank's time zone and formats. */
@Component
class BankCalendar {

    static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd.MM.uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd.MM.uuuu HH:mm:ss");

    private final Clock clock;
    private final BankMockProperties properties;

    BankCalendar(Clock clock, BankMockProperties properties) {
        this.clock = clock;
        this.properties = properties;
    }

    Instant now() {
        return clock.instant();
    }

    String today() {
        return DATE.format(LocalDate.ofInstant(now(), properties.zone()));
    }

    String dateTime(Instant moment) {
        return DATE_TIME.format(moment.atZone(properties.zone()));
    }
}
