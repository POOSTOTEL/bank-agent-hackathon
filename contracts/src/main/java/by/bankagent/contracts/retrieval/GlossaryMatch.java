package by.bankagent.contracts.retrieval;

/**
 * @param matchedText the fragment of the user's text as written, for example "платёжку"
 * @param term        the glossary term it matched, for example "платёжка"
 * @param canonical   the expansion, for example "платёжное поручение"
 */
public record GlossaryMatch(String matchedText, String term, String canonical, GlossaryCategory category) {
}
