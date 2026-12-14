import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.stream.Stream;

/**
 * SmartSplit automated tests (plain Java, no JUnit needed).
 *
 * Compile together with the project classes, then run:
 *   javac -d test-out *.java path/to/SmartSplitTest.java
 *   java -cp test-out SmartSplitTest
 *
 * Every test case records: ID, area, input, expected result, actual result
 * and PASS/FAIL. The results are printed and written to
 *   test-results/test-report.md   (Markdown table, for the project report)
 *   test-results/test-report.csv  (open in Excel / paste into Word)
 *
 * All files the tests create go into a temporary folder that is deleted at
 * the end, so the real data/ and reports/ folders are never touched.
 */
public class SmartSplitTest {

    /** One row of the test report. */
    private static final class Result {
        final String id, area, input, expected, actual;
        final boolean pass;

        Result(String id, String area, String input, String expected, String actual) {
            this.id = id;
            this.area = area;
            this.input = input;
            this.expected = expected;
            this.actual = actual;
            this.pass = actual.equals(expected) || actual.startsWith(expected + ": ");
        }
    }

    /** The code a test runs. It returns the "actual" text. */
    private interface Check {
        String run() throws Exception;
    }

    private static final List<Result> results = new ArrayList<>();
    private static Path tempRoot;

    // =====================================================================
    // MAIN
    // =====================================================================

    public static void main(String[] args) throws Exception {
        tempRoot = Files.createTempDirectory("smartsplit-test-");
        try {
            splittingTests();
            modelRuleTests();
            balanceAndSettlementTests();
            demoDataTests();
            inputValidationTests();
            persistenceTests();
            reportTests();
            cliWorkflowTests();
            reviewerRequirementTests();
        } finally {
            deleteFolder(tempRoot);
        }
        writeReport(Paths.get("test-results"));
    }

    // =====================================================================
    // 1. EXPENSE SPLITTING AND ROUNDING
    // =====================================================================

    private static void splittingTests() {
        User a = new User("alice", "Alice");
        User b = new User("bob", "Bob");
        User c = new User("chen", "Chen");
        List<User> abc = list(a, b, c);

        test("T01", "Equal split", "$100.00 split equally by Alice, Bob, Chen",
                "33.34, 33.33, 33.33 (sum 100.00)",
                () -> sharesWithSum(new EqualExpense("e1", money("100.00"), a, abc, "Food", "Groceries")));

        test("T02", "Equal split / rounding", "$0.10 split equally by 3 people",
                "0.04, 0.03, 0.03 (sum 0.10)",
                () -> sharesWithSum(new EqualExpense("e1", money("0.10"), a, abc, "Food", "Gum")));

        test("T03", "Equal split / rounding", "$45.50 split equally by 4 people",
                "11.38, 11.38, 11.37, 11.37 (sum 45.50)",
                () -> sharesWithSum(new EqualExpense("e1", money("45.50"), a,
                        list(a, b, c, new User("dana", "Dana")), "Travel", "Taxi")));

        test("T04", "Exact split", "$2400.00 rent: Alice 900, Bob 750, Chen 750",
                "900.00, 750.00, 750.00 (sum 2400.00)",
                () -> sharesWithSum(new ExactExpense("e1", money("2400.00"), a, abc, "Rent", "Rent",
                        details(a, "900", b, "750", c, "750"))));

        test("T05", "Exact split / validation", "$10.00 with exact shares 3 + 3 + 3 (= 9.00)",
                "IllegalArgumentException",
                () -> describe(() -> new ExactExpense("e1", money("10.00"), a, abc, "Food", "x",
                        details(a, "3", b, "3", c, "3"))));

        test("T06", "Exact split / validation", "Exact share with 3 decimals (3.333)",
                "IllegalArgumentException",
                () -> describe(() -> new ExactExpense("e1", money("10.00"), a, abc, "Food", "x",
                        details(a, "3.333", b, "3.333", c, "3.334"))));

        test("T07", "Percentage split", "$90.00 electricity at 30% / 30% / 40%",
                "27.00, 27.00, 36.00 (sum 90.00)",
                () -> sharesWithSum(new PercentageExpense("e1", money("90.00"), a, abc, "Utilities", "Power",
                        details(a, "30", b, "30", c, "40"))));

        test("T08", "Percentage split / rounding", "$10.00 at 33.33% / 33.33% / 33.34%",
                "3.33, 3.33, 3.34 (sum 10.00)",
                () -> sharesWithSum(new PercentageExpense("e1", money("10.00"), a, abc, "Food", "x",
                        details(a, "33.33", b, "33.33", c, "33.34"))));

        test("T09", "Percentage split / rounding",
                "$100.00 at 33.3333% / 33.3333% / 33.3334% (largest remainder gets the extra cent)",
                "33.33, 33.33, 33.34 (sum 100.00)",
                () -> sharesWithSum(new PercentageExpense("e1", money("100.00"), a, abc, "Food", "x",
                        details(a, "33.3333", b, "33.3333", c, "33.3334"))));

        test("T10", "Percentage split / validation", "$10.00 at 33.33% x 3 (= 99.99%)",
                "IllegalArgumentException",
                () -> describe(() -> new PercentageExpense("e1", money("10.00"), a, abc, "Food", "x",
                        details(a, "33.33", b, "33.33", c, "33.33"))));

        ExpenseFactory factory = new ExpenseFactory();
        test("T11", "Factory pattern", "createExpense(\"equal\" / \"EXACT\" / \"Percentage\", ...)",
                "EqualExpense, ExactExpense, PercentageExpense",
                () -> factory.createExpense("equal", "e1", money("9"), a, abc, "F", "d", null)
                        .getClass().getSimpleName()
                        + ", " + factory.createExpense("EXACT", "e2", money("9"), a, abc, "F", "d",
                                details(a, "3", b, "3", c, "3")).getClass().getSimpleName()
                        + ", " + factory.createExpense("Percentage", "e3", money("9"), a, abc, "F", "d",
                                details(a, "50", b, "25", c, "25")).getClass().getSimpleName());

        test("T12", "Factory pattern", "createExpense(\"RANDOM\", ...)",
                "IllegalArgumentException",
                () -> describe(() -> factory.createExpense("RANDOM", "e1", money("9"), a, abc,
                        "F", "d", null)));
    }

