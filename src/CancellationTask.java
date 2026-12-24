public class CancellationTask implements Runnable {
    private final BookingService bookingService;
    private final String customerName;
    private final int seatNumber;

    public CancellationTask(BookingService bookingService, String customerName, int seatNumber) {
        this.bookingService = bookingService;
        this.customerName = customerName;
        this.seatNumber = seatNumber;
    }

    @Override
    public void run() {
        try {
            // Simulate processing time (outside any synchronized method)
            Thread.sleep(500);

            // cancelBooking checks everything again inside the lock, in case
            // another thread changed the booking while the customer was confirming
            Booking cancelled = bookingService.cancelBooking(customerName, seatNumber);
            System.out.println("Cancelled: " + cancelled.getCustomerName() + ", seat "
                    + cancelled.getSeatNumber() + ". Seat " + cancelled.getSeatNumber()
                    + " is now available again.");
        } catch (InvalidBookingException e) {
            System.out.println("Cancellation failed: " + e.getMessage());
        } catch (InterruptedException e) {
            // Restore the interrupt status so the caller knows this thread was interrupted
            Thread.currentThread().interrupt();
        }
    }
}
