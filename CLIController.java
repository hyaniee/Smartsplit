import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

/**
 * The command-line menu. It reads what the user types, asks InputValidator
 * to check it, uses the core classes to do the work, and prints the result.
 *
 * Each menu option follows one sequence diagram:
 *   1 Create user            -> seq 1  enterUserDetails()
 *   2 Create group           -> seq 2  enterGroupDetails()
 *   3 Add user to group      -> seq 3  enterMemberDetails()
 *   4 Record expense         -> seq 4  enterExpenseDetails()
 *   5 View balances          -> seq 5  requestViewBalances()
 *   6 View settlement plan   -> seq 6  requestViewSettlementPlan()
 *   7 View expense history   -> seq 7  requestViewExpenseHistory()
 *   8 Summary report         -> seq 8  requestGenerateSummaryReport()
 *   9 List users and groups  -> extra, helps users find IDs to type
 *  10 Load demo data         -> use case "Load Demo Data"
 *
 * Data is saved after every change (fm.saveAll) and loaded at startup.
 */
public class CLIController {

    private final Scanner scanner;
    private final InputValidator iv;
    private final FileManager fm;
    private final ExpenseFactory factory;
    private final ReportGenerator rg;

    // Everything is kept in memory while the program runs.
    private final List<User> users;
    private final List<Group> groups;

    public CLIController(FileManager fileManager) {
        this(fileManager, new Scanner(System.in));
    }

    /** Lets tests pass in their own Scanner instead of the keyboard. */
    public CLIController(FileManager fileManager, Scanner scanner) {
        if (fileManager == null || scanner == null) {
            throw new IllegalArgumentException("FileManager and Scanner are required.");
        }
        this.fm = fileManager;
        this.scanner = scanner;
        this.iv = new InputValidator();
        this.factory = new ExpenseFactory();
        this.rg = new ReportGenerator("reports");

        // Load saved data when the program starts.
        this.users = new ArrayList<>(fm.loadUsers());
        this.groups = new ArrayList<>(fm.loadGroups(users));
    }

    // =====================================================================
    // MAIN MENU
    // =====================================================================

    public void run() {
        System.out.println("=== SmartSplit ===");
        System.out.println("Loaded " + users.size() + " user(s) and "
                + groups.size() + " group(s).");

        try {
            boolean running = true;
            while (running) {
                printMenu();
                String choice = readLine("Choose an option: ");
                System.out.println();

                switch (choice) {
                    case "1": enterUserDetails(); break;
                    case "2": enterGroupDetails(); break;
                    case "3": enterMemberDetails(); break;
                    case "4": enterExpenseDetails(); break;
                    case "5": requestViewBalances(); break;
                    case "6": requestViewSettlementPlan(); break;
                    case "7": requestViewExpenseHistory(); break;
                    case "8": requestGenerateSummaryReport(); break;
                    case "9": listUsersAndGroups(); break;
                    case "10": loadDemoData(); break;
                    case "0": running = false; break;
                    default:
                        displayErrorMessage("Please type a number from the menu.");
                }
            }
        } catch (InputClosedException e) {
            // The input ended (e.g. Ctrl+D). Leave quietly.
            System.out.println();
        }

        System.out.println("Goodbye! Your changes were saved after each step.");
    }

    private void printMenu() {
        System.out.println();
        System.out.println("---------------- Menu ----------------");
        System.out.println(" 1. Create user");
        System.out.println(" 2. Create group");
        System.out.println(" 3. Add user to group");
        System.out.println(" 4. Record expense");
        System.out.println(" 5. View group balances");
        System.out.println(" 6. View settlement plan");
        System.out.println(" 7. View expense history");
        System.out.println(" 8. Summary report (and export)");
        System.out.println(" 9. List users and groups");
        System.out.println("10. Load demo data");
        System.out.println(" 0. Exit");
        System.out.println("--------------------------------------");
    }

    // =====================================================================
    // SEQ 1: CREATE USER
    // =====================================================================

