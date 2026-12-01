package by.bankagent.retrieval.counterparty;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import by.bankagent.retrieval.text.Transliteration;
import by.bankagent.retrieval.text.WordForms;

/**
 * The form of a counterparty name that is stored in the index and compared with a query: lower case,
 * "ё" as "е", no quotes and punctuation, no legal form, Latin letters written in Cyrillic.
 */
public final class CounterpartyName {

    /** Longer wordings first: "открытое акционерное общество" has to go before "акционерное общество". */
    private static final List<String> LEGAL_FORM_WORDINGS = List.of(
            "общество с дополнительной ответственностью",
            "общество с ограниченной ответственностью",
            "частное торговое унитарное предприятие",
            "частное унитарное предприятие",
            "открытое акционерное общество",
            "закрытое акционерное общество",
            "публичное акционерное общество",
            "индивидуальный предприниматель",
            "limited liability company",
            "унитарное предприятие",
            "акционерное общество");

    private static final Set<String> LEGAL_FORMS = Set.of(
            "ооо", "одо", "оао", "зао", "пао", "ао", "ип", "чуп", "чтуп", "уп", "чп", "куп", "руп", "сооо",
            "llc", "ltd", "inc", "jsc", "ojsc", "cjsc", "gmbh");

    private CounterpartyName() {
    }

    /** A name that consists of a legal form only is kept as it is, so that it never becomes empty. */
    public static String normalize(String name) {
        String words = ' ' + WordForms.fold(name).replaceAll("[^\\p{L}\\p{N}]+", " ").strip() + ' ';
        String withoutWordings = words;
        for (String wording : LEGAL_FORM_WORDINGS) {
            withoutWordings = withoutWordings.replace(' ' + wording + ' ', " ");
        }
        String normalized = join(withoutWordings, true);
        return normalized.isEmpty() ? join(words, false) : normalized;
    }

    private static String join(String words, boolean withoutLegalForms) {
        return Arrays.stream(words.strip().split(" "))
                .filter(word -> !word.isEmpty())
                .filter(word -> !(withoutLegalForms && isLegalForm(word)))
                .map(Transliteration::toCyrillic)
                .collect(Collectors.joining(" "));
    }

    /** "OOO" typed in Latin letters is the Russian legal form; "LLC" is an English one and has no Cyrillic spelling. */
    private static boolean isLegalForm(String word) {
        return LEGAL_FORMS.contains(word) || LEGAL_FORMS.contains(Transliteration.toCyrillic(word));
    }
}
