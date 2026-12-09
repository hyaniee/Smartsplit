import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Creates sample data for demonstrating SmartSplit (use case "Load Demo Data").
 *
 * Users:   alice, bob, chen, dana
 * Groups:  apt  "Roommates"          (alice, bob, chen)
 *          trip "Spring Break Trip"  (alice, bob, chen, dana)
 *
 * The expenses use all three split types (equal, exact, percentage),
 * repeat some categories so the category filter has something to show,
 * and include amounts that do not divide evenly to show cent rounding.
 *
 * All expenses are built through ExpenseFactory, like the CLI does.
 */
public class DemoDataInitializer {

    private final ExpenseFactory factory = new ExpenseFactory();

    // Built once in the constructor, then copied into the real lists.
    private final List<User> demoUsers = new ArrayList<>();
    private final List<Group> demoGroups = new ArrayList<>();

    public DemoDataInitializer() {
        User alice = new User("alice", "Alice Wang");
        User bob = new User("bob", "Bob Smith");
        User chen = new User("chen", "Chen Li");
        User dana = new User("dana", "Dana Lopez");
        demoUsers.addAll(Arrays.asList(alice, bob, chen, dana));

        demoGroups.add(createApartmentGroup(alice, bob, chen));
        demoGroups.add(createTripGroup(alice, bob, chen, dana));
    }

    /**
     * Adds the demo users and groups to the given lists.
     * If any demo user ID or group ID is already used, nothing is added and
     * an IllegalStateException explains which IDs clash.
     */
    public void addDemoData(List<User> users, List<Group> groups) {
        if (users == null || groups == null) {
            throw new IllegalArgumentException("Users and groups lists cannot be null.");
        }

        List<String> clashes = findClashes(users, groups);
        if (clashes.size() == demoUsers.size() + demoGroups.size()) {
            throw new IllegalStateException("Demo data is already loaded. "
                    + "Use group ID \"apt\" or \"trip\".");
        }
        if (!clashes.isEmpty()) {
            throw new IllegalStateException("Demo data was not loaded because these IDs "
                    + "already exist: " + String.join(", ", clashes) + ".");
        }

        users.addAll(demoUsers);
        groups.addAll(demoGroups);
    }

    public List<User> getDemoUsers() {
        return new ArrayList<>(demoUsers);
    }

    public List<Group> getDemoGroups() {
        return new ArrayList<>(demoGroups);
    }

    // =====================================================================
    // THE SAMPLE GROUPS
    // =====================================================================

    /** Three roommates sharing monthly costs. */
    private Group createApartmentGroup(User alice, User bob, User chen) {
        Group apt = new Group("apt", "Roommates");
        apt.addMember(alice);
        apt.addMember(bob);
        apt.addMember(chen);
        List<User> everyone = Arrays.asList(alice, bob, chen);

        // Rent: the bigger bedroom pays more (EXACT).
        apt.addExpense(factory.createExpense("EXACT", "e1", money("2400.00"), alice,
                everyone, "Rent", "December rent",
                details(alice, "900.00", bob, "750.00", chen, "750.00")));

        // Groceries: shared equally. $100 / 3 shows cent rounding (EQUAL).
        apt.addExpense(factory.createExpense("EQUAL", "e2", money("100.00"), bob,
                everyone, "Food", "Weekly groceries", null));

        // Electricity: Chen works from home and uses more (PERCENTAGE).
        apt.addExpense(factory.createExpense("PERCENTAGE", "e3", money("90.00"), chen,
                everyone, "Utilities", "Electricity bill",
                details(alice, "30", bob, "30", chen, "40")));

        // Internet: shared equally (EQUAL).
        apt.addExpense(factory.createExpense("EQUAL", "e4", money("60.00"), chen,
                everyone, "Utilities", "Internet", null));

        // Takeout: only two of the three ate (EQUAL, some members only).
        apt.addExpense(factory.createExpense("EQUAL", "e5", money("37.50"), alice,
                Arrays.asList(alice, bob), "Food", "Pizza night", null));

        return apt;
    }

    /** Four friends on a trip. */
    private Group createTripGroup(User alice, User bob, User chen, User dana) {
        Group trip = new Group("trip", "Spring Break Trip");
        trip.addMember(alice);
        trip.addMember(bob);
        trip.addMember(chen);
        trip.addMember(dana);
        List<User> everyone = Arrays.asList(alice, bob, chen, dana);

        // Hotel: shared equally (EQUAL).
        trip.addExpense(factory.createExpense("EQUAL", "e1", money("640.00"), dana,
                everyone, "Lodging", "Beach hotel, 2 nights", null));

        // Taxi: $45.50 / 4 does not divide evenly (EQUAL, rounding).
        trip.addExpense(factory.createExpense("EQUAL", "e2", money("45.50"), bob,
                everyone, "Travel", "Taxi from the airport", null));

        // Dinner: people ordered different amounts (EXACT).
        trip.addExpense(factory.createExpense("EXACT", "e3", money("152.40"), alice,
                everyone, "Food", "Seafood dinner",
                details(alice, "42.00", bob, "35.40", chen, "38.00", dana, "37.00")));

        // Concert: only three went; Chen paid for VIP (PERCENTAGE).
        trip.addExpense(factory.createExpense("PERCENTAGE", "e4", money("210.00"), chen,
                Arrays.asList(alice, bob, chen), "Entertainment", "Concert tickets",
                details(alice, "25", bob, "25", chen, "50")));

        // Breakfast: shared equally (EQUAL).
        trip.addExpense(factory.createExpense("EQUAL", "e5", money("58.00"), dana,
                everyone, "Food", "Breakfast", null));

        return trip;
    }

    // =====================================================================
    // HELPERS
    // =====================================================================

    private List<String> findClashes(List<User> users, List<Group> groups) {
        List<String> clashes = new ArrayList<>();
        for (User demoUser : demoUsers) {
            for (User user : users) {
                if (user.getUserId().equals(demoUser.getUserId())) {
                    clashes.add("user " + demoUser.getUserId());
                }
            }
        }
        for (Group demoGroup : demoGroups) {
            for (Group group : groups) {
                if (group.getGroupId().equals(demoGroup.getGroupId())) {
                    clashes.add("group " + demoGroup.getGroupId());
                }
            }
        }
        return clashes;
    }

    private static BigDecimal money(String amount) {
        return new BigDecimal(amount);
    }

    /** details(alice, "30", bob, "70") -> {alice: 30, bob: 70} */
    private static Map<User, BigDecimal> details(Object... userValuePairs) {
        Map<User, BigDecimal> result = new LinkedHashMap<>();
        for (int i = 0; i < userValuePairs.length; i += 2) {
            result.put((User) userValuePairs[i], new BigDecimal((String) userValuePairs[i + 1]));
        }
        return result;
    }
}
