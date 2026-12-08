
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class EqualExpense extends Expense {

    public EqualExpense(String expenseId, BigDecimal amount,
                        User payer, List<User> participants,
                        String category, String description) {

        super(expenseId, amount, payer, participants, category, description);
    }

    @Override
    public Map<User, BigDecimal> calculateShares() {

        List<User> participants = getParticipants();

        // Convert the total amount into cents.
        BigInteger totalCents = getAmount()
                .movePointRight(2)
                .toBigIntegerExact();

        // Divide the total cents equally among participants.
        BigInteger[] division = totalCents.divideAndRemainder(
                BigInteger.valueOf(participants.size()));

        BigInteger baseCents = division[0];
        int extraCents = division[1].intValueExact();

        Map<User, BigDecimal> shares = new LinkedHashMap<>();

        for (int i = 0; i < participants.size(); i++) {

            BigInteger participantCents = baseCents;

            // Distribute remaining cents to the first participants.
            if (i < extraCents) {
                participantCents = participantCents.add(BigInteger.ONE);
            }

            BigDecimal share = new BigDecimal(participantCents, 2);

            shares.put(participants.get(i), share);
        }

        return Collections.unmodifiableMap(shares);
    }

    @Override
    public String getSplitType() {
        return "EQUAL";
    }
}