    // =====================================================================
    // 2. MODEL RULES (Expense and Group)
    // =====================================================================

    private static void modelRuleTests() {
        User a = new User("alice", "Alice");
        User b = new User("bob", "Bob");
        User outsider = new User("zed", "Zed");

        test("T13", "Expense rules", "Expense with amount -5.00",
                "IllegalArgumentException",
                () -> describe(() -> new EqualExpense("e1", money("-5.00"), a, list(a, b), "F", "d")));

        test("T14", "Expense rules", "Participants Alice, Alice (listed twice)",
                "IllegalArgumentException",
                () -> describe(() -> new EqualExpense("e1", money("10"), a, list(a, a), "F", "d")));

        test("T15", "Group rules", "Add Alice to a group twice",
                "IllegalArgumentException",
                () -> {
                    Group g = new Group("g1", "Test");
                    g.addMember(a);
                    return describe(() -> g.addMember(a));
                });

        test("T16", "Group rules", "Expense paid by Zed, who is not in the group",
                "IllegalArgumentException",
                () -> {
                    Group g = new Group("g1", "Test");
                    g.addMember(a);
                    g.addMember(b);
                    return describe(() -> g.addExpense(
                            new EqualExpense("e1", money("10"), outsider, list(a, b), "F", "d")));
                });
    }

    // =====================================================================
    // 3. BALANCES AND GREEDY DEBT SIMPLIFICATION
    // =====================================================================

