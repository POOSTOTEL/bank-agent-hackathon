package by.bankagent.contracts.llm;

/**
 * @param index position of the document in the request
 * @param score relevance from 0 to 1
 */
public record RerankResult(int index, double score) {
}
