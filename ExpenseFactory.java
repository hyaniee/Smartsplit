
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ExpenseFactory {

    public Expense createExpense(
            String splitType,
            String expenseId,
            BigDecimal amount,
            User payer,
            List<User> participants,
            String category,
            String description,
            Map<User, BigDecimal> splitDetails) {

        if (splitType == null || splitType.trim().isEmpty()) {
            throw new IllegalArgumentException("Split type cannot be empty.");
        }

        String type = splitType.trim().toUpperCase(Locale.ROOT);

        if (type.equals("EQUAL")) {
            return new EqualExpense(
                    expenseId, amount, payer, participants,
                    category, description
            );

        } else if (type.equals("EXACT")) {
            return new ExactExpense(
                    expenseId, amount, payer, participants,
                    category, description, splitDetails
            );

        } else if (type.equals("PERCENTAGE")) {
            return new PercentageExpense(
                    expenseId, amount, payer, participants,
                    category, description, splitDetails
            );

        } else {
            throw new IllegalArgumentException(
                    "Unsupported split type: " + splitType
            );
        }
    }
}
