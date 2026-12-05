import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class Booking {
    // One shared formatter for all bookings (DateTimeFormatter is immutable and thread-safe)
    public static final DateTimeFormatter DATE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private final String customerName;
    private final int seatNumber;
    private final LocalDateTime bookedAt;   // when the booking was made
    private final BigDecimal price;         // amount paid for this seat

    public Booking(String customerName, int seatNumber, LocalDateTime bookedAt, BigDecimal price) {
        this.customerName = customerName;
        this.seatNumber = seatNumber;
        this.bookedAt = bookedAt;
        this.price = price;
    }

    public String getCustomerName() {
        return customerName;
    }

    public int getSeatNumber() {
        return seatNumber;
    }

    public LocalDateTime getBookedAt() {
        return bookedAt;
    }

    public BigDecimal getPrice() {
        return price;
    }

    // Booking time as text, e.g. 05/12/2026 17:50:01
    public String getFormattedBookedAt() {
        return bookedAt.format(DATE_TIME_FORMAT);
    }

    @Override
    public String toString() {
        return "Booking{" +
                "customerName='" + customerName + '\'' +
                ", seatNumber=" + seatNumber +
                ", bookedAt=" + getFormattedBookedAt() +
                ", price=" + Event.formatRM(price) +
                '}';
    }
}