    private void enterUserDetails() {
        System.out.println("-- Create user --");
        String userId = readLine("User ID (letters, numbers, _ or -): ");
        String name = readLine("Name: ");

        if (!iv.validateUserDetails(userId, name)) {
            displayErrorMessage(iv.getErrorMessage());
            return;
        }

        if (findUser(userId) != null) {
            displayDuplicateUserMessage(userId);
            return;
        }

        User newUser = new User(userId, name);
        users.add(newUser);
        save();
        displayCreationConfirmation(newUser);
    }

    // =====================================================================
    // SEQ 2: CREATE GROUP
    // =====================================================================

    private void enterGroupDetails() {
        System.out.println("-- Create group --");
        String groupId = readLine("Group ID (letters, numbers, _ or -): ");
        String groupName = readLine("Group name: ");

        if (!iv.validateGroupDetails(groupId, groupName)) {
            displayErrorMessage(iv.getErrorMessage());
            return;
        }

        if (findGroup(groupId) != null) {
            displayDuplicateGroupMessage(groupId);
            return;
        }

        Group newGroup = new Group(groupId, groupName);
        groups.add(newGroup);
        save();
        displayGroupCreationConfirmation(newGroup);
    }

    // =====================================================================
    // SEQ 3: ADD EXISTING USER TO GROUP
    // =====================================================================

    private void enterMemberDetails() {
        System.out.println("-- Add user to group --");
        String groupId = readLine("Group ID: ");
        String userId = readLine("User ID to add: ");

        if (!iv.validateIds(groupId, userId)) {
            displayErrorMessage(iv.getErrorMessage());
            return;
        }

        User targetUser = findUser(userId);
        if (targetUser == null) {
            displayUserNotFoundMessage(userId);
            return;
        }

        Group group = findGroup(groupId);
        if (group == null) {
            displayGroupNotFoundMessage(groupId);
            return;
        }

        if (group.containsMember(targetUser)) {
            displayAlreadyMemberMessage(targetUser, group);
            return;
        }

        group.addMember(targetUser);
        save();
        displayAddMemberConfirmation(targetUser, group);
    }

    // =====================================================================
    // SEQ 4: RECORD EXPENSE
    // =====================================================================

    private void enterExpenseDetails() {
        System.out.println("-- Record expense --");

        // The group comes first so we can show its members while asking.
        String groupId = readLine("Group ID: ");
        if (!iv.validateId(groupId)) {
            displayErrorMessage(iv.getErrorMessage());
            return;
        }
        Group group = findGroup(groupId);
        if (group == null) {
            displayGroupNotFoundMessage(groupId);
            return;
        }
        if (group.getMembers().isEmpty()) {
            displayErrorMessage("This group has no members yet. Add users first (option 3).");
            return;
        }
        System.out.println("Members: " + describeUsers(group.getMembers()));

        BigDecimal amount = readAmount("Total amount: $");
        String payerId = readPayerId(group);
        List<String> participantIds = readParticipantIds(group);

        // Check the split as soon as it is typed, and ask again if the
        // amounts or percentages don't add up, so nothing else is lost.
        String splitType;
        Map<String, BigDecimal> splitDetails;
        while (true) {
            splitType = readSplitType();
            splitDetails = readSplitDetails(splitType, participantIds);
            if (iv.validateSplit(amount, participantIds, splitType, splitDetails)) {
                break;
            }
            displayErrorMessage(iv.getErrorMessage());
            System.out.println("Please enter the split again.");
        }

        String category = readLine("Category (e.g. Food, Rent, Travel): ");
        String description = readLine("Description: ");

        if (!iv.validateExpenseInput(amount, payerId, participantIds, splitType,
                splitDetails, category, description)) {
            displayErrorMessage(iv.getErrorMessage());
            return;
        }

        // resolveUsers: turn the typed IDs into User objects.
        User payer = findUser(payerId);
        if (payer == null) {
            displayUserNotFoundMessage(payerId);
            return;
        }
        List<User> participants = resolveUsers(participantIds);
        if (participants == null) {
            return; // resolveUsers already printed which ID was not found
        }

        Map<User, BigDecimal> detailsByUser = new LinkedHashMap<>();
        for (User participant : participants) {
            BigDecimal value = splitDetails.get(participant.getUserId());
            if (value != null) {
                detailsByUser.put(participant, value);
            }
        }

        try {
            Expense expense = factory.createExpense(splitType, generateExpenseId(group),
                    amount, payer, participants, category, description, detailsByUser);

            // Group checks that the payer and participants are members.
            group.addExpense(expense);
            save();
            displayExpenseConfirmation(expense);

        } catch (IllegalArgumentException e) {
            displayErrorMessage(e.getMessage());
        }
    }

