package by.bankagent.bankadapter.bank;

import java.util.List;

import org.jspecify.annotations.Nullable;

/** Client profile as the bank returns it; only the fields the adapter passes on are read. */
public record BankClientProfile(
        long id, String name, String unp, @Nullable LegalForm type, @Nullable List<String> accounts) {

    /**
     * @param id 1 - legal entity, 2 - sole proprietor
     */
    public record LegalForm(@Nullable Integer id) {
    }
}
