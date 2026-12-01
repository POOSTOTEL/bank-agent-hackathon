package by.bankagent.mock.common;

import java.time.Duration;
import java.time.ZoneId;
import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("bank-mock")
public record BankMockProperties(ZoneId zone, Iban iban, Sign sign, Execution execution, Seed seed) {

    public record Iban(boolean verifyChecksum) {
    }

    /**
     * @param otpCode      the only one-time password the mock accepts for OTP_SMS signatures
     * @param knownUserIds users that may create and sign documents
     */
    public record Sign(String otpCode, Set<Long> knownUserIds) {
    }

    /**
     * @param delay how long a signed document stays "accepted by bank" before it is executed or rejected
     */
    public record Execution(Duration delay, Duration pollInterval, boolean schedulingEnabled) {
    }

    /**
     * @param location Spring resource location of the directory with seed files, such as {@code classpath:seed/}
     *                 or {@code file:/data/seed/}
     */
    public record Seed(String location) {
    }
}
