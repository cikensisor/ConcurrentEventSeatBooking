// Simulated refund for a paid booking that was cancelled. Runs on its own thread.
public class RefundTask implements Runnable {
    private final Booking booking;

    public RefundTask(Booking booking) {
        this.booking = booking;
    }

    @Override
    public void run() {
        String amount = Event.formatRM(booking.getPrice());
        try {
            System.out.println("[Refund] Processing " + amount + " for " + booking.getCustomerName() + "...");

            // Simulate the time the bank needs to process the refund
            Thread.sleep(3000);

            System.out.println("[Refund] " + amount + " has been refunded to " + booking.getCustomerName()
                    + " for seat " + booking.getSeatNumber() + ".");
        } catch (InterruptedException e) {
            // Restore the interrupt status and end
            Thread.currentThread().interrupt();
        }
    }
}
