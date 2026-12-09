import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Checks what the user typed before CLIController creates any objects.
 *
 * Every validate...() method returns true or false (the "isValid" in the
 * sequence diagrams). When it returns false, getErrorMessage() explains why,
 * so the CLI can show a helpful message instead of crashing.
 *
 * The core classes (User, Group, Expense...) also check their input.
 * This class catches problems earlier and gives friendlier messages.
 */
public class InputValidator {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    // Plain numbers only, like 12 or 12.50. Rejects "1e9", "-5", "12.345".
    private static final String MONEY_PATTERN = "\\d+(\\.\\d{1,2})?";
    // Percentages like 50, 33.33 or 12.5 (at most 4 decimal places).
    private static final String PERCENT_PATTERN = "\\d+(\\.\\d{1,4})?";

    private static final int MAX_NAME_LENGTH = 50;

    private String errorMessage = "";

    /** The reason the last validate/parse call failed. */
    public String getErrorMessage() {
        return errorMessage;
    }

    // =====================================================================
    // IDS AND NAMES (sequence diagrams 1, 2, 3, 5-8)
    // =====================================================================

    /** Seq 1: user ID and name typed when creating a user. */
    public boolean validateUserDetails(String userId, String name) {
        return validateId(userId) && validateName(name, "Name");
    }

    /** Seq 2: group ID and name typed when creating a group. */
    public boolean validateGroupDetails(String groupId, String groupName) {
        return validateId(groupId) && validateName(groupName, "Group name");
    }

    /** Seq 3: group ID and user ID typed when adding a member. */
    public boolean validateIds(String groupId, String userId) {
        return validateId(groupId) && validateId(userId);
    }

    /**
     * Seq 5-8: one ID. User IDs and group IDs follow the same rule, which
     * User.isValidUserId() defines: letters, numbers, '_' and '-' only.
     */
    public boolean validateId(String id) {
        if (id == null || id.trim().isEmpty()) {
            return fail("ID cannot be empty.");
        }
        if (!User.isValidUserId(id.trim())) {
            return fail("\"" + id.trim() + "\" is not a valid ID. "
                    + "Use only letters, numbers, '_' and '-' (no spaces).");
        }
        return pass();
    }

    private boolean validateName(String name, String label) {
        if (name == null || name.trim().isEmpty()) {
            return fail(label + " cannot be empty.");
        }
        if (name.trim().length() > MAX_NAME_LENGTH) {
            return fail(label + " can be at most " + MAX_NAME_LENGTH + " characters.");
        }
        return pass();
    }

    // =====================================================================
    // EXPENSES (sequence diagram 4)
    // =====================================================================

    /**
     * Seq 4: checks a whole expense before it is created.
     *
     * @param splitDetails participant ID -> amount (EXACT) or percentage
     *                     (PERCENTAGE). Ignored for EQUAL.
     */
    public boolean validateExpenseInput(BigDecimal amount,
                                        String payerId,
                                        List<String> participantIds,
                                        String splitType,
                                        Map<String, BigDecimal> splitDetails,
                                        String category,
                                        String description) {

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return fail("Amount must be greater than 0.");
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            return fail("Amount cannot have more than 2 decimal places.");
        }
        if (!validateId(payerId)) {
            return false;
        }
        if (!validateParticipantIds(participantIds)) {
            return false;
        }
        if (!validateName(category, "Category")) {
            return false;
        }
        if (!validateName(description, "Description")) {
            return false;
        }

