import java.io.FileWriter;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class StatusMonitor implements Runnable{
    private static final String LOG_FILE = "status.log";
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private volatile boolean running = true;
    private final BookingService bookingService;
    private final long intervalMillis;

    StatusMonitor(BookingService bookingService,long intervalMillis){
        if(bookingService == null)
            throw new IllegalArgumentException("Booking Service cannot be null");

        if(intervalMillis < 1)
            throw new IllegalArgumentException("Monitoring interval should be positive");

        this.bookingService = bookingService;
        this.intervalMillis = intervalMillis;
    }

    @Override
    public void run(){
        while(running){
            try {
                Thread.sleep(intervalMillis);
            }catch (InterruptedException ex){
                Thread.currentThread().interrupt();
                break;
            }

            // Write the status to a file instead of the console, so the menu is not interrupted
            int available = bookingService.getAvailableSeats().size();
            int booked = bookingService.getBookings().size();
            String line = LocalDateTime.now().format(TIME_FORMAT)
                    + " | Available seats: " + available
                    + " | Booked seats: " + booked;

            // true = append mode; try-with-resources closes the file automatically
            try (FileWriter writer = new FileWriter(LOG_FILE, true)) {
                writer.write(line + System.lineSeparator());
            } catch (IOException e) {
                System.out.println("[Monitor] Could not write to " + LOG_FILE + ": " + e.getMessage());
                break;
            }
        }

        System.out.println("[Monitor] Monitoring stopped.");
    }

    // stop monitoring
    public void stopMonitoring(){
        running = false;
    }


}
