package by.bankagent.mock.document;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

/** Document in the canonical JSON shape of the bank API; also the shape of the seed files. */
public record DocumentView(
        long id,
        List<Attribute> attributes,
        DocumentType docType,
        Status status,
        long customerCreatorId,
        @Nullable Long postClientCreatorId,
        ServiceChannel serviceType,
        @JsonProperty("isFavorite") boolean favorite) {

    public record Attribute(PaymentAttribute enumName, @Nullable String value) {
    }

    public record Status(
            int id,
            String name,
            @Nullable String businessDescription,
            String iconName,
            String statusColor) {
    }
}
