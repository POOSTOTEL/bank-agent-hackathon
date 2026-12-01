package by.bankagent.audit.journal.api;

import by.bankagent.audit.journal.EventCursor;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

/** Binds the {@code cursor} query parameter; a text that is not a cursor is answered as a malformed request. */
@Component
class EventCursorConverter implements Converter<String, EventCursor> {

    @Override
    public EventCursor convert(String encoded) {
        return EventCursor.decode(encoded);
    }
}