    private static void balanceAndSettlementTests() {
        User a = new User("alice", "Alice");
        User b = new User("bob", "Bob");
        User c = new User("chen", "Chen");
        Group g = new Group("g1", "Test");
        g.addMember(a);
        g.addMember(b);
        g.addMember(c);
        g.addExpense(new EqualExpense("e1", money("90.00"), a, list(a, b, c), "Food", "Dinner"));

        test("T17", "Net balances", "Alice pays $90.00, split equally by Alice, Bob, Chen",
                "Alice +60.00, Bob -30.00, Chen -30.00",
                () -> balances(g.calculateNetBalances()));

        DebtSimplificationStrategy strategy = new GreedyDebtSimplifier();
        test("T18", "Greedy settlement", "Balances from T17",
                "Bob pays Alice $30.00; Chen pays Alice $30.00",
                () -> payments(strategy.simplifyDebts(g.calculateNetBalances())));

        test("T19", "Greedy settlement", "Everyone's balance is 0.00",
                "(no payments)",
                () -> {
                    Map<User, BigDecimal> zero = new LinkedHashMap<>();
                    zero.put(a, money("0"));
                    zero.put(b, money("0"));
                    return payments(strategy.simplifyDebts(zero));
                });

        test("T20", "Greedy settlement", "Alice +50, Bob +30, Chen -60, Dana -20",
                "Chen pays Alice $50.00; Chen pays Bob $10.00; Dana pays Bob $20.00",
                () -> {
                    Map<User, BigDecimal> m = new LinkedHashMap<>();
                    m.put(a, money("50"));
                    m.put(b, money("30"));
                    m.put(c, money("-60"));
                    m.put(new User("dana", "Dana"), money("-20"));
                    return payments(strategy.simplifyDebts(m));
                });
    }

    // =====================================================================
    // 4. DEMO DATA (expected values were worked out by hand, see CHANGELOG)
    // =====================================================================

    private static void demoDataTests() {
        List<User> users = new ArrayList<>();
        List<Group> groups = new ArrayList<>();
        new DemoDataInitializer().addDemoData(users, groups);
        Group apt = groups.get(0);
        Group trip = groups.get(1);

        test("T21", "Demo data", "Load demo data into empty lists",
                "4 users, 2 groups, 5 + 5 expenses",
                () -> users.size() + " users, " + groups.size() + " groups, "
                        + apt.getExpenses().size() + " + " + trip.getExpenses().size() + " expenses");

        test("T22", "Demo data / balances", "Group \"Roommates\" (apt) net balances",
                "Alice Wang +1438.41, Bob Smith -749.08, Chen Li -689.33",
                () -> balances(apt.calculateNetBalances()));

        test("T23", "Demo data / balances", "Group \"Spring Break Trip\" (trip) net balances",
                "Alice Wang -127.98, Bob Smith -228.28, Chen Li -118.87, Dana Lopez +475.13",
                () -> balances(trip.calculateNetBalances()));

        test("T24", "Demo data / settlement", "Settlement plan for \"Spring Break Trip\"",
                "Alice Wang pays Dana Lopez $127.98; Bob Smith pays Dana Lopez $228.28; "
                        + "Chen Li pays Dana Lopez $118.87",
                () -> payments(new GreedyDebtSimplifier().simplifyDebts(trip.calculateNetBalances())));

        test("T25", "Demo data", "Load demo data a second time",
                "IllegalStateException",
                () -> describe(() -> new DemoDataInitializer().addDemoData(users, groups)));
    }

    // =====================================================================
    // 5. INPUT VALIDATION
    // =====================================================================

    private static void inputValidationTests() {
        InputValidator iv = new InputValidator();

        test("T26", "Input validation", "parseAmount(\"$12.50\"), parseAmount(\"12\")",
                "12.50, 12",
                () -> iv.parseAmount("$12.50").toPlainString() + ", "
                        + iv.parseAmount("12").toPlainString());

        test("T27", "Input validation", "parseAmount of \"abc\", \"-5\", \"12.345\", \"1e9\"",
                "all rejected (null)",
                () -> (iv.parseAmount("abc") == null && iv.parseAmount("-5") == null
                        && iv.parseAmount("12.345") == null && iv.parseAmount("1e9") == null)
                        ? "all rejected (null)" : "some accepted");

        test("T28", "Input validation", "parsePercentage(\"50%\")",
                "50",
                () -> iv.parsePercentage("50%").toPlainString());

        test("T29", "Input validation", "validateUserDetails(\"amy;b\", \"Amy\")",
                "false",
                () -> String.valueOf(iv.validateUserDetails("amy;b", "Amy")));

        test("T30", "Input validation", "validateUserDetails(\"alice\", \"\") (empty name)",
                "false",
                () -> String.valueOf(iv.validateUserDetails("alice", "")));

        test("T31", "Input validation",
                "validateSplit($10.00, [a, b, c], PERCENTAGE, 33.33% each)",
                "false",
                () -> {
                    Map<String, BigDecimal> d = new LinkedHashMap<>();
                    d.put("a", money("33.33"));
                    d.put("b", money("33.33"));
                    d.put("c", money("33.33"));
                    return String.valueOf(iv.validateSplit(money("10.00"),
                            Arrays.asList("a", "b", "c"), "PERCENTAGE", d));
                });

        test("T32", "Input validation",
                "validateSplit($10.00, [a, b], EXACT, a = 6.00, b = 4.00)",
                "true",
                () -> {
                    Map<String, BigDecimal> d = new LinkedHashMap<>();
                    d.put("a", money("6.00"));
                    d.put("b", money("4.00"));
                    return String.valueOf(iv.validateSplit(money("10.00"),
                            Arrays.asList("a", "b"), "EXACT", d));
                });
    }