    /** Asks again until the payer is a member of the group. */
    private String readPayerId(Group group) {
        while (true) {
            String payerId = readLine("Who paid? (user ID): ");
            if (checkMembers(group, Arrays.asList(payerId))) {
                return payerId;
            }
        }
    }

    /** Asks again until every participant is a member, listed once. Enter = everyone. */
    private List<String> readParticipantIds(Group group) {
        while (true) {
            String text = readLine(
                    "Who shares it? (user IDs separated by commas, or press Enter for everyone): ");
            if (text.isEmpty()) {
                return userIdsOf(group.getMembers());
            }
            List<String> ids = splitIds(text);
            if (ids.size() != new java.util.HashSet<>(ids).size()) {
                displayErrorMessage("Each person can only be listed once.");
            } else if (checkMembers(group, ids)) {
                return ids;
            }
        }
    }

    /** True if every ID is valid, exists and is in the group; otherwise says why. */
    private boolean checkMembers(Group group, List<String> ids) {
        for (String id : ids) {
            if (!iv.validateId(id)) {
                displayErrorMessage(iv.getErrorMessage());
                return false;
            }
            User user = findUser(id);
            if (user == null) {
                displayUserNotFoundMessage(id);
                return false;
            }
            if (!group.containsMember(user)) {
                displayErrorMessage(user.getName() + " is not in "
                        + group.getGroupName() + ". Add them first (option 3).");
                return false;
            }
        }
        return true;
    }

    private String readSplitType() {
        while (true) {
            System.out.println("Split type:  1. Equal   2. Exact amounts   3. Percentages");
            String choice = readLine("Choose 1, 2 or 3: ");
            switch (choice) {
                case "1": return "EQUAL";
                case "2": return "EXACT";
                case "3": return "PERCENTAGE";
                default: displayErrorMessage("Please type 1, 2 or 3.");
            }
        }
    }

    /** Asks for each participant's amount or percentage. EQUAL needs nothing. */
    private Map<String, BigDecimal> readSplitDetails(String splitType,
                                                     List<String> participantIds) {
        Map<String, BigDecimal> details = new LinkedHashMap<>();

        if (splitType.equals("EQUAL")) {
            return details;
        }

        for (String id : participantIds) {
            String key = id.trim();
            if (details.containsKey(key)) {
                continue; // a repeated ID; the validator will report it
            }
            if (splitType.equals("EXACT")) {
                details.put(key, readShare("Amount for " + key + ": $"));
            } else {
                details.put(key, readPercentage("Percentage for " + key + ": "));
            }
        }
        return details;
    }

    /** Seq 4 "generateExpenseId()": e1, e2, ... the first one not used in this group. */
    private String generateExpenseId(Group group) {
        int number = group.getExpenses().size() + 1;
        while (expenseIdExists(group, "e" + number)) {
            number++;
        }
        return "e" + number;
    }

    private boolean expenseIdExists(Group group, String expenseId) {
        for (Expense expense : group.getExpenses()) {
            if (expense.getExpenseId().equals(expenseId)) {
                return true;
            }
        }
        return false;
    }

    // =====================================================================
    // SEQ 5: VIEW BALANCES
    // =====================================================================

    private void requestViewBalances() {
        System.out.println("-- Group balances --");
        Group group = askForGroup();
        if (group == null) {
            return;
        }
        displayGroupBalances(group, group.calculateNetBalances());
    }

    // =====================================================================
    // SEQ 6: VIEW SETTLEMENT PLAN
    // =====================================================================

    private void requestViewSettlementPlan() {
        System.out.println("-- Settlement plan --");
        Group group = askForGroup();
        if (group == null) {
            return;
        }

        Map<User, BigDecimal> netBalances = group.calculateNetBalances();
        DebtSimplificationStrategy strategy = createStrategy();
        List<DebtTransaction> transactions = strategy.simplifyDebts(netBalances);
        displaySettlementPlan(group, transactions);
    }

