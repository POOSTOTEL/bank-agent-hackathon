package by.bankagent.mock.document;

import java.util.Arrays;

import by.bankagent.mock.common.ApiException;

enum SignType {
    GOS_ECP(true),
    MOBILE_ECP(true),
    OTP_SMS(false);

    private final boolean certificateBased;

    SignType(boolean certificateBased) {
        this.certificateBased = certificateBased;
    }

    static SignType parse(String name) {
        return Arrays.stream(values())
                .filter(type -> type.name().equals(name))
                .findFirst()
                .orElseThrow(() -> ApiException.badRequest("Неизвестный тип подписи " + name));
    }

    boolean isCertificateBased() {
        return certificateBased;
    }
}
