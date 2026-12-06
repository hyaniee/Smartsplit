
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class GreedyDebtSimplifier implements DebtSimplificationStrategy {

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    @Override
    public List<DebtTransaction> simplifyDebts(
            Map<User, BigDecimal> netBalances) {

        if (netBalances == null) {
            throw new IllegalArgumentException(
                    "Net balances cannot be null.");
        }

        List<User> debtors = new ArrayList<>();
        List<User> creditors = new ArrayList<>();

        for (Map.Entry<User, BigDecimal> entry : netBalances.entrySet()) {
            User user = entry.getKey();
            BigDecimal balance = entry.getValue();

            if (user == null || balance == null) {
                throw new IllegalArgumentException(
                        "Net balances cannot contain null values.");
            }

            balance = balance.setScale(2, RoundingMode.HALF_UP);

            if (balance.compareTo(ZERO) < 0) {
                debtors.add(user);
            } else if (balance.compareTo(ZERO) > 0) {
                creditors.add(user);
            }
        }

        List<DebtTransaction> transactions = new ArrayList<>();

        int debtorIndex = 0;
        int creditorIndex = 0;

        Map<User, BigDecimal> remainingBalances = new java.util.LinkedHashMap<>();

        for (Map.Entry<User, BigDecimal> entry : netBalances.entrySet()) {
            remainingBalances.put(
                    entry.getKey(),
                    entry.getValue().setScale(2, RoundingMode.HALF_UP)
            );
        }

        while (debtorIndex < debtors.size()
                && creditorIndex < creditors.size()) {

            User debtor = debtors.get(debtorIndex);
            User creditor = creditors.get(creditorIndex);

            BigDecimal debt = remainingBalances.get(debtor).abs();
            BigDecimal credit = remainingBalances.get(creditor);

            BigDecimal transferAmount = debt.min(credit);

            if (transferAmount.compareTo(ZERO) > 0) {
                transactions.add(new DebtTransaction(
                        debtor, creditor, transferAmount
                ));
            }

            BigDecimal newDebtorBalance =
                    remainingBalances.get(debtor).add(transferAmount);

            BigDecimal newCreditorBalance =
                    remainingBalances.get(creditor).subtract(transferAmount);

            remainingBalances.put(debtor, newDebtorBalance);
            remainingBalances.put(creditor, newCreditorBalance);

            if (newDebtorBalance.compareTo(ZERO) == 0) {
                debtorIndex++;
            }

            if (newCreditorBalance.compareTo(ZERO) == 0) {
                creditorIndex++;
            }
        }

        return Collections.unmodifiableList(transactions);
    }
}
