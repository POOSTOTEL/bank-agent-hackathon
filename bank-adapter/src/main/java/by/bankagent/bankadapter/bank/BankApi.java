package by.bankagent.bankadapter.bank;

import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PatchExchange;
import org.springframework.web.service.annotation.PostExchange;

/** The seven methods of the bank API. Responses are entities because the audit records the HTTP status. */
@HttpExchange(url = "/api/v1", accept = "application/json")
interface BankApi {

    @GetExchange("/clients/{id}")
    ResponseEntity<BankClientProfile> clientProfile(
            @RequestHeader Map<String, String> headers, @PathVariable long id);

    @GetExchange("/accounts/{accountNumber}/balance")
    ResponseEntity<BankBalance> balance(
            @RequestHeader Map<String, String> headers, @PathVariable String accountNumber);

    @GetExchange("/clients/{id}/counterparties")
    ResponseEntity<List<BankCounterparty>> counterparties(
            @RequestHeader Map<String, String> headers,
            @PathVariable long id,
            @RequestParam(required = false) @Nullable String name,
            @RequestParam(required = false) @Nullable String unp);

    /**
     * @param dateFrom ISO date, inclusive
     * @param dateTo   ISO date, inclusive
     */
    @GetExchange("/clients/{id}/documents")
    ResponseEntity<List<BankDocument>> documents(
            @RequestHeader Map<String, String> headers,
            @PathVariable long id,
            @RequestParam String docType,
            @RequestParam(required = false) @Nullable Integer statusId,
            @RequestParam(required = false) @Nullable String dateFrom,
            @RequestParam(required = false) @Nullable String dateTo,
            @RequestParam(required = false) @Nullable Boolean isFavorite,
            @RequestParam int limit,
            @RequestParam int offset);

    @PostExchange("/clients/{id}/documents")
    ResponseEntity<BankCreatedDocument> createDocument(
            @RequestHeader Map<String, String> headers, @PathVariable long id, @RequestBody BankDraftRequest request);

    @PatchExchange("/clients/{id}/documents/{documentId}")
    ResponseEntity<BankDocument> fillDocument(
            @RequestHeader Map<String, String> headers,
            @PathVariable long id,
            @PathVariable long documentId,
            @RequestBody BankFillRequest request);

    @PostExchange("/clients/{id}/documents/{documentId}/sign")
    ResponseEntity<BankDocument> signDocument(
            @RequestHeader Map<String, String> headers,
            @PathVariable long id,
            @PathVariable long documentId,
            @RequestBody BankSignRequest request);
}
