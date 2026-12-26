import java.util.List;

// Countdown for the payment step: when the time is over, the unpaid bookings are cancelled.
public class PaymentTask implements Runnable {
    private final BookingService bookingService;
    private final List<Booking> bookings;
    private final long timeLimitMillis;

    public PaymentTask(BookingService bookingService, List<Booking> bookings, long timeLimitMillis) {
        this.bookingService = bookingService;
        this.bookings = bookings;
        this.timeLimitMillis = timeLimitMillis;
    }

    @Override
    public void run() {
        try {
            // Wait for the time limit (not inside any synchronized method)
            Thread.sleep(timeLimitMillis);

            // Bookings that were paid in the meantime are skipped by cancelUnpaidBookings
            List<Booking> cancelled = bookingService.cancelUnpaidBookings(bookings);
            if (!cancelled.isEmpty()) {
                System.out.println("\nPayment time is over. Your booking(s) were cancelled. "
                        + "Please make a new booking. Press Enter to continue.");
            }
        } catch (InterruptedException e) {
            // Interrupted means the payment is finished, so the timer just ends
            Thread.currentThread().interrupt();
        }
    }
}
