package by.bankagent.mock.client;

import java.util.List;

import org.jspecify.annotations.Nullable;

public record ClientProfile(
        long id,
        String name,
        Branch branch,
        String unp,
        LegalForm type,
        LawAddress lawAddress,
        @Nullable Contacts contacts,
        List<String> accounts) {

    public record Branch(int id, @Nullable String bic, String nameBic) {
    }

    public record LegalForm(@Nullable Integer id, String nameShort, String description) {
    }

    public record LawAddress(String address, String country, @Nullable String region, @Nullable String zip) {
    }

    public record Contacts(@Nullable String chiefName, @Nullable String chiefPhone) {
    }
}
