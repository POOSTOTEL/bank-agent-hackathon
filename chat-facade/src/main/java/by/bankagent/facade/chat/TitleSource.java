package by.bankagent.facade.chat;

/** Who gave the chat its title; decides whether a later title may replace it. */
public enum TitleSource {
    /** The placeholder title of a chat that has no message yet. */
    DEFAULT,
    /** The beginning of the first user message. */
    FIRST_MESSAGE,
    /** A short summary written by the model after the first turn. */
    MODEL,
    /** A title chosen by the user; never replaced. */
    USER
}
