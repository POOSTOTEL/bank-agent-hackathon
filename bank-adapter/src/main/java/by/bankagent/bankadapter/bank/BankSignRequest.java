package by.bankagent.bankadapter.bank;

/**
 * @param signature for {@code OTP_SMS} the one-time password itself
 */
record BankSignRequest(long signerId, String signType, String signature) {

    /** Keeps the one-time password out of logs. */
    @Override
    public String toString() {
        return "BankSignRequest[signerId=" + signerId + ", signType=" + signType + ", signature=***]";
    }
}
