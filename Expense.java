
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

public abstract class Expense {

    private final String expenseId;
    private final BigDecimal amount;
    private final User payer;
    private final List<User> participants;
    private final String category;
    private final String description;

    public Expense(String expenseId, BigDecimal amount,
                   User payer, List<User> participants,
                   String category, String description) {

        if (expenseId == null || expenseId.trim().isEmpty()) {
            throw new IllegalArgumentException("Expense ID cannot be empty.");
        }

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Amount must be positive.");
        }

        if (payer == null) {
            throw new IllegalArgumentException("Payer cannot be null.");
        }

        if (participants == null || participants.isEmpty()) {
            throw new IllegalArgumentException("Participants cannot be empty.");
        }

        if (participants.contains(null)) {
            throw new IllegalArgumentException("Participants cannot contain null.");
        }

        if (new HashSet<>(participants).size() != participants.size()) {
            throw new IllegalArgumentException("Duplicate participants are not allowed.");
        }

        if (category == null || category.trim().isEmpty()) {
            throw new IllegalArgumentException("Category cannot be empty.");
        }

        if (description == null || description.trim().isEmpty()) {
            throw new IllegalArgumentException("Description cannot be empty.");
        }

        this.expenseId = expenseId.trim();
        this.amount = amount.setScale(2, RoundingMode.HALF_UP);
        this.payer = payer;
        this.participants = Collections.unmodifiableList(
                new ArrayList<>(participants));
        this.category = category.trim();
        this.description = description.trim();
    }

    public String getExpenseId() {
        return expenseId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public User getPayer() {
        return payer;
    }

    public List<User> getParticipants() {
        return participants;
    }

    public String getCategory() {
        return category;
    }

    public String getDescription() {
        return description;
    }

    public abstract Map<User, BigDecimal> calculateShares();

    /**
     * Returns "EQUAL", "EXACT" or "PERCENTAGE".
     * FileManager saves this so it knows which kind of expense to rebuild.
     */
    public abstract String getSplitType();

    /**
     * Returns the numbers that were typed in when the expense was created:
     * each person's amount (EXACT) or each person's percentage (PERCENTAGE).
     * An equal split has no extra numbers, so the default is an empty map.
     */
    public Map<User, BigDecimal> getSplitDetails() {
        return Collections.emptyMap();
    }
}
