package by.bankagent.bankadapter;

import java.time.Duration;
import java.time.ZoneId;
import java.util.Map;

import by.bankagent.contracts.bankadapter.PaymentStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param bankZone         time zone of the dates and times in bank documents
 * @param documentPageSize page size of the document list; the bank allows at most 100
 * @param statusIds        numeric status codes of the bank by the status they mean
 */
@ConfigurationProperties("bank-adapter")
@Validated
public record BankAdapterProperties(
        @NotNull ZoneId bankZone,
        @NotNull @Valid Token token,
        @NotNull @Valid Retry retry,
        @Min(1) @Max(100) int documentPageSize,
        @NotEmpty Map<PaymentStatus, Integer> statusIds,
        @NotNull @Valid DraftDefaults draftDefaults) {

    /**
     * @param signingSecret HMAC key of the JWT the adapter issues for the bank
     * @param ttl           lifetime of an issued token
     */
    public record Token(@NotBlank String signingSecret, @NotNull Duration ttl) {
    }

    /**
     * @param maxAttempts  total number of calls of one bank method, the first one included
     * @param initialDelay pause before the second attempt
     * @param multiplier   factor applied to the pause after every attempt
     * @param maxDelay     upper bound of a pause
     */
    public record Retry(
            @Min(1) int maxAttempts,
            @NotNull Duration initialDelay,
            @DecimalMin("1") double multiplier,
            @NotNull Duration maxDelay) {
    }

    /**
     * Technical requisites of a draft that the caller may leave out.
     *
     * @param serviceType  channel the bank records as the origin of the document
     * @param currencyCode ISO 4217 numeric code; a PAYDOCBY document is always in BYN
     */
    public record DraftDefaults(
            @NotBlank String serviceType,
            @NotBlank String paymentType,
            @NotBlank String paymentUrgency,
            @NotBlank String chargesType,
            @NotBlank String recipientBankCountryCode,
            @NotBlank String currencyCode) {
    }
}