    // =====================================================================
    // 6. SAVING AND LOADING (FileManager, CSV)
    // =====================================================================

    private static void persistenceTests() throws IOException {
        test("T33", "File storage", "Load from an empty folder (no CSV files yet)",
                "0 users, 0 groups",
                () -> {
                    FileManager fm = new FileManager(tempRoot.resolve("empty").toString());
                    List<User> u = fm.loadUsers();
                    return u.size() + " users, " + fm.loadGroups(u).size() + " groups";
                });

        test("T34", "File storage", "Save demo data, then load it with a new FileManager",
                "4 users, 2 groups, 10 expenses, same balances",
                () -> {
                    String folder = tempRoot.resolve("roundtrip").toString();
                    List<User> users = new ArrayList<>();
                    List<Group> groups = new ArrayList<>();
                    new DemoDataInitializer().addDemoData(users, groups);
                    new FileManager(folder).saveAll(users, groups);

                    FileManager fm = new FileManager(folder);
                    List<User> u2 = fm.loadUsers();
                    List<Group> g2 = fm.loadGroups(u2);
                    int expenses = g2.get(0).getExpenses().size() + g2.get(1).getExpenses().size();
                    boolean same = balances(groups.get(0).calculateNetBalances())
                            .equals(balances(g2.get(0).calculateNetBalances()))
                            && balances(groups.get(1).calculateNetBalances())
                            .equals(balances(g2.get(1).calculateNetBalances()));
                    return u2.size() + " users, " + g2.size() + " groups, " + expenses
                            + " expenses, " + (same ? "same balances" : "DIFFERENT balances");
                });

        test("T35", "File storage", "Save a description with a comma and quotes: Dinner, \"Joe's\"",
                "Dinner, \"Joe's\"",
                () -> {
                    String folder = tempRoot.resolve("csv-escape").toString();
                    User a = new User("a", "Ann");
                    Group g = new Group("g", "G");
                    g.addMember(a);
                    g.addExpense(new EqualExpense("e1", money("5"), a, list(a), "Food",
                            "Dinner, \"Joe's\""));
                    new FileManager(folder).saveAll(list(a), list(g));
                    FileManager fm = new FileManager(folder);
                    List<User> u2 = fm.loadUsers();
                    return fm.loadGroups(u2).get(0).getExpenses().get(0).getDescription();
                });

        test("T36", "File storage / errors", "users.csv with one damaged line (ID \"amy;b\")",
                "bad line skipped: 1 user loaded, hadLoadProblems = true",
                () -> {
                    Path folder = tempRoot.resolve("damaged");
                    Files.createDirectories(folder);
                    Files.write(folder.resolve("users.csv"),
                            "userId,name\nalice,Alice\namy;b,Amy\n".getBytes(StandardCharsets.UTF_8));
                    FileManager fm = new FileManager(folder.toString());
                    PrintStream oldErr = System.err;
                    PrintStream oldOut = System.out;
                    List<User> u;
                    try {
                        // FileManager prints a warning; keep it out of the test output.
                        PrintStream quiet = new PrintStream(new ByteArrayOutputStream());
                        System.setErr(quiet);
                        System.setOut(quiet);
                        u = fm.loadUsers();
                    } finally {
                        System.setErr(oldErr);
                        System.setOut(oldOut);
                    }
                    return "bad line skipped: " + u.size() + " user loaded, hadLoadProblems = "
                            + fm.hadLoadProblems();
                });
    }

