package by.bankagent.retrieval.counterparty;

import by.bankagent.retrieval.text.WordForms;

/**
 * How well a normalized query matches a normalized counterparty name, from 0 to 1. Words are compared
 * by edit distance, as written and without the case ending, so a word form or a typo still matches.
 * Every word of the query has to be found in the name; words of the name that the query does not
 * mention lower the score only slightly: "вектор" matches "вектор плюс" a little worse than "вектор".
 */
public final class NameSimilarity {

    /** Share of the score lost when none of the name's words but the matched one is mentioned in the query. */
    static final double UNMENTIONED_WORDS_PENALTY = 0.15;

    /** Words at least this similar are the same word: a name word matched this well counts as mentioned. */
    static final double SAME_WORD_SIMILARITY = 0.7;

    private NameSimilarity() {
    }

    public static double score(String normalizedQuery, String normalizedName) {
        if (normalizedQuery.isEmpty() || normalizedName.isEmpty()) {
            return 0;
        }
        String[] queryWords = normalizedQuery.split(" ");
        String[] nameWords = normalizedName.split(" ");
        boolean[] mentioned = new boolean[nameWords.length];
        double queryWordsFound = 0;
        for (String queryWord : queryWords) {
            int closest = closestWord(queryWord, nameWords);
            double similarity = wordSimilarity(queryWord, nameWords[closest]);
            queryWordsFound += similarity;
            if (similarity >= SAME_WORD_SIMILARITY) {
                mentioned[closest] = true;
            }
        }
        double unmentionedShare = 1 - (double) count(mentioned) / nameWords.length;
        return queryWordsFound / queryWords.length * (1 - UNMENTIONED_WORDS_PENALTY * unmentionedShare);
    }

    private static int closestWord(String queryWord, String[] nameWords) {
        int closest = 0;
        for (int index = 1; index < nameWords.length; index++) {
            if (wordSimilarity(queryWord, nameWords[index]) > wordSimilarity(queryWord, nameWords[closest])) {
                closest = index;
            }
        }
        return closest;
    }

    static double wordSimilarity(String queryWord, String nameWord) {
        String queryStem = WordForms.stem(queryWord);
        String nameStem = WordForms.stem(nameWord);
        // The mixed pairs cover a name that itself ends like a case ending: "телекому" - "телеком".
        return Math.max(
                Math.max(editSimilarity(queryWord, nameWord), editSimilarity(queryStem, nameStem)),
                Math.max(editSimilarity(queryStem, nameWord), editSimilarity(queryWord, nameStem)));
    }

    private static double editSimilarity(String first, String second) {
        int longest = Math.max(first.length(), second.length());
        return 1 - (double) editDistance(first, second) / longest;
    }

    /** Number of insertions, deletions, substitutions and swaps of adjacent letters that turn one word into the other. */
    static int editDistance(String first, String second) {
        int[][] distance = new int[first.length() + 1][second.length() + 1];
        for (int i = 0; i <= first.length(); i++) {
            distance[i][0] = i;
        }
        for (int j = 0; j <= second.length(); j++) {
            distance[0][j] = j;
        }
        for (int i = 1; i <= first.length(); i++) {
            for (int j = 1; j <= second.length(); j++) {
                int substitution = first.charAt(i - 1) == second.charAt(j - 1) ? 0 : 1;
                distance[i][j] = Math.min(
                        Math.min(distance[i - 1][j] + 1, distance[i][j - 1] + 1),
                        distance[i - 1][j - 1] + substitution);
                if (isSwap(first, second, i, j)) {
                    distance[i][j] = Math.min(distance[i][j], distance[i - 2][j - 2] + 1);
                }
            }
        }
        return distance[first.length()][second.length()];
    }

    private static boolean isSwap(String first, String second, int i, int j) {
        return i > 1 && j > 1
                && first.charAt(i - 1) == second.charAt(j - 2)
                && first.charAt(i - 2) == second.charAt(j - 1);
    }

    private static int count(boolean[] flags) {
        int count = 0;
        for (boolean flag : flags) {
            if (flag) {
                count++;
            }
        }
        return count;
    }
}