    /**
     * Strategy pattern: the rest of the code only knows the interface
     * type, so another algorithm could be swapped in here.
     */
    private DebtSimplificationStrategy createStrategy() {
        return new GreedyDebtSimplifier();
    }

    // =====================================================================
    // SEQ 7: VIEW EXPENSE HISTORY (+ optional filter by category)
    // =====================================================================

    private void requestViewExpenseHistory() {
        System.out.println("-- Expense history --");
        Group group = askForGroup();
        if (group == null) {
            return;
        }

        List<Expense> expenses = group.getExpenses();
        displayExpenseHistory(group, expenses);
        if (expenses.isEmpty()) {
            return;
        }

        // opt: the user chooses to filter by category
        System.out.println("Categories: " + String.join(", ", rg.getCategories(expenses)));
        String category = readLine("Filter by category? Type one, or press Enter to skip: ");
        if (category.isEmpty()) {
            return;
        }
        displayFilteredExpenses(category, rg.filterByCategory(expenses, category));
    }

    // =====================================================================
    // SEQ 8: SUMMARY REPORT (+ optional export to a text file)
    // =====================================================================

    private void requestGenerateSummaryReport() {
        System.out.println("-- Summary report --");
        Group group = askForGroup();
        if (group == null) {
            return;
        }

        String summaryReport = rg.generateSummary(group);
        displaySummaryReport(summaryReport);

        // opt: the user chooses to export the report
        String answer = readLine("Export this report to a text file? (y/n): ");
        if (!answer.equalsIgnoreCase("y") && !answer.equalsIgnoreCase("yes")) {
            return;
        }
        requestExportTextReport(summaryReport, group);
    }

    private void requestExportTextReport(String summaryReport, Group group) {
        String suggested = group.getGroupId() + "-summary";
        String fileName = readLine("File name (press Enter for \"" + suggested + "\"): ");
        if (fileName.isEmpty()) {
            fileName = suggested;
        }

        try {
            Path target = rg.getReportPath(fileName); // also checks the name
            if (Files.exists(target)) {
                String overwrite = readLine(target + " already exists. Replace it? (y/n): ");
                if (!overwrite.equalsIgnoreCase("y") && !overwrite.equalsIgnoreCase("yes")) {
                    System.out.println("Export cancelled.");
                    return;
                }
            }
            Path saved = rg.exportTextReport(summaryReport, fileName);
            displayExportConfirmation(saved);

        } catch (IllegalArgumentException e) {
            displayErrorMessage(e.getMessage());
        } catch (IOException e) {
            displayErrorMessage("Could not write the report: " + e.getMessage());
        }
    }

    // =====================================================================
    // EXTRA: LIST USERS AND GROUPS (helps the user find IDs to type)
    // =====================================================================

    private void listUsersAndGroups() {
        System.out.println("-- Users --");
        if (users.isEmpty()) {
            System.out.println("  (none yet)");
        }
        for (User user : users) {
            System.out.println("  " + user.getUserId() + "  " + user.getName());
        }

        System.out.println("-- Groups --");
        if (groups.isEmpty()) {
            System.out.println("  (none yet)");
        }
        for (Group group : groups) {
            System.out.println("  " + group.getGroupId() + "  " + group.getGroupName()
                    + "  (" + group.getMembers().size() + " member(s), "
                    + group.getExpenses().size() + " expense(s))");
        }
    }

    // =====================================================================
    // LOAD DEMO DATA (use case "Load Demo Data")
    // =====================================================================

    private void loadDemoData() {
        System.out.println("-- Load demo data --");
        try {
            DemoDataInitializer demo = new DemoDataInitializer();
            demo.addDemoData(users, groups); // adds nothing if any ID is taken
            save();

            System.out.println("Added " + demo.getDemoUsers().size() + " users: "
                    + describeUsers(demo.getDemoUsers()));
            for (Group group : demo.getDemoGroups()) {
                System.out.println("Added group " + group.getGroupName()
                        + " (ID: " + group.getGroupId() + ") with "
                        + group.getMembers().size() + " members and "
                        + group.getExpenses().size() + " expenses.");
            }
            System.out.println("Try option 5, 6, 7 or 8 with group ID \"apt\" or \"trip\".");

        } catch (IllegalStateException e) {
            displayErrorMessage(e.getMessage());
        }
    }

