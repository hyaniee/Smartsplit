
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ExactExpense extends Expense {

    private final Map<User, BigDecimal> exactShares;

    public ExactExpense(String expenseId, BigDecimal amount,
                        User payer, List<User> participants,
                        String category, String description,
                        Map<User, BigDecimal> exactShares) {

        super(expenseId, amount, payer, participants, category, description);

        if (exactShares == null) {
            throw new IllegalArgumentException("Exact shares cannot be null.");
        }

        if (exactShares.size() != getParticipants().size()) {
            throw new IllegalArgumentException(
                    "Exact shares must be provided for every participant.");
        }

        Map<User, BigDecimal> validatedShares = new LinkedHashMap<>();
        BigDecimal totalShares = BigDecimal.ZERO;

        for (User participant : getParticipants()) {

            BigDecimal share = exactShares.get(participant);

            if (share == null) {
                throw new IllegalArgumentException(
                        "Missing share for participant: " + participant.getName());
            }

            if (share.compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException(
                        "Share cannot be negative.");
            }

            try {
                share = share.setScale(2, RoundingMode.UNNECESSARY);
            } catch (ArithmeticException e) {
                throw new IllegalArgumentException(
                        "Share cannot have more than two decimal places.");
            }

            validatedShares.put(participant, share);
            totalShares = totalShares.add(share);
        }

        if (totalShares.compareTo(getAmount()) != 0) {
            throw new IllegalArgumentException(
                    "The sum of exact shares must equal the expense amount.");
        }

        this.exactShares = Collections.unmodifiableMap(validatedShares);
    }

    @Override
    public Map<User, BigDecimal> calculateShares() {
        return exactShares;
    }

    @Override
    public String getSplitType() {
        return "EXACT";
    }

    @Override
    public Map<User, BigDecimal> getSplitDetails() {
        return exactShares;
    }
}
