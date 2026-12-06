package dev.rclient.compat;

/** What the chat (ChatComponentMixin) tells Solar's click-to-copy: its wrapped lines, scroll and messages. */
public interface ChatAccess {
    int rclient$scroll();

    int rclient$lineCount();

    int rclient$linesPerPage();

    /** Is wrapped line i (0 = newest) the bottom line of its message? */
    boolean rclient$endOfEntry(int line);

    /** Text of message m (0 = newest) as it arrived, without Solar's timestamp or repeat count; null if there is none. */
    String rclient$messageText(int message);
}
