package by.bankagent.retrieval.text;

import java.util.LinkedHashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/** Writes a Latin word in Cyrillic letters, so that "Astra" and "Астра" are compared as the same name. */
public final class Transliteration {

    private static final Map<String, String> LETTER_GROUPS = new LinkedHashMap<>();
    private static final Map<Character, String> LETTERS = Map.ofEntries(
            Map.entry('a', "а"), Map.entry('b', "б"), Map.entry('c', "к"), Map.entry('d', "д"),
            Map.entry('e', "е"), Map.entry('f', "ф"), Map.entry('g', "г"), Map.entry('h', "х"),
            Map.entry('i', "и"), Map.entry('j', "й"), Map.entry('k', "к"), Map.entry('l', "л"),
            Map.entry('m', "м"), Map.entry('n', "н"), Map.entry('o', "о"), Map.entry('p', "п"),
            Map.entry('q', "к"), Map.entry('r', "р"), Map.entry('s', "с"), Map.entry('t', "т"),
            Map.entry('u', "у"), Map.entry('v', "в"), Map.entry('w', "в"), Map.entry('x', "кс"),
            Map.entry('y', "и"), Map.entry('z', "з"));

    static {
        LETTER_GROUPS.put("shch", "щ");
        LETTER_GROUPS.put("zh", "ж");
        LETTER_GROUPS.put("kh", "х");
        LETTER_GROUPS.put("ts", "ц");
        LETTER_GROUPS.put("ch", "ч");
        LETTER_GROUPS.put("sh", "ш");
        LETTER_GROUPS.put("yu", "ю");
        LETTER_GROUPS.put("ya", "я");
        LETTER_GROUPS.put("yo", "е");
        LETTER_GROUPS.put("ju", "ю");
        LETTER_GROUPS.put("ja", "я");
        LETTER_GROUPS.put("ph", "ф");
        LETTER_GROUPS.put("ck", "к");
        LETTER_GROUPS.put("th", "т");
        LETTER_GROUPS.put("ce", "це");
        LETTER_GROUPS.put("ci", "ци");
    }

    private Transliteration() {
    }

    /**
     * @param foldedWord a word in lower case; letters other than Latin are kept as they are
     */
    public static String toCyrillic(String foldedWord) {
        StringBuilder cyrillic = new StringBuilder(foldedWord.length());
        int position = 0;
        while (position < foldedWord.length()) {
            String group = letterGroupAt(foldedWord, position);
            if (group != null) {
                cyrillic.append(LETTER_GROUPS.get(group));
                position += group.length();
                continue;
            }
            char letter = foldedWord.charAt(position);
            String replacement = LETTERS.get(letter);
            if (replacement == null) {
                cyrillic.append(letter);
            } else {
                cyrillic.append(replacement);
            }
            position++;
        }
        return cyrillic.toString();
    }

    private static @Nullable String letterGroupAt(String word, int position) {
        for (String group : LETTER_GROUPS.keySet()) {
            if (word.startsWith(group, position)) {
                return group;
            }
        }
        return null;
    }
}
