package by.bankagent.bankadapter.payment;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import by.bankagent.bankadapter.BankAdapterProperties;
import by.bankagent.bankadapter.bank.BankAttribute;
import by.bankagent.bankadapter.bank.BankDocument;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.Money;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Turns the EAV requisites of a bank document into a typed payment. */
@Component
class PaymentDocumentMapper {

    private static final Logger log = LoggerFactory.getLogger(PaymentDocumentMapper.class);

    private final PaymentStatusCodes statusCodes;
    private final ZoneId bankZone;

    PaymentDocumentMapper(PaymentStatusCodes statusCodes, BankAdapterProperties properties) {
        this.statusCodes = statusCodes;
        this.bankZone = properties.bankZone();
    }

    /**
     * A requisite that is absent, empty or malformed becomes null; an attribute the adapter does not
     * know is reported in the log, because the typed payment has no place for it.
     */
    Payment toPayment(BankDocument document) {
        Map<PaymentAttribute, String> requisites = filledRequisites(document);
        return new Payment(
                document.id(),
                statusOf(document),
                document.status().businessDescription(),
                parsed(document, requisites, PaymentAttribute.COMMON_COLUMNS_DOC_DATE,
                        value -> LocalDate.parse(value, BankFormats.DATE)),
                requisites.get(PaymentAttribute.COMMON_COLUMNS_DOC_NUMBER),
                parsed(document, requisites, PaymentAttribute.COMMON_COLUMNS_AMOUNT, Money::parse),
                parsed(document, requisites, PaymentAttribute.COMMON_COLUMNS_CUSTOMER_CURRENCY_CODE,
                        PaymentDocumentMapper::alphabeticCurrency),
                requisites.get(PaymentAttribute.PAYMENT_PURPOSE),
                requisites.get(PaymentAttribute.COMMON_COLUMNS_CUSTOMER_ACCOUNT),
                requisites.get(PaymentAttribute.COMMON_COLUMNS_CUSTOMER_UNP),
                requisites.get(PaymentAttribute.COMMON_COLUMNS_CONTRAGENT),
                requisites.get(PaymentAttribute.COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER),
                requisites.get(PaymentAttribute.COMMON_COLUMNS_CONTRAGENT_ACCOUNT),
                requisites.get(PaymentAttribute.CONTRAGENT_BANK_NAME),
                requisites.get(PaymentAttribute.COMMON_COLUMNS_CONTRAGENT_BANK_BIC),
                requisites.get(PaymentAttribute.COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE),
                requisites.get(PaymentAttribute.PAYMENT_TYPE),
                requisites.get(PaymentAttribute.PAYMENT_URGENCY),
                requisites.get(PaymentAttribute.CHARGES_TYPE),
                requisites.get(PaymentAttribute.COMMON_COLUMNS_DOC_REFERENCE),
                parsed(document, requisites, PaymentAttribute.COMMON_COLUMNS_DATE_RECEIVED, this::bankMoment),
                parsed(document, requisites, PaymentAttribute.COMMON_COLUMNS_DATE_EXECUTION, this::bankMoment),
                document.favorite(),
                document.customerCreatorId());
    }

    /** Names, as in the typed payment, of the requisites a client must fill and the document still lacks. */
    List<String> unfilledRequisites(BankDocument document) {
        Map<PaymentAttribute, String> requisites = filledRequisites(document);
        return PaymentAttribute.editable().stream()
                .filter(attribute -> !requisites.containsKey(attribute))
                .map(PaymentAttribute::requisiteName)
                .toList();
    }

    private PaymentStatus statusOf(BankDocument document) {
        PaymentStatus status = statusCodes.statusOf(document.status().id());
        if (status == PaymentStatus.UNKNOWN) {
            log.warn("Document {} has an unknown status code {}", document.id(), document.status().id());
        }
        return status;
    }

    private static Map<PaymentAttribute, String> filledRequisites(BankDocument document) {
        Map<PaymentAttribute, String> requisites = new EnumMap<>(PaymentAttribute.class);
        List<BankAttribute> attributes = document.attributes() == null ? List.of() : document.attributes();
        for (BankAttribute attribute : attributes) {
            PaymentAttribute.ofBankName(attribute.enumName()).ifPresentOrElse(
                    known -> putIfFilled(requisites, known, attribute.value()),
                    () -> log.warn("Document {} has an unknown attribute {}; its value is not passed on",
                            document.id(), attribute.enumName()));
        }
        return requisites;
    }

    private static void putIfFilled(
            Map<PaymentAttribute, String> requisites, PaymentAttribute attribute, @Nullable String value) {
        if (value != null && !value.isBlank()) {
            requisites.put(attribute, value);
        }
    }

    private static <T> @Nullable T parsed(
            BankDocument document, Map<PaymentAttribute, String> requisites, PaymentAttribute attribute,
            Function<String, T> parser) {
        String value = requisites.get(attribute);
        if (value == null) {
            return null;
        }
        try {
            return parser.apply(value);
        } catch (IllegalArgumentException | DateTimeException malformed) {
            log.warn("Document {} has a malformed value of {}; the requisite is left empty",
                    document.id(), attribute);
            return null;
        }
    }

    private static String alphabeticCurrency(String numericCode) {
        return CurrencyCodes.alphabetic(numericCode)
                .orElseThrow(() -> new IllegalArgumentException("Unknown currency code " + numericCode));
    }

    private Instant bankMoment(String value) {
        return LocalDateTime.parse(value, BankFormats.DATE_TIME).atZone(bankZone).toInstant();
    }
}
