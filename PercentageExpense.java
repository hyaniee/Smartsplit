
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

public class PercentageExpense extends Expense {

    private final Map<User, BigDecimal> percentages;

    public PercentageExpense(String expenseId, BigDecimal amount,
                             User payer, List<User> participants,
                             String category, String description,
                             Map<User, BigDecimal> percentages) {

        super(expenseId, amount, payer, participants, category, description);

        if (percentages == null) {
            throw new IllegalArgumentException("Percentages cannot be null.");
        }

        if (percentages.size() != getParticipants().size()) {
            throw new IllegalArgumentException(
                    "Percentages must be provided for every participant.");
        }

        Map<User, BigDecimal> validatedPercentages = new LinkedHashMap<>();
        BigDecimal totalPercentage = BigDecimal.ZERO;

        for (User participant : getParticipants()) {

            BigDecimal percentage = percentages.get(participant);

            if (percentage == null) {
                throw new IllegalArgumentException(
                        "Missing percentage for participant: "
                                + participant.getName());
            }

            if (percentage.compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException(
                        "Percentage cannot be negative.");
            }

            validatedPercentages.put(participant, percentage);
            totalPercentage = totalPercentage.add(percentage);
        }

        if (totalPercentage.compareTo(new BigDecimal("100")) != 0) {
            throw new IllegalArgumentException(
                    "The sum of percentages must equal 100%.");
        }

        this.percentages = Collections.unmodifiableMap(
                validatedPercentages);
    }

    @Override
    public Map<User, BigDecimal> calculateShares() {

        List<User> participants = getParticipants();

        BigInteger totalCents = getAmount()
                .movePointRight(2)
                .toBigIntegerExact();

        Map<User, BigInteger> sharesInCents = new LinkedHashMap<>();
        Map<User, BigDecimal> remainders = new LinkedHashMap<>();

        BigInteger allocatedCents = BigInteger.ZERO;

        // Calculate each participant's initial share in cents.
        for (User participant : participants) {

            BigDecimal exactCents = new BigDecimal(totalCents)
                    .multiply(percentages.get(participant))
                    .divide(new BigDecimal("100"));

            BigInteger baseCents = exactCents
                    .setScale(0, java.math.RoundingMode.DOWN)
                    .toBigIntegerExact();

            BigDecimal remainder = exactCents.subtract(
                    new BigDecimal(baseCents));

            sharesInCents.put(participant, baseCents);
            remainders.put(participant, remainder);

            allocatedCents = allocatedCents.add(baseCents);
        }

        // Calculate the cents left after rounding down.
        BigInteger remainingCents = totalCents.subtract(allocatedCents);

        // Give remaining cents to participants with the largest remainders.
        List<User> sortedParticipants = new ArrayList<>(participants);

        // Collections.sort is stable, so ties keep the original participant order.
        Collections.sort(sortedParticipants, new Comparator<User>() {
            @Override
            public int compare(User first, User second) {
                return remainders.get(second).compareTo(
                        remainders.get(first));
            }
        });

        int extraCents = remainingCents.intValueExact();

        Set<User> recipients = new HashSet<>();

        for (int i = 0; i < extraCents; i++) {
            recipients.add(sortedParticipants.get(i));
        }

        // Build the final shares in the original participant order.
        Map<User, BigDecimal> finalShares = new LinkedHashMap<>();

        for (User participant : participants) {

            BigInteger cents = sharesInCents.get(participant);

            if (recipients.contains(participant)) {
                cents = cents.add(BigInteger.ONE);
            }

            finalShares.put(
                    participant,
                    new BigDecimal(cents, 2));
        }

        return Collections.unmodifiableMap(finalShares);
    }

    @Override
    public String getSplitType() {
        return "PERCENTAGE";
    }

    @Override
    public Map<User, BigDecimal> getSplitDetails() {
        return percentages;
    }
}
