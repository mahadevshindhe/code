package com.sysdesign.polyglot;

/**
 * The tempting design: write the database, then write the search index from the same request.
 * There is no transaction spanning both, so a failure between them leaves the stores disagreeing,
 * with nothing that will ever repair it.
 */
public final class DualWriteService {

    private final OrderDb db;
    private final SearchIndex search;

    public DualWriteService(OrderDb db, SearchIndex search) {
        this.db = db;
        this.search = search;
    }

    /** Returns true if both writes happened. */
    public boolean placeOrder(long id, String text, long amountCents, String day) {
        OrderEvent e = db.save(id, text, amountCents, day); // committed
        try {
            search.accept(e);
            return true;
        } catch (RuntimeException ex) {
            return false; // the order exists, the index will never hear of it; retrying here risks double side effects
        }
    }
}
