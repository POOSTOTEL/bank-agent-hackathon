package by.bankagent.mock.document;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;

/**
 * A payment order of one client together with its processing state.
 * Callers that change a document synchronize on it.
 */
class PaymentDocument {

    private final long id;
    private final long clientId;
    private final DocumentType type;
    private final long customerCreatorId;
    private final @Nullable Long postClientCreatorId;
    private final ServiceChannel channel;
    private final Map<PaymentAttribute, String> attributes = new EnumMap<>(PaymentAttribute.class);
    private DocumentStatus status;
    private @Nullable String statusDescription;
    private boolean favorite;
    private @Nullable Instant acceptedAt;

    private PaymentDocument(long id, long clientId, DocumentType type, long customerCreatorId,
                            @Nullable Long postClientCreatorId, ServiceChannel channel, DocumentStatus status) {
        this.id = id;
        this.clientId = clientId;
        this.type = type;
        this.customerCreatorId = customerCreatorId;
        this.postClientCreatorId = postClientCreatorId;
        this.channel = channel;
        this.status = status;
    }

    static PaymentDocument fromSeed(long clientId, DocumentView seed) {
        PaymentDocument document = new PaymentDocument(seed.id(), clientId, seed.docType(),
                seed.customerCreatorId(), seed.postClientCreatorId(), seed.serviceType(),
                DocumentStatus.ofId(seed.status().id()));
        document.statusDescription = seed.status().businessDescription();
        document.favorite = seed.favorite();
        seed.attributes().forEach(attribute -> document.attributes.put(attribute.enumName(), attribute.value()));
        return document;
    }

    static PaymentDocument draft(long id, long clientId, CreateDraftRequest request, String payerUnp, String date) {
        PaymentDocument document = new PaymentDocument(id, clientId, request.docType(),
                request.customerCreatorId(), clientId, request.serviceType(), DocumentStatus.DRAFT);
        document.attributes.put(PaymentAttribute.COMMON_COLUMNS_CUSTOMER_UNP, payerUnp);
        document.attributes.put(PaymentAttribute.COMMON_COLUMNS_DOC_DATE, date);
        document.attributes.put(PaymentAttribute.COMMON_COLUMNS_CUSTOMER_CURRENCY_CODE, RequisiteValidator.BYN);
        document.refreshReadiness();
        return document;
    }

    long id() {
        return id;
    }

    long clientId() {
        return clientId;
    }

    DocumentType type() {
        return type;
    }

    DocumentStatus status() {
        return status;
    }

    @Nullable String statusDescription() {
        return statusDescription;
    }

    boolean isFavorite() {
        return favorite;
    }

    boolean isEditable() {
        return status == DocumentStatus.DRAFT || status == DocumentStatus.READY_TO_SIGN;
    }

    String requisite(PaymentAttribute attribute) {
        return attributes.get(attribute);
    }

    Optional<LocalDate> documentDate() {
        return Optional.ofNullable(attributes.get(PaymentAttribute.COMMON_COLUMNS_DOC_DATE))
                .map(value -> LocalDate.parse(value, BankCalendar.DATE));
    }

    /** Saves requisites; a null value removes the requisite. A null favorite flag keeps the current one. */
    void fill(Map<PaymentAttribute, @Nullable String> changes, @Nullable Boolean newFavorite) {
        changes.forEach((attribute, value) -> {
            if (value == null) {
                attributes.remove(attribute);
            } else {
                attributes.put(attribute, value);
            }
        });
        if (newFavorite != null) {
            favorite = newFavorite;
        }
        refreshReadiness();
    }

    void accept(Instant moment, String receivedAt) {
        status = DocumentStatus.ACCEPTED;
        acceptedAt = moment;
        attributes.put(PaymentAttribute.COMMON_COLUMNS_DATE_RECEIVED, receivedAt);
    }

    boolean isAwaitingExecutionSince(Instant threshold) {
        return status == DocumentStatus.ACCEPTED && acceptedAt != null && !acceptedAt.isAfter(threshold);
    }

    void execute(String executedAt) {
        status = DocumentStatus.EXECUTED;
        attributes.put(PaymentAttribute.COMMON_COLUMNS_DATE_EXECUTION, executedAt);
        attributes.put(PaymentAttribute.COMMON_COLUMNS_DOC_REFERENCE, "IFT%013d".formatted(id));
    }

    void reject(String reason) {
        status = DocumentStatus.REJECTED;
        statusDescription = reason;
    }

    DocumentView toView() {
        var attributeViews = attributes.entrySet().stream()
                .map(entry -> new DocumentView.Attribute(entry.getKey(), entry.getValue()))
                .toList();
        var statusView = new DocumentView.Status(
                status.id(), status.title(), statusDescription, status.iconName(), status.color());
        return new DocumentView(id, attributeViews, type, statusView, customerCreatorId, postClientCreatorId,
                channel, favorite);
    }

    private void refreshReadiness() {
        String missing = Arrays.stream(PaymentAttribute.values())
                .filter(PaymentAttribute::isEditable)
                .filter(attribute -> !attributes.containsKey(attribute))
                .map(Enum::name)
                .collect(Collectors.joining(", "));
        if (missing.isEmpty()) {
            status = DocumentStatus.READY_TO_SIGN;
            statusDescription = null;
        } else {
            status = DocumentStatus.DRAFT;
            statusDescription = "Не заполнены обязательные реквизиты: " + missing;
        }
    }
}