        return validateSplit(amount, participantIds, splitType, splitDetails);
    }

    /**
     * Seq 4: checks only the split, so the CLI can ask for it again straight
     * after it is typed (before category and description).
     * EXACT amounts must add up to the total; PERCENTAGE values to 100.
     */
    public boolean validateSplit(BigDecimal amount,
                                 List<String> participantIds,
                                 String splitType,
                                 Map<String, BigDecimal> splitDetails) {

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return fail("Amount must be greater than 0.");
        }
        if (!validateParticipantIds(participantIds)) {
            return false;
        }

        String type = splitType == null ? "" : splitType.trim().toUpperCase(Locale.ROOT);

        switch (type) {
            case "EQUAL":
                return pass();
            case "EXACT":
                return validateExactSplit(amount, participantIds, splitDetails);
            case "PERCENTAGE":
                return validatePercentageSplit(participantIds, splitDetails);
            default:
                return fail("Split type must be EQUAL, EXACT or PERCENTAGE.");
        }
    }

    private boolean validateParticipantIds(List<String> participantIds) {
        if (participantIds == null || participantIds.isEmpty()) {
            return fail("An expense needs at least one participant.");
        }
        Set<String> seen = new HashSet<>();
        for (String id : participantIds) {
            if (!validateId(id)) {
                return false;
            }
            if (!seen.add(id.trim())) {
                return fail("Participant \"" + id.trim() + "\" is listed twice.");
            }
        }
        return pass();
    }

    /** Every participant needs an amount, and the amounts must add up to the total. */
    private boolean validateExactSplit(BigDecimal amount, List<String> participantIds,
                                       Map<String, BigDecimal> splitDetails) {
        if (!hasOneValuePerParticipant(participantIds, splitDetails)) {
            return false;
        }

        BigDecimal total = BigDecimal.ZERO;
        for (String id : participantIds) {
            BigDecimal share = splitDetails.get(id.trim());
            if (share.compareTo(BigDecimal.ZERO) < 0) {
                return fail("Amount for " + id.trim() + " cannot be negative.");
            }
            if (share.stripTrailingZeros().scale() > 2) {
                return fail("Amount for " + id.trim()
                        + " cannot have more than 2 decimal places.");
            }
            total = total.add(share);
        }

        if (total.compareTo(amount) != 0) {
            return fail("The amounts add up to " + formatMoney(total)
                    + " but the expense is " + formatMoney(amount) + ".");
        }
        return pass();
    }

    /** Every participant needs a percentage, and they must add up to 100. */
    private boolean validatePercentageSplit(List<String> participantIds,
                                            Map<String, BigDecimal> splitDetails) {
        if (!hasOneValuePerParticipant(participantIds, splitDetails)) {
            return false;
        }

        BigDecimal total = BigDecimal.ZERO;
        for (String id : participantIds) {
            BigDecimal percentage = splitDetails.get(id.trim());
            if (percentage.compareTo(BigDecimal.ZERO) < 0) {
                return fail("Percentage for " + id.trim() + " cannot be negative.");
            }
            total = total.add(percentage);
        }

        if (total.compareTo(ONE_HUNDRED) != 0) {
            return fail("The percentages add up to "
                    + total.stripTrailingZeros().toPlainString()
                    + "% but they must add up to 100%.");
        }
        return pass();
    }

    private boolean hasOneValuePerParticipant(List<String> participantIds,
                                              Map<String, BigDecimal> splitDetails) {
        if (splitDetails == null) {
            return fail("Split details are missing.");
        }
        for (String id : participantIds) {
            if (splitDetails.get(id.trim()) == null) {
                return fail("Missing a value for participant " + id.trim() + ".");
            }
        }
        if (splitDetails.size() != participantIds.size()) {
            return fail("Split details must only include the participants.");
        }
        return pass();
    }

    // =====================================================================
    // PARSING TYPED NUMBERS
    // Return the number, or null if the text is not valid (then see
    // getErrorMessage()). The CLI uses these to re-ask straight away.
    // =====================================================================

    /** An expense total: a positive amount like 12 or 12.50 (a leading $ is allowed). */
    public BigDecimal parseAmount(String text) {
        BigDecimal value = parseMoney(text);
        if (value != null && value.compareTo(BigDecimal.ZERO) == 0) {
            fail("Amount must be greater than 0.");
            return null;
        }
        return value;
    }

    /** One person's share of an EXACT split: 0 or more, like 0, 5 or 7.25. */
    public BigDecimal parseMoney(String text) {
        String clean = text == null ? "" : text.trim();
        if (clean.startsWith("$")) {
            clean = clean.substring(1).trim();
        }
        if (!clean.matches(MONEY_PATTERN)) {
            fail("\"" + (text == null ? "" : text.trim()) + "\" is not a valid amount. "
                    + "Type a number like 12 or 12.50.");
            return null;
        }
        pass();
        return new BigDecimal(clean);
    }

    /** One person's percentage, like 50 or 33.33 (a trailing % is allowed). */
    public BigDecimal parsePercentage(String text) {
        String clean = text == null ? "" : text.trim();
        if (clean.endsWith("%")) {
            clean = clean.substring(0, clean.length() - 1).trim();
        }
        if (!clean.matches(PERCENT_PATTERN)) {
            fail("\"" + (text == null ? "" : text.trim()) + "\" is not a valid percentage. "
                    + "Type a number like 50 or 33.33.");
            return null;
        }
        BigDecimal value = new BigDecimal(clean);
        if (value.compareTo(ONE_HUNDRED) > 0) {
            fail("A percentage cannot be more than 100.");
            return null;
        }
        pass();
        return value;
    }

    // =====================================================================
    // HELPERS
    // =====================================================================

    private boolean fail(String message) {
        errorMessage = message;
        return false;
    }

    private boolean pass() {
        errorMessage = "";
        return true;
    }

    private static String formatMoney(BigDecimal value) {
        return "$" + value.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }
}
