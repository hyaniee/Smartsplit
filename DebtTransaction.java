
import java.math.BigDecimal;
import java.math.RoundingMode;

public class DebtTransaction {
    private final User from;
    private final User to;
    private final BigDecimal amount;

    public DebtTransaction(User from, User to, BigDecimal amount) {
        if (from == null) {
            throw new IllegalArgumentException("Payer cannot be null.");
        }
        if (to == null) {
            throw new IllegalArgumentException("Receiver cannot be null.");
        }
        if (from.equals(to)) {
            throw new IllegalArgumentException(
                    "Payer and receiver cannot be the same user.");
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Amount must be positive.");
        }

        this.from = from;
        this.to = to;
        this.amount = amount.setScale(2, RoundingMode.HALF_UP);
    }

    public User getFrom() {
        return from;
    }

    public User getTo() {
        return to;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    @Override
    public String toString() {
        return from.getName() + " pays " +
                to.getName() + " $" + amount;
    }
}
