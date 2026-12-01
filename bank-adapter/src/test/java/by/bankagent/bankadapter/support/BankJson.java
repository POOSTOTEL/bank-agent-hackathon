package by.bankagent.bankadapter.support;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

/** Bodies the bank answers with, in its own formats. */
public final class BankJson {

    private BankJson() {
    }

    /** The common error format of the bank. */
    public static String error(int status, String message) {
        return """
                {"timestamp": "2026-12-01T06:30:00Z", "status": %d, "error": "Error", "message": "%s",
                 "path": "/api/v1/clients/2000000020"}""".formatted(status, message);
    }

    /** The error format of the balance method. */
    public static String codedError(String code, String message) {
        return """
                {"timestamp": "2026-12-01T09:30:00+03:00", "requestId": "8f14e45f-ceea-467f-a8d2-1f0f2a5e8b11",
                 "error": {"code": "%s", "message": "%s"}}""".formatted(code, message);
    }

    public static String profile(long clientId, String... accounts) {
        String accountList = List.of(accounts).stream()
                .map(account -> "\"" + account + "\"")
                .collect(Collectors.joining(", "));
        return """
                {"id": %d, "name": "Индивидуальный предприниматель Васин Александр Сергеевич",
                 "branch": {"id": 57, "bic": "BPSBBY2X", "nameBic": "ОАО 'СБЕР БАНК' Г.МИНСК"},
                 "unp": "791006979",
                 "type": {"id": 2, "nameShort": "ИП", "description": "Индивидуальный предприниматель"},
                 "lawAddress": {"address": "Минская ул. 3", "country": "БЕЛАРУСЬ"},
                 "accounts": [%s]}""".formatted(clientId, accountList);
    }

    public static String balance(String account, String amount) {
        return """
                {"accountNumber": "%s", "clientId": 2000000020,
                 "currency": {"code": "933", "alphaCode": "BYN"}, "balance": "%s"}""".formatted(account, amount);
    }

    /** An executed payment with every requisite filled. */
    public static String executedDocument(long id) {
        return document(id, 17041, "Исполнен", null, false, """
                {"enumName": "PAYMENT_TYPE", "value": "1"},
                {"enumName": "COMMON_COLUMNS_CUSTOMER_UNP", "value": "791006979"},
                {"enumName": "CONTRAGENT_BANK_NAME", "value": "ОАО 'СБЕР БАНК' Г.МИНСК"},
                {"enumName": "PAYMENT_PURPOSE", "value": "Арендная плата за июнь 2026 г."},
                {"enumName": "PAYMENT_URGENCY", "value": "21"},
                {"enumName": "CHARGES_TYPE", "value": "1"},
                {"enumName": "COMMON_COLUMNS_DOC_DATE", "value": "04.06.2026"},
                {"enumName": "COMMON_COLUMNS_DOC_NUMBER", "value": "2026001"},
                {"enumName": "COMMON_COLUMNS_CUSTOMER_ACCOUNT", "value": "BY23BPSB30121962750139330010"},
                {"enumName": "COMMON_COLUMNS_CUSTOMER_CURRENCY_CODE", "value": "933"},
                {"enumName": "COMMON_COLUMNS_CONTRAGENT", "value": "ООО Бизнес-центр Меридиан"},
                {"enumName": "COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER", "value": "200000116"},
                {"enumName": "COMMON_COLUMNS_CONTRAGENT_ACCOUNT", "value": "BY42BPSB30121962750139500000"},
                {"enumName": "COMMON_COLUMNS_CONTRAGENT_BANK_BIC", "value": "BPSBBY2X"},
                {"enumName": "COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE", "value": "112"},
                {"enumName": "COMMON_COLUMNS_AMOUNT", "value": "1450.00"},
                {"enumName": "COMMON_COLUMNS_DATE_RECEIVED", "value": "04.06.2026 16:22:14"},
                {"enumName": "COMMON_COLUMNS_DATE_EXECUTION", "value": "04.06.2026 16:25:13"},
                {"enumName": "COMMON_COLUMNS_DOC_REFERENCE", "value": "IFT%013d"}""".formatted(id));
    }

    /**
     * @param businessDescription null when the bank gives no comment on the status
     * @param attributes          JSON objects of the array {@code attributes}, comma-separated
     */
    public static String document(
            long id, int statusId, String statusName, String businessDescription, boolean favorite,
            String attributes) {
        String description = businessDescription == null ? "null" : "\"" + businessDescription + "\"";
        return """
                {"id": %d, "attributes": [%s], "docType": "PAYDOCBY",
                 "status": {"id": %d, "name": "%s", "businessDescription": %s,
                            "iconName": "Success", "statusColor": "#21A19A"},
                 "customerCreatorId": 30700047, "postClientCreatorId": 2000000020,
                 "serviceType": "MOBILE_CLIENT", "isFavorite": %s}"""
                .formatted(id, attributes, statusId, statusName, description, favorite);
    }

    /** A page of executed payments with consecutive identifiers. */
    public static String executedDocuments(long firstId, int count) {
        List<String> documents = new ArrayList<>();
        LongStream.range(firstId, firstId + count).forEach(id -> documents.add(executedDocument(id)));
        return "[" + String.join(",", documents) + "]";
    }
}
