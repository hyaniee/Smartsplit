
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Group {

    private final String groupId;
    private final String groupName;

    private final List<User> members;
    private final List<Expense> expenses;

    public Group(String groupId, String groupName) {

        if (groupId == null || groupId.trim().isEmpty()) {
            throw new IllegalArgumentException("Group ID cannot be empty.");
        }

        if (groupName == null || groupName.trim().isEmpty()) {
            throw new IllegalArgumentException("Group name cannot be empty.");
        }

        this.groupId = groupId.trim();
        this.groupName = groupName.trim();

        this.members = new ArrayList<>();
        this.expenses = new ArrayList<>();
    }

    public String getGroupId() {
        return groupId;
    }

    public String getGroupName() {
        return groupName;
    }

    public List<User> getMembers() {
        return Collections.unmodifiableList(
                new ArrayList<>(members));
    }

    public List<Expense> getExpenses() {
        return Collections.unmodifiableList(
                new ArrayList<>(expenses));
    }

    public boolean containsMember(User user) {
        return members.contains(user);
    }

    public void addMember(User user) {

        if (user == null) {
            throw new IllegalArgumentException("User cannot be null.");
        }

        if (containsMember(user)) {
            throw new IllegalArgumentException(
                    "User is already a member of this group.");
        }

        members.add(user);
    }

    public void addExpense(Expense expense) {

        if (expense == null) {
            throw new IllegalArgumentException("Expense cannot be null.");
        }

        if (expense.getExpenseId() == null) {
            throw new IllegalArgumentException("Expense ID cannot be null.");
        }

        for (Expense existingExpense : expenses) {
            if (existingExpense.getExpenseId().equals(
                    expense.getExpenseId())) {
                throw new IllegalArgumentException(
                        "Expense ID already exists in this group.");
            }
        }

        if (!containsMember(expense.getPayer())) {
            throw new IllegalArgumentException(
                    "Payer must be a member of this group.");
        }

        for (User participant : expense.getParticipants()) {
            if (!containsMember(participant)) {
                throw new IllegalArgumentException(
                        "All participants must be members of this group.");
            }
        }

        expenses.add(expense);
    }

    public Map<User, BigDecimal> calculateNetBalances() {

        Map<User, BigDecimal> netBalances = new LinkedHashMap<>();

        // Initialize every group member's balance to zero.
        for (User member : members) {
            netBalances.put(member, BigDecimal.ZERO.setScale(2));
        }

        // Process every expense in the group.
        for (Expense expense : expenses) {

            // Add the full amount paid by the payer.
            User payer = expense.getPayer();

            BigDecimal payerBalance = netBalances.get(payer);

            netBalances.put(
                    payer,
                    payerBalance.add(expense.getAmount()));

            // Subtract each participant's share.
            Map<User, BigDecimal> shares = expense.calculateShares();

            for (Map.Entry<User, BigDecimal> entry : shares.entrySet()) {

                User participant = entry.getKey();
                BigDecimal share = entry.getValue();

                BigDecimal currentBalance = netBalances.get(participant);

                netBalances.put(
                        participant,
                        currentBalance.subtract(share));
            }
        }

        return Collections.unmodifiableMap(netBalances);
    }
}