    // =====================================================================
    // LOOKUPS (search the in-memory lists)
    // =====================================================================

    private User findUser(String userId) {
        String id = userId.trim();
        for (User user : users) {
            if (user.getUserId().equals(id)) {
                return user;
            }
        }
        return null;
    }

    private Group findGroup(String groupId) {
        String id = groupId.trim();
        for (Group group : groups) {
            if (group.getGroupId().equals(id)) {
                return group;
            }
        }
        return null;
    }

    /** Turns IDs into Users. Returns null (and says which ID) if one is unknown. */
    private List<User> resolveUsers(List<String> userIds) {
        List<User> result = new ArrayList<>();
        for (String id : userIds) {
            User user = findUser(id);
            if (user == null) {
                displayUserNotFoundMessage(id);
                return null;
            }
            result.add(user);
        }
        return result;
    }

    /** Seq 5-7 start the same way: ask for a group ID, validate it, find it. */
    private Group askForGroup() {
        String groupId = readLine("Group ID: ");
        if (!iv.validateId(groupId)) {
            displayErrorMessage(iv.getErrorMessage());
            return null;
        }
        Group group = findGroup(groupId);
        if (group == null) {
            displayGroupNotFoundMessage(groupId);
        }
        return group;
    }

    // =====================================================================
    // SAVING
    // =====================================================================

    private void save() {
        try {
            fm.saveAll(users, groups);
        } catch (IOException e) {
            displayErrorMessage("Could not save your data: " + e.getMessage()
                    + ". Your change is kept until you exit, but is not saved to disk.");
        }
    }

    // =====================================================================
    // READING INPUT
    // =====================================================================

    /** Thrown when the input ends (Ctrl+D or the end of a test file). */
    private static class InputClosedException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    private String readLine(String prompt) {
        System.out.print(prompt);
        if (!scanner.hasNextLine()) {
            throw new InputClosedException();
        }
        return scanner.nextLine().trim();
    }

    private BigDecimal readAmount(String prompt) {
        while (true) {
            BigDecimal value = iv.parseAmount(readLine(prompt));
            if (value != null) {
                return value;
            }
            displayErrorMessage(iv.getErrorMessage());
        }
    }

    private BigDecimal readShare(String prompt) {
        while (true) {
            BigDecimal value = iv.parseMoney(readLine(prompt));
            if (value != null) {
                return value;
            }
            displayErrorMessage(iv.getErrorMessage());
        }
    }

    private BigDecimal readPercentage(String prompt) {
        while (true) {
            BigDecimal value = iv.parsePercentage(readLine(prompt));
            if (value != null) {
                return value;
            }
            displayErrorMessage(iv.getErrorMessage());
        }
    }

    /** "u1, u2 ,u3" -> ["u1", "u2", "u3"] */
    private List<String> splitIds(String text) {
        List<String> ids = new ArrayList<>();
        for (String part : Arrays.asList(text.split(","))) {
            if (!part.trim().isEmpty()) {
                ids.add(part.trim());
            }
        }
        return ids;
    }

    private List<String> userIdsOf(List<User> list) {
        List<String> ids = new ArrayList<>();
        for (User user : list) {
            ids.add(user.getUserId());
        }
        return ids;
    }

    // =====================================================================
    // OUTPUT (the display...() messages in the sequence diagrams)
    // =====================================================================

    private void displayErrorMessage(String message) {
        System.out.println("Error: " + message);
    }

    private void displayUserNotFoundMessage(String userId) {
        displayErrorMessage("No user with ID \"" + userId.trim()
                + "\". Use option 9 to see all users.");
    }

    private void displayGroupNotFoundMessage(String groupId) {
        displayErrorMessage("No group with ID \"" + groupId.trim()
                + "\". Use option 9 to see all groups.");
    }

    private void displayDuplicateUserMessage(String userId) {
        displayErrorMessage("A user with ID \"" + userId.trim() + "\" already exists.");
    }

    private void displayDuplicateGroupMessage(String groupId) {
        displayErrorMessage("A group with ID \"" + groupId.trim() + "\" already exists.");
    }

