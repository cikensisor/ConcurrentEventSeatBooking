public class BookingTask implements Runnable {
    private final BookingService bookingService;
    private final String customerName;
    private final int seatNumber;

    public BookingTask(BookingService bookingService, String customerName, int seatNumber) {
        this.bookingService = bookingService;
        this.customerName = customerName;
        this.seatNumber = seatNumber;
    }

    @Override
    public void run(){
        String separator = "============================================================";
        StringBuilder message = new StringBuilder();
        message.append(separator).append("\n");

        try{
            Booking booking = bookingService.bookingSeat(customerName,seatNumber);
            message.append("Booking successful for ").append(customerName)
                    .append(". Seat ").append(booking.getSeatNumber())
                    .append(" booked at ").append(booking.getFormattedBookedAt()).append(".\n");
        }catch (InvalidBookingException exception){
            message.append("Booking failed for ").append(customerName)
                    .append(": ").append(exception.getMessage()).append("\n");
        }
        finally {
            message.append("Attempt ended!\n").append(separator);
            System.out.println(message);
        }
    }
}