    // =====================================================================
    // 7. REPORTS (ReportGenerator)
    // =====================================================================

    private static void reportTests() {
        List<User> users = new ArrayList<>();
        List<Group> groups = new ArrayList<>();
        new DemoDataInitializer().addDemoData(users, groups);
        Group apt = groups.get(0);
        ReportGenerator rg = new ReportGenerator(tempRoot.resolve("reports").toString());

        test("T37", "Filter by category", "Roommates expenses, filter \"food\" (lower case)",
                "2 expenses: Weekly groceries, Pizza night",
                () -> {
                    List<Expense> f = rg.filterByCategory(apt.getExpenses(), "food");
                    List<String> names = new ArrayList<>();
                    for (Expense e : f) {
                        names.add(e.getDescription());
                    }
                    return f.size() + " expenses: " + String.join(", ", names);
                });

        test("T38", "Summary report", "generateSummary(Roommates)",
                "contains \"Total spending: $2687.50\" and \"Alice Wang is owed $1438.41\"",
                () -> {
                    String s = rg.generateSummary(apt);
                    boolean ok = s.contains("Total spending: $2687.50")
                            && s.contains("Alice Wang is owed $1438.41");
                    return ok ? "contains \"Total spending: $2687.50\" and \"Alice Wang is owed $1438.41\""
                            : "missing text";
                });

        test("T39", "Export text report", "exportTextReport(summary, \"apt-summary\")",
                "file apt-summary.txt created with the same text",
                () -> {
                    String s = rg.generateSummary(apt);
                    Path p = rg.exportTextReport(s, "apt-summary");
                    String back = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
                    return back.equals(s) ? "file " + p.getFileName() + " created with the same text"
                            : "file text differs";
                });

        test("T40", "Export text report / safety", "File name \"../users\"",
                "IllegalArgumentException",
                () -> describe(() -> rg.getReportPath("../users")));
    }

    // =====================================================================
    // 8. COMMAND-LINE WORKFLOW (CLIController with typed input)
    // =====================================================================

    private static void cliWorkflowTests() {
        // Menu: 1 user, 1 user, 2 group, 3 add, 3 add, 4 expense, 5 balances, 6 plan, 0 exit
        String script = String.join("\n",
                "1", "u1", "Uma",
                "1", "u2", "Vic",
                "2", "g1", "Flat",
                "3", "g1", "u1",
                "3", "g1", "u2",
                "4", "g1", "30", "u1", "", "1", "Food", "Lunch",
                "5", "g1",
                "6", "g1",
                "0", "");
        String folder = tempRoot.resolve("cli").toString();

        test("T41", "CLI workflow",
                "Menu 1,1,2,3,3: create Uma (u1), Vic (u2), group Flat (g1), add both; "
                        + "menu 4: $30 lunch paid by u1, split equally; menu 5 and 6",
                "\"Uma is owed $15.00\", \"Vic owes $15.00\", \"Vic pays Uma $15.00\"",
                () -> {
                    String out = runCli(folder, script);
                    List<String> found = new ArrayList<>();
                    for (String s : new String[] {"Uma is owed $15.00", "Vic owes $15.00",
                            "Vic pays Uma $15.00"}) {
                        found.add(out.contains(s) ? "\"" + s + "\"" : "MISSING " + s);
                    }
                    return String.join(", ", found);
                });

        test("T42", "CLI workflow / saving", "Restart: load the folder saved by T41",
                "2 users, 1 group, 1 expense",
                () -> {
                    FileManager fm = new FileManager(folder);
                    List<User> u = fm.loadUsers();
                    List<Group> g = fm.loadGroups(u);
                    return u.size() + " users, " + g.size() + " group, "
                            + g.get(0).getExpenses().size() + " expense";
                });

        String retry = String.join("\n",
                "4", "g1", "10", "u1", "", "3", "33.33", "33.33",   // 66.66% -> asked again
                "3", "50", "50", "Food", "Snacks",                  // 50/50 -> accepted
                "0", "");
        test("T43", "CLI workflow / validation",
                "Menu 4 with percentages 33.33% + 33.33%, then 50% + 50%",
                "error shown, split asked again, expense recorded",
                () -> {
                    String out = runCli(folder, retry);
                    boolean asked = out.contains("Please enter the split again.");
                    boolean recorded = out.contains("Recorded expense e2: Snacks");
                    return (asked ? "error shown, split asked again" : "NOT asked again")
                            + ", " + (recorded ? "expense recorded" : "NOT recorded");
                });

        test("T44", "CLI workflow / validation", "Menu 1 with user ID \"bad id\" (contains a space)",
                "error message shown, no user created",
                () -> {
                    String out = runCli(tempRoot.resolve("cli-bad").toString(),
                            String.join("\n", "1", "bad id", "Bad", "0", ""));
                    boolean error = out.contains("Error: \"bad id\" is not a valid ID");
                    boolean created = out.contains("Created user");
                    return (error ? "error message shown" : "no error")
                            + ", " + (created ? "user created" : "no user created");
                });
    }


