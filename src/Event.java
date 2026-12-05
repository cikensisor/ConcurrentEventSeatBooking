import java.math.BigDecimal;
import java.math.RoundingMode;

public class Event {
    // Price of one seat. BigDecimal is used for money because double cannot store
    // values like 0.10 exactly, which causes rounding errors when adding prices.
    // It lives in Event because the price belongs to the event, and every class can read it.
    public static final BigDecimal SEAT_PRICE = new BigDecimal("50.00");

    private final String eventName;
    private final int totalSeats;

    public Event(String eventName, int totalSeats){
        if(eventName.isBlank() || eventName == null){
            throw new IllegalArgumentException("Event name should not be empty");
        }
        if(totalSeats <=0){
            throw new IllegalArgumentException("Invalid input. Enter a valid number.");
        }
        this.eventName = eventName;
        this.totalSeats = totalSeats;
    }

    public String getEventName() {
        return eventName;
    }

    public int getTotalSeats() {
        return totalSeats;
    }

    // Format an amount of money as Ringgit with 2 decimals, e.g. RM150.00
    public static String formatRM(BigDecimal amount) {
        return "RM" + amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