    private void displayAlreadyMemberMessage(User user, Group group) {
        displayErrorMessage(user.getName() + " is already in " + group.getGroupName() + ".");
    }

    private void displayCreationConfirmation(User user) {
        System.out.println("Created user " + user.getName()
                + " (ID: " + user.getUserId() + ").");
    }

    private void displayGroupCreationConfirmation(Group group) {
        System.out.println("Created group " + group.getGroupName()
                + " (ID: " + group.getGroupId() + ").");
    }

    private void displayAddMemberConfirmation(User user, Group group) {
        System.out.println("Added " + user.getName() + " to " + group.getGroupName() + ".");
    }

    private void displayExpenseConfirmation(Expense expense) {
        System.out.println("Recorded expense " + expense.getExpenseId() + ": "
                + expense.getDescription() + ", " + money(expense.getAmount())
                + " paid by " + expense.getPayer().getName() + ".");
        System.out.println("Shares:");
        for (Map.Entry<User, BigDecimal> entry : expense.calculateShares().entrySet()) {
            System.out.println("  " + entry.getKey().getName() + ": " + money(entry.getValue()));
        }
    }

    private void displayGroupBalances(Group group, Map<User, BigDecimal> netBalances) {
        System.out.println("Balances for " + group.getGroupName() + ":");
        if (netBalances.isEmpty()) {
            System.out.println("  (no members yet)");
        }
        for (Map.Entry<User, BigDecimal> entry : netBalances.entrySet()) {
            BigDecimal balance = entry.getValue();
            String status;
            if (balance.signum() > 0) {
                status = "is owed " + money(balance);
            } else if (balance.signum() < 0) {
                status = "owes " + money(balance.negate());
            } else {
                status = "is settled up";
            }
            System.out.println("  " + entry.getKey().getName() + " " + status);
        }
    }

    private void displaySettlementPlan(Group group, List<DebtTransaction> transactions) {
        System.out.println("Suggested repayments for " + group.getGroupName() + ":");
        if (transactions.isEmpty()) {
            System.out.println("  Everyone is settled up. Nothing to pay.");
            return;
        }
        for (DebtTransaction t : transactions) {
            System.out.println("  " + t.getFrom().getName() + " pays "
                    + t.getTo().getName() + " " + money(t.getAmount()));
        }
        System.out.println("(This plan reduces the number of payments, "
                + "but may not always be the smallest possible.)");
    }

    private void displayExpenseHistory(Group group, List<Expense> expenses) {
        System.out.println("Expenses in " + group.getGroupName() + ":");
        if (expenses.isEmpty()) {
            System.out.println("  (no expenses yet)");
        }
        for (Expense e : expenses) {
            System.out.println("  " + e.getExpenseId() + "  [" + e.getCategory() + "]  "
                    + e.getDescription() + "  " + money(e.getAmount())
                    + "  paid by " + e.getPayer().getName()
                    + "  (" + e.getSplitType().toLowerCase() + " split among "
                    + describeUsers(e.getParticipants()) + ")");
        }
    }

    private void displayFilteredExpenses(String category, List<Expense> filtered) {
        System.out.println("Expenses in category \"" + category + "\":");
        if (filtered.isEmpty()) {
            System.out.println("  (none)");
            return;
        }
        BigDecimal total = BigDecimal.ZERO;
        for (Expense e : filtered) {
            System.out.println("  " + e.getExpenseId() + "  " + e.getDescription()
                    + "  " + money(e.getAmount()) + "  paid by " + e.getPayer().getName());
            total = total.add(e.getAmount());
        }
        System.out.println("  Total: " + money(total) + " (" + filtered.size()
                + (filtered.size() == 1 ? " expense)" : " expenses)"));
    }

    private void displaySummaryReport(String summaryReport) {
        System.out.print(summaryReport);
    }

    private void displayExportConfirmation(Path file) {
        System.out.println("Report saved to " + file.toAbsolutePath());
    }

    private String describeUsers(List<User> list) {
        List<String> parts = new ArrayList<>();
        for (User user : list) {
            parts.add(user.getName() + " (" + user.getUserId() + ")");
        }
        return String.join(", ", parts);
    }

    private static String money(BigDecimal value) {
        return "$" + value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
