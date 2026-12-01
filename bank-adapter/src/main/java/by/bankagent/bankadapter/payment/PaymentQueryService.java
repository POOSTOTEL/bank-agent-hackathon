package by.bankagent.bankadapter.payment;

import java.util.ArrayList;
import java.util.List;

import by.bankagent.bankadapter.BankAdapterProperties;
import by.bankagent.bankadapter.bank.BankDocument;
import by.bankagent.bankadapter.bank.BankGateway;
import by.bankagent.bankadapter.bank.DocumentFilter;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentList;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

@Service
class PaymentQueryService {

    private final BankGateway bank;
    private final PaymentDocumentMapper mapper;
    private final PaymentStatusCodes statusCodes;
    private final int pageSize;

    PaymentQueryService(
            BankGateway bank, PaymentDocumentMapper mapper, PaymentStatusCodes statusCodes,
            BankAdapterProperties properties) {
        this.bank = bank;
        this.mapper = mapper;
        this.statusCodes = statusCodes;
        this.pageSize = properties.documentPageSize();
    }

    /** Payments of the client over all pages of the bank, in the bank's order. */
    PaymentList payments(long clientId, PaymentFilter filter) {
        DocumentFilter bankFilter = new DocumentFilter(
                bankStatusId(filter.status()), filter.dateFrom(), filter.dateTo(), filter.favorite());
        List<Payment> payments = allDocuments(clientId, bankFilter).stream().map(mapper::toPayment).toList();
        return new PaymentList(payments);
    }

    /** The bank has no method for a single document, so it is looked up in the client's list. */
    Payment payment(long clientId, long documentId) {
        return allDocuments(clientId, DocumentFilter.NONE).stream()
                .filter(document -> document.id() == documentId)
                .findFirst()
                .map(mapper::toPayment)
                .orElseThrow(() -> new ApiException(CommonErrorCode.DOCUMENT_NOT_FOUND));
    }

    private List<BankDocument> allDocuments(long clientId, DocumentFilter filter) {
        List<BankDocument> documents = new ArrayList<>();
        List<BankDocument> page;
        do {
            page = bank.documents(clientId, filter, pageSize, documents.size());
            documents.addAll(page);
        } while (page.size() == pageSize);
        return documents;
    }

    private @Nullable Integer bankStatusId(@Nullable PaymentStatus status) {
        if (status == null) {
            return null;
        }
        return statusCodes.bankIdOf(status).orElseThrow(() -> new ApiException(CommonErrorCode.MALFORMED_REQUEST));
    }
}
