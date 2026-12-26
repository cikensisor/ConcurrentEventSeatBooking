
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public class SeatBookingApplication {

    private static final Scanner input = new Scanner(System.in);
    private static final long PAYMENT_LIMIT_MILLIS = 180_000; // 3 minutes

    public static void main(String[] args) {

        // Validate event details
        String eventName = readRequiredText("Enter event name: ");

        int totalSeats = readOptionalPositiveInt("Enter total number of seats (press Enter for default 10): ", 10);

        Event event = new Event(eventName, totalSeats);
        BookingService bookingService = new BookingService(event);

        StatusMonitor monitor = new StatusMonitor(bookingService, 5000);
        Thread monitorThread = new Thread(monitor, "Monitor");
        monitorThread.start();

        ExecutorService executor = Executors.newFixedThreadPool(3);

        boolean isRunning = true;
        try {
            while (isRunning) {
                System.out.println(
                        "\n==================== EVENT BOOKING MENU ===================="
                                + "\n1. Book seat(s) (" + Event.formatRM(Event.SEAT_PRICE) + " per seat)."
                                + "\n2. Submit concurrent bookings."
                                + "\n3. View available seats."
                                + "\n4. View confirmed bookings."
                                + "\n5. Cancel a booking"
                                + "\n6. Summary"
                                + "\n7. Payment"
                                + "\n8. Exit"
                                + "\n============================================================"
                );

                int choice = readInt("Enter your option: ");
                switch (choice) {
                    // Case 1: One customer books one or more seats
                    case 1 -> bookSeats(executor, bookingService, totalSeats);

                    // Case 2: Multiple concurrent bookings
                    case 2 -> {
                        // Use the safe input helpers, so letters or empty names never crash the app
                        String name1 = readRequiredText("Enter customer name: ");
                        int seatNumber1 = readInt("Enter the seat number (1-" + totalSeats + "): ");

                        String name2 = readRequiredText("Enter customer name: ");
                        int seatNumber2 = readInt("Enter the seat number (1-" + totalSeats + "): ");

                        Future<?> future1 = executor.submit(new BookingTask(bookingService, name1, seatNumber1));
                        Future<?> future2 = executor.submit(new BookingTask(bookingService, name2, seatNumber2));

                        // Wait for both tasks to finish.
                        // An unexpected error in one task is printed and the menu continues.
                        try {
                            future1.get();
                        } catch (ExecutionException e) {
                            printBookingError(name1, e);
                        }
                        try {
                            future2.get();
                        } catch (ExecutionException e) {
                            printBookingError(name2, e);
                        }
                    }

                    // Case 3: Available seats
                    case 3 -> System.out.println(
                            "Available seats: "
                                    + bookingService.getAvailableSeats()
                    );

                    // Case 4: Confirmed bookings (with booking date/time and price)
                    case 4 -> {
                        List<Booking> bookings =
                                bookingService.getBookings();

                        if (bookings.isEmpty()) {
                            System.out.println("No confirmed bookings.");
                        } else {
                            System.out.println("Confirmed bookings:");

                            for (Booking booking : bookings) {
                                String status = bookingService.isPaid(booking) ? "[PAID]" : "[UNPAID]";
                                System.out.println(booking + " " + status);
                            }
                        }
                    }

                    // Case 5: Cancel a booking
                    case 5 -> cancelBooking(bookingService, totalSeats);

                    // Case 6: Summary
                    case 6 -> bookingService.displaySummary();

                    // Case 7: Pay for all unpaid bookings
                    case 7 -> payForBookings(bookingService);

                    // Case 8: Exit
                    case 8 -> {
                        isRunning = false;
                        System.out.println("Exiting application...");
                    }

                    default -> System.out.println(
                            "Invalid menu choice. Please try again."
                    );
                }
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.out.println("Application interrupted.");

        } finally {
            // Stop accepting new tasks and finish queued tasks
            executor.shutdown();

            try {
                if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                    executor.shutdownNow();
                }
            } catch (InterruptedException e) {
                executor.shutdownNow();
                Thread.currentThread().interrupt();
            }

            // Stop monitor and wait for its thread to finish
            monitor.stopMonitoring();
            monitorThread.interrupt();

            try {
                monitorThread.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }

            System.out.println("\nFinal event summary:");
            bookingService.displaySummary();

            input.close();
        }
    }

    // Option 1: one customer books one or more seats (all-or-nothing) on a worker thread
    private static void bookSeats(ExecutorService executor, BookingService bookingService,
                                  int totalSeats) throws InterruptedException {
        String customerName = readRequiredText("Enter your name: ");
        List<Integer> seatNumbers = readSeatNumbers(
                "Enter seat number(s) (1-" + totalSeats + ", e.g. 3,5,7): ");

        // The booking runs on the thread pool; the result comes back through the Future
        Future<List<Booking>> future =
                executor.submit(() -> bookingService.bookSeats(customerName, seatNumbers));

        try {
            // Wait for this booking before showing the menu again
            List<Booking> newBookings = future.get();

            // Show what is due; payment is done later with option 7
            List<Integer> seats = new ArrayList<>();
            BigDecimal amountDue = BigDecimal.ZERO;
            for (Booking booking : newBookings) {
                seats.add(booking.getSeatNumber());
                amountDue = amountDue.add(booking.getPrice());
            }
            System.out.println("Booked seat(s) " + seats + " for " + customerName + ".");
            System.out.println("Amount due: " + Event.formatRM(amountDue)
                    + ". Please pay using option 7 (Payment).");
        } catch (ExecutionException e) {
            // e.g. InvalidBookingException: a seat is taken or invalid, nothing was booked
            printBookingError(customerName, e);
        }
    }

    // Option 7: the customer pays for all their unpaid bookings at once.
    // The 3-minute timer starts only now, not when the seats were booked.
    private static void payForBookings(BookingService bookingService) throws InterruptedException {
        String customerName = readRequiredText("Enter your name: ");
        List<Booking> unpaid = bookingService.getUnpaidBookings(customerName);

        if (unpaid.isEmpty()) {
            System.out.println("You have no unpaid bookings.");
            return;
        }

        // List the bookings to pay for and the total
        System.out.println("\nUnpaid bookings:");
        List<Integer> seats = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (Booking booking : unpaid) {
            System.out.println("Seat " + booking.getSeatNumber() + "  booked at "
                    + booking.getFormattedBookedAt() + "  " + Event.formatRM(booking.getPrice()));
            seats.add(booking.getSeatNumber());
            total = total.add(booking.getPrice());
        }
        System.out.println("Total to pay: " + Event.formatRM(total));

        // Start the countdown on its own thread
        Thread timerThread = new Thread(
                new PaymentTask(bookingService, unpaid, PAYMENT_LIMIT_MILLIS), "PaymentTimer");
        timerThread.start();
        System.out.println("You have 3 minutes to pay.");

        // Ask until the account number is valid, or stop once the timer has finished
        String accountNumber = null;
        while (timerThread.isAlive()) {
            System.out.print("Enter bank account number (8-16 digits): ");
            String value = input.nextLine().trim();

            if (!timerThread.isAlive()) {
                break;   // time ran out while the customer was typing
            }
            if (value.matches("\\d{8,16}")) {
                accountNumber = value;
                break;
            }
            System.out.println("Invalid account number. Please enter 8 to 16 digits.");
        }

        // payBookings is all-or-nothing: false if the timer already cancelled the bookings
        boolean paid = false;
        if (accountNumber != null) {
            paid = bookingService.payBookings(unpaid);
        }

        // Stop the timer thread and wait for it to finish
        timerThread.interrupt();
        timerThread.join();

        if (paid) {
            String lastFour = accountNumber.substring(accountNumber.length() - 4);
            System.out.println("\n----------------- RECEIPT -----------------");
            System.out.println("Customer   : " + unpaid.get(0).getCustomerName());
            System.out.println("Seats      : " + seats);
            System.out.println("Total paid : " + Event.formatRM(total));
            System.out.println("Account    : ****" + lastFour);
            System.out.println("-------------------------------------------");
        } else {
            System.out.println("Payment failed. Please make a new booking.");
        }
    }

    // Option 5: cancel one booking after the customer confirms
    private static void cancelBooking(BookingService bookingService, int totalSeats)
            throws InterruptedException {
        String customerName = readRequiredText("Enter your name: ");
        int seatNumber = readInt("Enter seat number to cancel (1-" + totalSeats + "): ");

        try {
            // Show the booking first (also checks that the seat belongs to this customer)
            Booking booking = bookingService.findCustomerBooking(customerName, seatNumber);
            System.out.println("Booking found: " + booking);

            System.out.print("Confirm cancellation? (Y/N): ");
            String answer = input.nextLine().trim();

            if (!answer.equalsIgnoreCase("Y")) {
                System.out.println("Cancellation aborted. The booking was kept.");
                return;
            }

            // Remember whether it was paid, because cancelling removes it from the paid list
            boolean wasPaid = bookingService.isPaid(booking);

            // Run the cancellation on its own thread, then wait for it before showing the menu
            Thread cancellationThread = new Thread(
                    new CancellationTask(bookingService, customerName, seatNumber), "Cancellation");
            cancellationThread.start();
            cancellationThread.join();

            // Refund only if the booking was really cancelled and had been paid.
            // No join(): the refund runs in the background so the menu stays usable.
            boolean wasCancelled = !bookingService.getBookings().contains(booking);
            if (wasCancelled && wasPaid) {
                Thread refundThread = new Thread(new RefundTask(booking), "Refund");
                refundThread.start();
                refundThread.join();
            }

        } catch (InvalidBookingException e) {
            System.out.println("Cancellation failed: " + e.getMessage());
        }
    }

    // Read text that must not be empty
    private static String readRequiredText(String message) {
        while (true) {
            System.out.print(message);
            String value = input.nextLine().trim();

            if (!value.isEmpty()) {
                return value;
            }

            System.out.println("Input cannot be empty. Please try again.");
        }
    }

    // Read any whole number; ask again until the input is valid
    private static int readInt(String message) {

        while (true) {
            System.out.print(message);
            String value = input.nextLine().trim();

            try {
                int number = Integer.parseInt(value);
                return number;

            } catch (NumberFormatException e) {
                System.out.println(
                        "Invalid input. Please enter a whole number."
                );
            }
        }
    }

    // Read one or more seat numbers separated by commas, e.g. "3, 5, 7".
    // Asks again if a value is not a whole number or a seat is repeated.
    // (Seat range and availability are checked by BookingService.)
    private static List<Integer> readSeatNumbers(String message) {
        while (true) {
            System.out.print(message);
            String value = input.nextLine().trim();

            if (value.isEmpty()) {
                System.out.println("Input cannot be empty. Please try again.");
                continue;
            }

            List<Integer> seatNumbers = new ArrayList<>();
            String error = null;

            for (String part : value.split(",")) {
                String text = part.trim();
                try {
                    int seatNumber = Integer.parseInt(text);

                    if (seatNumbers.contains(seatNumber)) {
                        error = "Seat " + seatNumber + " is entered more than once.";
                        break;
                    }
                    seatNumbers.add(seatNumber);

                } catch (NumberFormatException e) {
                    error = "'" + text + "' is not a whole number.";
                    break;
                }
            }

            if (error == null) {
                return seatNumbers;
            }
            System.out.println("Invalid input. " + error + " Example: 3,5,7");
        }
    }

    // Read positive seat count, or use the default when Enter is pressed
    private static int readOptionalPositiveInt(
            String message, int defaultValue) {

        while (true) {
            System.out.print(message);
            String value = input.nextLine().trim();

            if (value.isEmpty()) {
                return defaultValue;
            }
            try {
                int number = Integer.parseInt(value);

                // 0 or negative would make new Event(...) throw, so ask again instead
                if (number > 0) {
                    return number;
                }
            } catch (NumberFormatException e) {
                // not a number: fall through to the message below
            }
            System.out.println("Invalid input. Enter a positive whole number.");
        }
    }

    // Print the reason a submitted booking failed
    private static void printBookingError(
            String customerName, ExecutionException e) {

        Throwable cause = e.getCause();

        String message = cause != null
                ? cause.getMessage()
                : e.getMessage();

        System.out.println(
                "Booking failed for " + customerName + ": " + message
        );
    }
}