    // =====================================================================
    // 9. TA REVIEW COMMENTS: persistence and validation
    // =====================================================================

    private static void reviewerRequirementTests() throws IOException {
        InputValidator iv = new InputValidator();
        String flat = tempRoot.resolve("ta").toString();

        test("T45", "TA 2: duplicate user (CLI)", "Menu 1 twice with user ID \"u1\"",
                "second attempt refused, 1 user saved",
                () -> {
                    String out = runCli(flat, String.join("\n",
                            "1", "u1", "Uma", "1", "u1", "Uma Again", "0", ""));
                    boolean refused = out.contains("A user with ID \"u1\" already exists.");
                    FileManager fm = new FileManager(flat);
                    return (refused ? "second attempt refused" : "NOT refused")
                            + ", " + fm.loadUsers().size() + " user saved";
                });

        test("T46", "TA 2: duplicate group (CLI)", "Menu 2 twice with group ID \"g1\"",
                "second attempt refused",
                () -> runCli(flat, String.join("\n",
                        "2", "g1", "Flat", "2", "g1", "Other", "0", ""))
                        .contains("A group with ID \"g1\" already exists.")
                        ? "second attempt refused" : "NOT refused");

        test("T47", "TA 2: duplicate member (CLI)", "Menu 3 adds u1 to g1 twice",
                "second attempt refused",
                () -> runCli(flat, String.join("\n",
                        "3", "g1", "u1", "3", "g1", "u1", "0", ""))
                        .contains("Uma is already in Flat.")
                        ? "second attempt refused" : "NOT refused");

        test("T48", "TA 2: invalid amount", "parseAmount(\"0\") and parseAmount(\"\")",
                "both rejected (null)",
                () -> (iv.parseAmount("0") == null && iv.parseAmount("") == null)
                        ? "both rejected (null)" : "accepted");

        test("T49", "TA 2: invalid amount (model)", "new EqualExpense with amount 0.00",
                "IllegalArgumentException",
                () -> {
                    User a = new User("a", "A");
                    return describe(() -> new EqualExpense("e1", money("0.00"), a, list(a), "F", "d"));
                });

        test("T50", "TA 2: missing details", "validateExpenseInput with empty category",
                "false: Category cannot be empty.",
                () -> {
                    boolean ok = iv.validateExpenseInput(money("10"), "a", Arrays.asList("a"),
                            "EQUAL", new LinkedHashMap<>(), " ", "Lunch");
                    return ok + ": " + iv.getErrorMessage();
                });

        test("T51", "TA 2: name too long", "validateUserDetails(\"bob\", 51 characters)",
                "false",
                () -> String.valueOf(iv.validateUserDetails("bob",
                        "abcdefghijklmnopqrstuvwxyzabcdefghijklmnopqrstuvwxy")));

        test("T52", "TA 2: negative share", "validateSplit($10, EXACT, a = 15.00, b = -5.00)",
                "false",
                () -> {
                    Map<String, BigDecimal> m = new LinkedHashMap<>();
                    m.put("a", money("15.00"));
                    m.put("b", money("-5.00"));
                    return String.valueOf(iv.validateSplit(money("10"),
                            Arrays.asList("a", "b"), "EXACT", m));
                });

        test("T53", "TA 2: percentage over 100", "parsePercentage(\"150\")",
                "rejected (null)",
                () -> iv.parsePercentage("150") == null ? "rejected (null)" : "accepted");

        test("T54", "TA 2: payer not in group (CLI)",
                "Menu 4 in g1 with payer \"zed\" (exists but not a member), then u1",
                "refused and asked again, expense recorded",
                () -> {
                    String out = runCli(flat, String.join("\n",
                            "1", "zed", "Zed",
                            "4", "g1", "12", "zed", "u1", "", "1", "Food", "Tea", "0", ""));
                    boolean refused = out.contains("Zed is not in Flat.");
                    boolean recorded = out.contains("Recorded expense e1: Tea");
                    return (refused ? "refused and asked again" : "NOT refused")
                            + ", " + (recorded ? "expense recorded" : "NOT recorded");
                });

        test("T55", "TA 1: data kept after restart",
                "Start the program again on the folder used in T45-T54",
                "2 users, 1 group with 1 member and 1 expense",
                () -> {
                    FileManager fm = new FileManager(flat);
                    List<User> u = fm.loadUsers();
                    List<Group> g = fm.loadGroups(u);
                    return u.size() + " users, " + g.size() + " group with "
                            + g.get(0).getMembers().size() + " member and "
                            + g.get(0).getExpenses().size() + " expense";
                });

        test("T56", "TA 1 + 2: tampered file", "expenses.csv edited so percentages add up to 90%",
                "invalid expense rejected on load, 0 expenses loaded",
                () -> {
                    Path folder = tempRoot.resolve("tampered");
                    Files.createDirectories(folder);
                    Files.write(folder.resolve("users.csv"),
                            "userId,name\na,Ann\nb,Ben\n".getBytes(StandardCharsets.UTF_8));
                    Files.write(folder.resolve("groups.csv"),
                            "groupId,groupName,memberIds\ng,G,a;b\n".getBytes(StandardCharsets.UTF_8));
                    Files.write(folder.resolve("expenses.csv"),
                            ("expenseId,groupId,splitType,amount,payerId,participantIds,category,description,splitDetails\n"
                                    + "e1,g,PERCENTAGE,10.00,a,a;b,Food,Lunch,a=50;b=40\n")
                                    .getBytes(StandardCharsets.UTF_8));
                    PrintStream oldOut = System.out;
                    PrintStream oldErr = System.err;
                    try {
                        PrintStream quiet = new PrintStream(new ByteArrayOutputStream());
                        System.setOut(quiet);
                        System.setErr(quiet);
                        FileManager fm = new FileManager(folder.toString());
                        List<User> u = fm.loadUsers();
                        int n = fm.loadGroups(u).get(0).getExpenses().size();
                        return (fm.hadLoadProblems() ? "invalid expense rejected on load" : "NOT rejected")
                                + ", " + n + " expenses loaded";
                    } finally {
                        System.setOut(oldOut);
                        System.setErr(oldErr);
                    }
                });
    }

