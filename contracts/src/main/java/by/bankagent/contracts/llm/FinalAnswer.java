package by.bankagent.contracts.llm;

import java.util.List;

import by.bankagent.contracts.common.Assumption;
import by.bankagent.contracts.common.DataGap;
import org.jspecify.annotations.Nullable;

/**
 * The model's final message of a turn. List fields absent in JSON are read as empty.
 *
 * @param text    answer or question for the user
 * @param missing for {@link FinalKind#CLARIFICATION}: the data the user has to supply, for example "сумма"
 * @param reason  for {@link FinalKind#CLARIFICATION}: why that data is needed
 */
public record FinalAnswer(
        FinalKind kind,
        String text,
        List<LlmFact> facts,
        List<Assumption> assumptions,
        List<DataGap> gaps,
        List<String> missing,
        @Nullable String reason) {

    public FinalAnswer {
        facts = facts == null ? List.of() : List.copyOf(facts);
        assumptions = assumptions == null ? List.of() : List.copyOf(assumptions);
        gaps = gaps == null ? List.of() : List.copyOf(gaps);
        missing = missing == null ? List.of() : List.copyOf(missing);
    }
}
