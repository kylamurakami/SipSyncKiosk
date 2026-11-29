import java.util.List;

/** The single hard-coded Staff / Barista account. */
public class Staff extends User {
    public Staff() { super(1, "Staff / Barista", "staff", "staff123"); }

    @Override public String getRole() { return "Staff"; }

    public List<Order> viewIncomingOrders() { return DataStore.get().getOrders(); }
    public void confirmPayment(Order o) {
        if (o.isCancelled()) return;                 // a cancelled order can no longer be paid
        o.getPayment().confirmPayment();
        DataStore.get().save();                      // save right away, not only on the timer
    }
    public boolean updateOrderStatus(Order o) {
        boolean ok = o.updateStatus();
        if (ok) DataStore.get().save();
        return ok;
    }
    /** Cancels an order that has not been paid. Returns false if it was already paid or started. */
    public boolean cancelOrder(Order o) {
        boolean ok = o.cancel();
        if (ok) DataStore.get().save();
        return ok;
    }
}