    /** Runs the command-line menu with typed input and returns what it printed. */
    private static String runCli(String dataFolder, String typedInput) {
        PrintStream oldOut = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(buffer, true));
            Scanner scanner = new Scanner(new ByteArrayInputStream(
                    typedInput.getBytes(StandardCharsets.UTF_8)));
            new CLIController(new FileManager(dataFolder), scanner).run();
        } finally {
            System.setOut(oldOut);
        }
        return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
    }

    // =====================================================================
    // HELPERS
    // =====================================================================

    private static void test(String id, String area, String input, String expected, Check check) {
        String actual;
        try {
            actual = check.run();
        } catch (Exception e) {
            actual = "UNEXPECTED " + e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        Result r = new Result(id, area, input, expected, actual);
        results.add(r);
        System.out.println((r.pass ? "PASS  " : "FAIL  ") + id + "  " + area + "  ->  " + actual);
    }

    /** Runs code that should throw, and returns "ExceptionName: message" (or "no exception"). */
    private static String describe(Runnable code) {
        try {
            code.run();
            return "no exception";
        } catch (RuntimeException e) {
            return e.getClass().getSimpleName() + ": " + e.getMessage();
        }
    }

    private static String sharesWithSum(Expense expense) {
        List<String> parts = new ArrayList<>();
        BigDecimal sum = BigDecimal.ZERO;
        for (BigDecimal share : expense.calculateShares().values()) {
            parts.add(share.toPlainString());
            sum = sum.add(share);
        }
        return String.join(", ", parts) + " (sum " + sum.toPlainString() + ")";
    }

    private static String balances(Map<User, BigDecimal> balances) {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<User, BigDecimal> e : balances.entrySet()) {
            BigDecimal v = e.getValue();
            parts.add(e.getKey().getName() + " " + (v.signum() > 0 ? "+" : "") + v.toPlainString());
        }
        return String.join(", ", parts);
    }

    private static String payments(List<DebtTransaction> transactions) {
        if (transactions.isEmpty()) {
            return "(no payments)";
        }
        List<String> parts = new ArrayList<>();
        for (DebtTransaction t : transactions) {
            parts.add(t.toString());
        }
        return String.join("; ", parts);
    }

    private static BigDecimal money(String text) {
        return new BigDecimal(text);
    }

    @SafeVarargs
    private static <T> List<T> list(T... items) {
        List<T> result = new ArrayList<>();
        for (T item : items) {
            result.add(item);
        }
        return result;
    }

    private static Map<User, BigDecimal> details(Object... userValuePairs) {
        Map<User, BigDecimal> map = new LinkedHashMap<>();
        for (int i = 0; i < userValuePairs.length; i += 2) {
            map.put((User) userValuePairs[i], new BigDecimal((String) userValuePairs[i + 1]));
        }
        return map;
    }

    private static void deleteFolder(Path folder) throws IOException {
        if (!Files.exists(folder)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(folder)) {
            paths.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        }
    }

    // =====================================================================
    // REPORT FILES
    // =====================================================================

    private static void writeReport(Path folder) throws IOException {
        Files.createDirectories(folder);
        int passed = 0;
        for (Result r : results) {
            if (r.pass) {
                passed++;
            }
        }
        String when = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        String summary = passed + " of " + results.size() + " tests passed";

        StringBuilder md = new StringBuilder();
        md.append("# SmartSplit Test Report\n\n");
        md.append("Run on ").append(when).append(" with Java ")
                .append(System.getProperty("java.version")).append(". **")
                .append(summary).append(".**\n\n");
        md.append("| ID | Area | Input | Expected | Actual | Result |\n");
        md.append("|---|---|---|---|---|---|\n");
        for (Result r : results) {
            md.append("| ").append(r.id)
                    .append(" | ").append(mdCell(r.area))
                    .append(" | ").append(mdCell(r.input))
                    .append(" | ").append(mdCell(r.expected))
                    .append(" | ").append(mdCell(r.actual))
                    .append(" | ").append(r.pass ? "PASS" : "**FAIL**")
                    .append(" |\n");
        }

        StringBuilder csv = new StringBuilder("ID,Area,Input,Expected,Actual,Result\n");
        for (Result r : results) {
            csv.append(String.join(",", csvCell(r.id), csvCell(r.area), csvCell(r.input),
                    csvCell(r.expected), csvCell(r.actual), r.pass ? "PASS" : "FAIL")).append('\n');
        }

        Files.write(folder.resolve("test-report.md"), md.toString().getBytes(StandardCharsets.UTF_8));
        // The BOM lets Excel open the CSV as UTF-8.
        Files.write(folder.resolve("test-report.csv"),
                ("\uFEFF" + csv).getBytes(StandardCharsets.UTF_8));

        System.out.println();
        System.out.println(summary + ".");
        System.out.println("Report written to " + folder.toAbsolutePath().resolve("test-report.md"));
        System.out.println("              and " + folder.toAbsolutePath().resolve("test-report.csv"));
        if (passed != results.size()) {
            System.exit(1);
        }
    }

    private static String mdCell(String text) {
        return text.replace("|", "\\|").replace("\n", " ");
    }

    private static String csvCell(String text) {
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }
}
