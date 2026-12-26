import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class BookingService {
    private final Event event;
    private final List<Booking> bookings = new ArrayList<>();
    private final List<Integer> availableSeats = new ArrayList<>();
    private final List<Booking> paidBookings = new ArrayList<>();


    public BookingService(Event event) {
        this.event = event;

        // Initialize availableSeats with the numbers 1 through event.getTotalSeats() in the constructor.
        for (int seat = 1; seat <= event.getTotalSeats(); seat++) {
            availableSeats.add(seat);
        }
    }

    // Book one seat. Kept so existing code (BookingTask) still works; it reuses bookSeats.
    public synchronized Booking bookingSeat(String customerName, int seatNumber)
            throws InvalidBookingException{
        return bookSeats(customerName, List.of(seatNumber)).get(0);
    }

    // Book several seats for one customer, all-or-nothing.
    // Thread safety: the method is synchronized, so checking that every seat is free
    // and then booking them happens as ONE atomic step. No other thread can book
    // one of these seats in between the check and the booking.
    public synchronized List<Booking> bookSeats(String customerName, List<Integer> seatNumbers)
            throws InvalidBookingException {

         if (customerName == null || customerName.isBlank())
            {
                throw new InvalidBookingException("Customer name cannot be empty.");
            }       
        if (seatNumbers == null || seatNumbers.isEmpty()) {
            throw new InvalidBookingException("No seat numbers were given.");
        }

        // Step 1: check every seat first and collect all problems
        List<String> problems = new ArrayList<>();
        List<Integer> checkedSeats = new ArrayList<>();

        for (int seatNumber : seatNumbers) {
            if (checkedSeats.contains(seatNumber)) {
                problems.add(seatNumber + " (entered more than once)");
            } else if (seatNumber < 1 || seatNumber > event.getTotalSeats()) {
                problems.add(seatNumber + " (invalid, valid seats are 1 to " + event.getTotalSeats() + ")");
            } else if (!availableSeats.contains(seatNumber)) {
                problems.add(seatNumber + " (already booked)");
            }
            checkedSeats.add(seatNumber);
        }

        // Step 2: if any seat has a problem, book nothing
        if (!problems.isEmpty()) {
            throw new InvalidBookingException("No seats were booked. Problem seat(s): "
                    + String.join(", ", problems));
        }

        // Step 3: every seat is fine, so book them all with the same booking time
        LocalDateTime bookedAt = LocalDateTime.now();
        List<Booking> newBookings = new ArrayList<>();

        for (int seatNumber : seatNumbers) {
            availableSeats.remove(Integer.valueOf(seatNumber));

            Booking booking = new Booking(customerName, seatNumber, bookedAt, Event.SEAT_PRICE);
            bookings.add(booking);
            newBookings.add(booking);
        }
        return newBookings;
    }

    // Find the booking of this customer for this seat (used to show it before cancelling).
    // Throws InvalidBookingException if the seat is invalid, not booked, or booked by someone else.
    public synchronized Booking findCustomerBooking(String customerName, int seatNumber)
            throws InvalidBookingException {
        validateSeat(seatNumber);

        Booking found = null;
        for (Booking booking : bookings) {
            if (booking.getSeatNumber() == seatNumber) {
                found = booking;
                break;
            }
        }

        if (found == null) {
            throw new InvalidBookingException("Seat " + seatNumber + " is not booked.");
        }
        if (!isSameCustomer(found.getCustomerName(), customerName)) {
            throw new InvalidBookingException("Seat " + seatNumber
                    + " is booked by a different customer. Only that customer can cancel it.");
        }
        return found;
    }

    // Cancel a booking and make the seat available again.
    // Thread safety: synchronized makes "find the booking + remove it + return the seat"
    // one atomic step, so two threads cannot cancel the same booking, and no thread
    // can book the seat while it is half-cancelled.
    // (Calling findCustomerBooking is fine: the thread already holds this lock,
    // and Java locks are re-entrant.)
    public synchronized Booking cancelBooking(String customerName, int seatNumber)
            throws InvalidBookingException {
        Booking booking = findCustomerBooking(customerName, seatNumber);

        bookings.remove(booking);
        paidBookings.remove(booking);

        // Put the seat back and keep the list in ascending order
        availableSeats.add(seatNumber);
        Collections.sort(availableSeats);

        return booking;
    }

    // Check whether a booking has been paid
    public synchronized boolean isPaid(Booking booking) {
        return paidBookings.contains(booking);
    }

    // Return a new list of this customer's bookings that are not paid yet
    public synchronized List<Booking> getUnpaidBookings(String customerName) {
        List<Booking> unpaid = new ArrayList<>();
        for (Booking booking : bookings) {
            if (isSameCustomer(booking.getCustomerName(), customerName)
                    && !paidBookings.contains(booking)) {
                unpaid.add(booking);
            }
        }
        return unpaid;
    }

    // Pay for several bookings, all-or-nothing.
    // Thread safety: synchronized, so the payment timer cannot cancel a booking
    // between the check and marking it as paid.
    public synchronized boolean payBookings(List<Booking> toPay) {
        for (Booking booking : toPay) {
            if (!bookings.contains(booking) || paidBookings.contains(booking)) {
                return false;   // a booking was cancelled or already paid: change nothing
            }
        }
        paidBookings.addAll(toPay);
        return true;
    }

    // Cancel the bookings in the list that still exist and are not paid.
    // Returns the bookings that were actually cancelled.
    public synchronized List<Booking> cancelUnpaidBookings(List<Booking> toCancel) {
        List<Booking> cancelled = new ArrayList<>();
        for (Booking booking : toCancel) {
            if (bookings.contains(booking) && !paidBookings.contains(booking)) {
                bookings.remove(booking);
                availableSeats.add(booking.getSeatNumber());
                cancelled.add(booking);
            }
        }
        Collections.sort(availableSeats);
        return cancelled;
    }

    // returning available seats
    public synchronized List<Integer> getAvailableSeats(){
        return new ArrayList<>(availableSeats);
    }

    // returning or displaying the successful booking records
    public synchronized List<Booking> getBookings(){
        return new ArrayList<>(bookings);
    }

    // displaying the summary
    public synchronized void displaySummary() {
        System.out.println("\n========== EVENT SUMMARY ==========");
        System.out.println("Event: " + event.getEventName());
        System.out.println("Total seats: " + event.getTotalSeats());
        System.out.println("Available seats: " + availableSeats);
        System.out.println("Seats booked: " + bookings.size());

        if (bookings.isEmpty()) {
            System.out.println("\nNo bookings yet.");
            System.out.println("TOTAL REVENUE: " + Event.formatRM(BigDecimal.ZERO));
            System.out.println("UNPAID AMOUNT: " + Event.formatRM(BigDecimal.ZERO));
            System.out.println("===================================");
            return;
        }

        // Width of the name column = longest customer name (at least 8 characters)
        int nameWidth = 8;
        for (Booking booking : bookings) {
            nameWidth = Math.max(nameWidth, booking.getCustomerName().length());
        }

        // 1. Table of all bookings
        System.out.println("\n---------------- BOOKINGS ----------------");
        String rowFormat = "%-5s  %-" + nameWidth + "s  %-19s  %-10s  %s%n";
        System.out.printf(rowFormat, "Seat", "Customer", "Booked at", "Price", "Status");
        for (Booking booking : bookings) {
            String status = paidBookings.contains(booking) ? "Paid" : "Unpaid";
            System.out.printf(rowFormat, booking.getSeatNumber(), booking.getCustomerName(),
                    booking.getFormattedBookedAt(), Event.formatRM(booking.getPrice()), status);
        }

        // 2. Group bookings by customer (case-insensitive).
        // LinkedHashMap keeps customers in the order they first booked.
        Map<String, List<Booking>> bookingsByCustomer = new LinkedHashMap<>();
        for (Booking booking : bookings) {
            String key = booking.getCustomerName().trim().toLowerCase();
            bookingsByCustomer.computeIfAbsent(key, k -> new ArrayList<>()).add(booking);
        }

        System.out.println("\n---------- AMOUNT PER CUSTOMER ----------");
        BigDecimal totalRevenue = BigDecimal.ZERO;   // paid bookings only
        BigDecimal unpaidAmount = BigDecimal.ZERO;   // bookings still waiting for payment

        for (List<Booking> customerBookings : bookingsByCustomer.values()) {
            String displayName = customerBookings.get(0).getCustomerName();  // first spelling used
            List<Integer> seats = new ArrayList<>();
            BigDecimal customerTotal = BigDecimal.ZERO;

            for (Booking booking : customerBookings) {
                seats.add(booking.getSeatNumber());
                customerTotal = customerTotal.add(booking.getPrice());

                if (paidBookings.contains(booking)) {
                    totalRevenue = totalRevenue.add(booking.getPrice());
                } else {
                    unpaidAmount = unpaidAmount.add(booking.getPrice());
                }
            }
            Collections.sort(seats);

            System.out.printf("%-" + nameWidth + "s  Seats %-12s %d x %s = %s%n",
                    displayName, seats, seats.size(),
                    Event.formatRM(Event.SEAT_PRICE), Event.formatRM(customerTotal));
        }

        // 3. Grand totals for the event
        System.out.println("TOTAL REVENUE: " + Event.formatRM(totalRevenue));
        System.out.println("UNPAID AMOUNT: " + Event.formatRM(unpaidAmount));
        System.out.println("===================================");
    }

    // Throw InvalidBookingException when the seat number is outside the event range.
    private void validateSeat(int seatNumber) throws InvalidBookingException {
        if(seatNumber <1 || seatNumber > event.getTotalSeats()){
            throw new InvalidBookingException("Invalid seat number: " + seatNumber
                    + ". Valid seats are 1 to "
                    + event.getTotalSeats());
        }
    }

    // Compare two customer names, ignoring extra spaces and upper/lower case
    private static boolean isSameCustomer(String name1, String name2) {
        return name1.trim().equalsIgnoreCase(name2.trim());
    }
}
