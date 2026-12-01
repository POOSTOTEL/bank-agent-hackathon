package by.bankagent.mock.document;

import java.util.Base64;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import by.bankagent.mock.client.ClientDirectory;
import by.bankagent.mock.client.ClientProfile;
import by.bankagent.mock.common.ApiException;
import by.bankagent.mock.common.BankMockProperties;
import by.bankagent.mock.common.BankOperation;
import by.bankagent.mock.common.IdempotencyRegistry;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

@Service
class DocumentService {

    private final ClientDirectory clients;
    private final DocumentStore store;
    private final RequisiteValidator requisiteValidator;
    private final IdempotencyRegistry idempotency;
    private final BankCalendar calendar;
    private final BankMockProperties.Sign signing;

    DocumentService(ClientDirectory clients, DocumentStore store, RequisiteValidator requisiteValidator,
                    IdempotencyRegistry idempotency, BankCalendar calendar, BankMockProperties properties) {
        this.clients = clients;
        this.store = store;
        this.requisiteValidator = requisiteValidator;
        this.idempotency = idempotency;
        this.calendar = calendar;
        this.signing = properties.sign();
    }

    List<DocumentView> list(long clientId, DocumentQuery query) {
        clients.require(clientId);
        return store.findByClient(clientId).stream()
                .filter(query::matches)
                .skip(query.offset())
                .limit(query.limit())
                .map(PaymentDocument::toView)
                .toList();
    }

    long createDraft(long clientId, CreateDraftRequest request, String idempotencyKey) {
        return idempotency.execute(BankOperation.DOCUMENT_CREATE, idempotencyKey, List.of(clientId, request), () -> {
            ClientProfile client = clients.require(clientId);
            if (!signing.knownUserIds().contains(request.customerCreatorId())) {
                throw ApiException.notFound("USER_NOT_FOUND",
                        "Пользователь customerCreatorId=" + request.customerCreatorId() + " не найден");
            }
            return store.add(id -> PaymentDocument.draft(id, clientId, request, client.unp(), calendar.today()))
                    .id();
        });
    }

    DocumentView fill(long clientId, long documentId, FillRequest request) {
        clients.require(clientId);
        PaymentDocument document = store.require(clientId, documentId);
        synchronized (document) {
            if (!document.isEditable()) {
                throw ApiException.conflict("Редактирование запрещено: " + describeStatus(document));
            }
            Map<PaymentAttribute, @Nullable String> changes = editableRequisites(request.attributes());
            changes.forEach((attribute, value) -> {
                if (value != null) {
                    requisiteValidator.validate(clientId, attribute, value);
                }
            });
            document.fill(changes, request.favorite());
            return document.toView();
        }
    }

    DocumentView sign(long clientId, long documentId, SignRequest request, String idempotencyKey) {
        clients.require(clientId);
        return idempotency.execute(BankOperation.DOCUMENT_SIGN, idempotencyKey,
                List.of(clientId, documentId, request), () -> acceptSigned(clientId, documentId, request));
    }

    private DocumentView acceptSigned(long clientId, long documentId, SignRequest request) {
        SignType signType = SignType.parse(request.signType());
        if (signType.isCertificateBased()) {
            requireCertificateSignature(signType, request);
        }
        PaymentDocument document = store.require(clientId, documentId);
        if (!signing.knownUserIds().contains(request.signerId())) {
            throw ApiException.forbidden("У пользователя signerId=" + request.signerId()
                    + " нет права подписи платежных документов");
        }
        synchronized (document) {
            if (document.status() == DocumentStatus.DRAFT) {
                throw ApiException.conflict("Документ id=" + documentId + " не готов к подписанию: "
                        + document.statusDescription());
            }
            if (document.status() != DocumentStatus.READY_TO_SIGN) {
                throw ApiException.conflict("Подписание невозможно: " + describeStatus(document));
            }
            if (signType == SignType.OTP_SMS && !signing.otpCode().equals(request.signature())) {
                throw ApiException.unprocessable("Неверный код подтверждения");
            }
            document.accept(calendar.now(), calendar.dateTime(calendar.now()));
            return document.toView();
        }
    }

    private static void requireCertificateSignature(SignType signType, SignRequest request) {
        if (request.certificateSerial() == null || request.certificateSerial().isBlank()) {
            throw ApiException.badRequest("Поле certificateSerial обязательно для типа подписи " + signType);
        }
        try {
            Base64.getDecoder().decode(request.signature());
        } catch (IllegalArgumentException notBase64) {
            throw ApiException.badRequest("Поле signature должно быть в кодировке Base64");
        }
    }

    private static Map<PaymentAttribute, @Nullable String> editableRequisites(List<FillRequest.Requisite> requisites) {
        Map<PaymentAttribute, @Nullable String> changes = new EnumMap<>(PaymentAttribute.class);
        for (FillRequest.Requisite requisite : requisites) {
            PaymentAttribute attribute = PaymentAttribute.parse(requisite.enumName());
            if (changes.containsKey(attribute)) {
                throw ApiException.badRequest("Реквизит " + attribute + " передан более одного раза");
            }
            if (!attribute.isEditable()) {
                throw ApiException.badRequest("Реквизит " + attribute + " доступен только для чтения");
            }
            String value = requisite.value();
            changes.put(attribute, value == null || value.isEmpty() ? null : value);
        }
        return changes;
    }

    private static String describeStatus(PaymentDocument document) {
        DocumentStatus status = document.status();
        return "документ id=" + document.id() + " находится в статусе '" + status.title() + "' (" + status.id() + ")";
    }
}
