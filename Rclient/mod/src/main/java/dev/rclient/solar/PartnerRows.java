package dev.rclient.solar;

/**
 * Implemented by mixins: ServerSelectionList (how many Solar rows sit above the player's saved servers) and
 * ServerSelectionList.OnlineServerEntry (whether a row is a Solar partner row, never part of the saved list).
 */
public final class PartnerRows {
    private PartnerRows() {}

    public interface List {
        /** Rows (header + partners) above the first saved server; 0 when there are no partner rows. */
        int rclient$offset();

        /** Swaps saved servers a and b in the ServerList and moves their rows (indices among the saved servers). */
        void rclient$moveSaved(int a, int b);
    }

    public interface Row {
        boolean rclient$isPartner();

        /** The admin's description shown on line 2, or "". */
        String rclient$description();

        void rclient$markPartner(String description);
    }

    /** Set while a partner row is constructed, so its favicon texture doesn't share a saved server's. */
    public static final ThreadLocal<Boolean> CREATING = ThreadLocal.withInitial(() -> false);

    public static boolean isPartner(Object entry) {
        return entry instanceof Row r && r.rclient$isPartner();
    }
}
