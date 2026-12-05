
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
                                + "\n5. Summary"
                                + "\n6. Exit"
                                + "\n7. Cancel a booking"
                                + "\n============================================================"
                );

                int choice = readInt("Enter your option: ");
                switch (choice) {
                    // Case 1: One customer books one or more seats
                    case 1 -> bookSeats(executor, bookingService, totalSeats);

                    // Case 2: Multiple concurrent bookings
//                    case 2 -> {
//                        int count = readInt("Number of booking requests: ");
//
//                        List<Future<?>> futures = new ArrayList<>();
//                        List<String> customerNames = new ArrayList<>();
//
//                        // Submit all requests before waiting for results
//                        for (int i = 1; i <= count; i++) {
//                            System.out.println("\nRequest " + i);
//
//                            String customerName =
//                                    readRequiredText("Enter your name: ");
//
//                            int seatNumber = readInt("Enter seat number (1-" + totalSeats + "): ");
//                            customerNames.add(customerName);
//                            futures.add(executor.submit(new BookingTask(bookingService, customerName, seatNumber)));
//                            futures.get(i-1).get();
//                        }
//
//                        System.out.println(
//                                "\nAll requests submitted. Results:"
//                        );

                        // Collect results only after every task is submitted
//                        for (int i = 0; i < futures.size(); i++) {
//                            try {
//                                Object result = futures.get(i).get();
//
//                                System.out.println(
//                                        "Booking successful: " + result
//                                );
//                            } catch (ExecutionException e) {
//                                System.out.println("Booking failed for "+futures.get(i).get()+e.getCause());
//                            }
//                        }
//                    }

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
                                System.out.println(booking);
                            }
                        }
                    }

                    // Case 5: Summary
                    case 5 -> bookingService.displaySummary();

                    // Case 6: Exit
                    case 6 -> {
                        isRunning = false;
                        System.out.println("Exiting application...");
                    }

                    // Case 7: Cancel a booking
                    case 7 -> cancelBooking(bookingService, totalSeats);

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
            printReceipt(newBookings);
        } catch (ExecutionException e) {
            // e.g. InvalidBookingException: a seat is taken or invalid, nothing was booked
            printBookingError(customerName, e);
        }
    }

    // Print a receipt after a successful booking
    private static void printReceipt(List<Booking> newBookings) {
        Booking first = newBookings.get(0);   // all seats share the same customer and time

        List<Integer> seats = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (Booking booking : newBookings) {
            seats.add(booking.getSeatNumber());
            total = total.add(booking.getPrice());
        }

        System.out.println("\n----------------- RECEIPT -----------------");
        System.out.println("Customer  : " + first.getCustomerName());
        System.out.println("Seats     : " + seats);
        System.out.println("Booked at : " + first.getFormattedBookedAt());
        System.out.println("Amount    : " + seats.size() + " x " + Event.formatRM(Event.SEAT_PRICE)
                + " = " + Event.formatRM(total));
        System.out.println("-------------------------------------------");
    }

    // Option 7: cancel one booking after the customer confirms
    private static void cancelBooking(BookingService bookingService, int totalSeats) {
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

            // cancelBooking checks everything again inside the lock, in case
            // another thread changed the booking while we waited for the answer
            Booking cancelled = bookingService.cancelBooking(customerName, seatNumber);
            System.out.println("Cancelled: " + cancelled.getCustomerName() + ", seat "
                    + cancelled.getSeatNumber() + ". Seat " + cancelled.getSeatNumber()
                    + " is now available again.");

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
