package by.bankagent.contracts.llm;

import java.util.List;

/**
 * @param defaultProfile id of the profile used when a request names none
 */
public record ModelProfileList(List<ModelProfile> items, String defaultProfile) {

    public ModelProfileList {
        items = List.copyOf(items);
    }
}
