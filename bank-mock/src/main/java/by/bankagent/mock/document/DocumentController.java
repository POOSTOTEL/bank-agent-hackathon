package by.bankagent.mock.document;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import by.bankagent.mock.common.BankEndpoint;
import by.bankagent.mock.common.BankOperation;
import by.bankagent.mock.common.RequestHeaders;
import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/clients/{id}/documents")
class DocumentController {

    private final DocumentService documents;

    DocumentController(DocumentService documents) {
        this.documents = documents;
    }

    @GetMapping
    @BankEndpoint(BankOperation.DOCUMENT_LIST)
    List<DocumentView> list(@PathVariable long id,
                            @RequestParam(required = false) @Nullable String docType,
                            @RequestParam(required = false) @Nullable Integer statusId,
                            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) @Nullable LocalDate dateFrom,
                            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) @Nullable LocalDate dateTo,
                            @RequestParam(required = false) @Nullable Boolean isFavorite,
                            @RequestParam(defaultValue = "20") int limit,
                            @RequestParam(defaultValue = "0") int offset) {
        return documents.list(id, new DocumentQuery(docType, statusId, dateFrom, dateTo, isFavorite, limit, offset));
    }

    @PostMapping
    @BankEndpoint(BankOperation.DOCUMENT_CREATE)
    ResponseEntity<CreatedDocument> create(@PathVariable long id,
                                           @RequestHeader(RequestHeaders.IDEMPOTENCY_KEY) String idempotencyKey,
                                           @Valid @RequestBody CreateDraftRequest request) {
        long documentId = documents.createDraft(id, request, idempotencyKey);
        URI location = URI.create("/api/v1/clients/" + id + "/documents/" + documentId);
        return ResponseEntity.created(location).body(new CreatedDocument(documentId));
    }

    @PatchMapping("/{documentId}")
    @BankEndpoint(BankOperation.DOCUMENT_FILL)
    DocumentView fill(@PathVariable long id, @PathVariable long documentId,
                      @Valid @RequestBody FillRequest request) {
        return documents.fill(id, documentId, request);
    }

    @PostMapping("/{documentId}/sign")
    @BankEndpoint(BankOperation.DOCUMENT_SIGN)
    DocumentView sign(@PathVariable long id, @PathVariable long documentId,
                      @RequestHeader(RequestHeaders.IDEMPOTENCY_KEY) String idempotencyKey,
                      @Valid @RequestBody SignRequest request) {
        return documents.sign(id, documentId, request, idempotencyKey);
    }

    record CreatedDocument(long id) {
    }
}
