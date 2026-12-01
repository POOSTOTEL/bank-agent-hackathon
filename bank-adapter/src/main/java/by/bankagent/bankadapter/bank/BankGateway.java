package by.bankagent.bankadapter.bank;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import by.bankagent.bankadapter.BankAdapterProperties;
import by.bankagent.contracts.common.BankOperation;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.HeaderNames;
import by.bankagent.platform.context.CallContext;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

/**
 * The bank API for the rest of the adapter. Every method is one bank operation with the headers the
 * bank requires, retries and audit; a failure is an {@link ApiException} with a common error code.
 */
@Component
public class BankGateway {

    private static final String PAYMENT_ORDER = "PAYDOCBY";
    private static final String ONE_TIME_PASSWORD = "OTP_SMS";
    private static final String BEARER = "Bearer ";

    private final BankApi api;
    private final BankCaller caller;
    private final BankTokenIssuer tokens;
    private final String serviceType;

    BankGateway(BankApi api, BankCaller caller, BankTokenIssuer tokens, BankAdapterProperties properties) {
        this.api = api;
        this.caller = caller;
        this.tokens = tokens;
        this.serviceType = properties.draftDefaults().serviceType();
    }

    public BankClientProfile clientProfile(long clientId) {
        Map<String, String> headers = headers(clientId);
        return caller.execute(BankOperation.CLIENT_PROFILE, () -> api.clientProfile(headers, clientId));
    }

    /** The token is issued for {@code clientId}: the bank refuses an account of another client. */
    public BankBalance balance(long clientId, String account) {
        Map<String, String> headers = headers(clientId);
        return caller.execute(BankOperation.ACCOUNT_BALANCE, () -> api.balance(headers, account));
    }

    public List<BankCounterparty> counterparties(long clientId, @Nullable String name, @Nullable String unp) {
        Map<String, String> headers = headers(clientId);
        return caller.execute(BankOperation.COUNTERPARTIES, () -> api.counterparties(headers, clientId, name, unp));
    }

    /** One page of the client's payment orders, ordered as the bank orders them. */
    public List<BankDocument> documents(long clientId, DocumentFilter filter, int limit, int offset) {
        Map<String, String> headers = headers(clientId);
        String dateFrom = isoDate(filter.dateFrom());
        String dateTo = isoDate(filter.dateTo());
        return caller.execute(BankOperation.DOCUMENT_LIST, () -> api.documents(headers, clientId, PAYMENT_ORDER,
                filter.statusId(), dateFrom, dateTo, filter.favorite(), limit, offset));
    }

    /**
     * Creates an empty draft of a payment order.
     *
     * @param userId         bank user recorded as the creator
     * @param idempotencyKey key of the calling service; the same key returns the same draft
     * @return identifier of the draft
     */
    public long createDraft(long clientId, long userId, String idempotencyKey) {
        Map<String, String> headers = headers(clientId, BankOperation.DOCUMENT_CREATE, idempotencyKey);
        BankDraftRequest request = new BankDraftRequest(PAYMENT_ORDER, serviceType, userId);
        return caller.execute(BankOperation.DOCUMENT_CREATE, () -> api.createDocument(headers, clientId, request)).id();
    }

    /**
     * Sets the given requisites of a draft. The bank takes no idempotency key here, yet repeating the
     * call is safe: it assigns the same values again.
     */
    public BankDocument fillDraft(long clientId, long documentId, List<BankAttribute> requisites) {
        Map<String, String> headers = headers(clientId);
        BankFillRequest request = new BankFillRequest(requisites);
        return caller.execute(BankOperation.DOCUMENT_FILL,
                () -> api.fillDocument(headers, clientId, documentId, request));
    }

    /**
     * Signs a document with a one-time password.
     *
     * @param userId         bank user recorded as the signer
     * @param idempotencyKey key of the calling service; the same key never signs twice
     */
    public BankDocument sign(long clientId, long documentId, long userId, String otp, String idempotencyKey) {
        Map<String, String> headers = headers(clientId, BankOperation.DOCUMENT_SIGN, idempotencyKey);
        BankSignRequest request = new BankSignRequest(userId, ONE_TIME_PASSWORD, otp);
        return caller.execute(BankOperation.DOCUMENT_SIGN,
                () -> api.signDocument(headers, clientId, documentId, request));
    }

    /** Formatted here: left to the HTTP client, a date would be written in the locale of the request. */
    private static @Nullable String isoDate(@Nullable LocalDate date) {
        return date == null ? null : DateTimeFormatter.ISO_LOCAL_DATE.format(date);
    }

    private Map<String, String> headers(long clientId) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put(HttpHeaders.AUTHORIZATION, BEARER + tokens.tokenFor(clientId));
        // The inbound filter keeps only a UUID in the context; outside a request there is none at all.
        headers.put(HeaderNames.REQUEST_ID, CallContext.requestId().orElseGet(() -> UUID.randomUUID().toString()));
        return headers;
    }

    private Map<String, String> headers(long clientId, BankOperation operation, String callerKey) {
        Map<String, String> headers = headers(clientId);
        headers.put(HeaderNames.IDEMPOTENCY_KEY, bankIdempotencyKey(clientId, operation, callerKey));
        return headers;
    }

    /**
     * The bank accepts only a UUID, the caller's key is any string: the UUID is derived from the key,
     * so a repeated call gets the same one. Client and operation are mixed in to keep keys apart when
     * a caller reuses one key for the draft and for its signature.
     */
    private static String bankIdempotencyKey(long clientId, BankOperation operation, String callerKey) {
        if (callerKey.isBlank()) {
            throw new ApiException(CommonErrorCode.MALFORMED_REQUEST);
        }
        String name = clientId + ":" + operation.name() + ":" + callerKey;
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)).toString();
    }
}
