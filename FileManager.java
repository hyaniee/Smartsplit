import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Saves SmartSplit data to CSV files and loads it back when the program starts.
 *
 * Three files are kept in one data folder:
 *
 *   users.csv     userId,name
 *   groups.csv    groupId,groupName,memberIds
 *   expenses.csv  expenseId,groupId,splitType,amount,payerId,participantIds,
 *                 category,description,splitDetails
 *
 * Lists inside one column are joined with ";"  e.g.  u1;u2;u3
 * Split details are written as id=number pairs     e.g.  u1=60;u2=40
 *
 * Loading never crashes the program. A missing file just means "no data yet",
 * and a bad line is skipped with a warning so the rest of the data still loads.
 */
public class FileManager {

    private static final String USERS_FILE = "users.csv";
    private static final String GROUPS_FILE = "groups.csv";
    private static final String EXPENSES_FILE = "expenses.csv";

    private static final String USERS_HEADER = "userId,name";
    private static final String GROUPS_HEADER = "groupId,groupName,memberIds";
    private static final String EXPENSES_HEADER =
            "expenseId,groupId,splitType,amount,payerId,participantIds,"
                    + "category,description,splitDetails";

    // Separators used inside a single CSV column.
    private static final String LIST_SEPARATOR = ";";
    private static final String PAIR_SEPARATOR = "=";

    private static final DateTimeFormatter BACKUP_TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final Path dataFolder;
    private final ExpenseFactory expenseFactory;

    // True if the last load skipped anything. In that case the files on disk
    // hold data that is NOT in memory, so saving would delete it for good.
    private boolean loadHadProblems = false;

    // Makes sure we back up the original files only once, before the first
    // save. Later saves must not replace that backup with the smaller data.
    private boolean backupDone = false;

    public FileManager(String dataFolderName) {
        if (dataFolderName == null || dataFolderName.trim().isEmpty()) {
            throw new IllegalArgumentException("Data folder name cannot be empty.");
        }
        this.dataFolder = Paths.get(dataFolderName.trim());
        this.expenseFactory = new ExpenseFactory();
    }

    // =====================================================================
    // SAVING
    // =====================================================================

    /**
     * Writes every user, group and expense to the CSV files,
     * replacing whatever was saved before.
     */
    public void saveAll(List<User> users, List<Group> groups) throws IOException {
        Files.createDirectories(dataFolder);

        if (loadHadProblems && !backupDone) {
            backUpOriginalFiles();
        }

        saveUsers(users);
        saveGroups(groups);
        saveExpenses(groups);
    }

    private void saveUsers(List<User> users) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add(USERS_HEADER);

        for (User user : users) {
            lines.add(toCsvLine(user.getUserId(), user.getName()));
        }

        writeLines(USERS_FILE, lines);
    }

    private void saveGroups(List<Group> groups) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add(GROUPS_HEADER);

        for (Group group : groups) {
            String memberIds = joinUserIds(group.getMembers());
            lines.add(toCsvLine(group.getGroupId(), group.getGroupName(), memberIds));
        }

        writeLines(GROUPS_FILE, lines);
    }

    private void saveExpenses(List<Group> groups) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add(EXPENSES_HEADER);

        // Expenses live inside groups, so we save the group ID with each one.
        for (Group group : groups) {
            for (Expense expense : group.getExpenses()) {
                lines.add(toCsvLine(
                        expense.getExpenseId(),
                        group.getGroupId(),
                        expense.getSplitType(),
                        expense.getAmount().toPlainString(),
                        expense.getPayer().getUserId(),
                        joinUserIds(expense.getParticipants()),
                        expense.getCategory(),
                        expense.getDescription(),
                        joinSplitDetails(expense.getSplitDetails())));
            }
        }

        writeLines(EXPENSES_FILE, lines);
    }

    /**
     * Copies the current CSV files into a new folder such as
     * data/backup-20261208-153000/ so the skipped data can be fixed by hand.
     * If the copy fails we throw, and saveAll stops before overwriting anything.
     */
    private void backUpOriginalFiles() throws IOException {
        Path backupFolder = dataFolder.resolve(
                "backup-" + LocalDateTime.now().format(BACKUP_TIME_FORMAT));
        Files.createDirectories(backupFolder);

        for (String fileName : new String[] {USERS_FILE, GROUPS_FILE, EXPENSES_FILE}) {
            Path original = dataFolder.resolve(fileName);
            if (Files.exists(original)) {
                Files.copy(original, backupFolder.resolve(fileName),
                        StandardCopyOption.REPLACE_EXISTING);
            }
        }

        backupDone = true;
        System.out.println("Some saved data could not be loaded earlier. "
                + "The original files were backed up to " + backupFolder);
    }

    /**
     * True if the last load skipped any data. The CLI can use this to
     * tell the user that a backup will be made on the next save.
     */
    public boolean hadLoadProblems() {
        return loadHadProblems;
    }

    // =====================================================================
    // LOADING
    // =====================================================================

    /**
     * Reads users.csv. Returns an empty list if the file does not exist yet.
     * Call this first, then loadGroups(users). This starts a new load.
     */
    public List<User> loadUsers() {
        loadHadProblems = false;
        backupDone = false;

        List<User> users = new ArrayList<>();
        Map<String, User> seenIds = new LinkedHashMap<>();

        List<String[]> rows = readRows(USERS_FILE, 2);

        for (int i = 0; i < rows.size(); i++) {
            String[] row = rows.get(i);
            try {
                User user = new User(row[0], row[1]);

                if (seenIds.containsKey(user.getUserId())) {
                    throw new IllegalArgumentException(
                            "duplicate user ID " + user.getUserId());
                }

                seenIds.put(user.getUserId(), user);
                users.add(user);

            } catch (IllegalArgumentException e) {
                warnBadRow(USERS_FILE, row, e.getMessage());
            }
        }

        return users;
    }

    /**
     * Reads groups.csv and then expenses.csv.
     * Needs the users that were already loaded, because groups and expenses
     * only store user IDs and we have to turn those back into User objects.
     */
    public List<Group> loadGroups(List<User> users) {
        // Look up users by ID, like a Python dict: {"u1": User(...), ...}
        Map<String, User> usersById = new LinkedHashMap<>();
        for (User user : users) {
            usersById.put(user.getUserId(), user);
        }

        List<Group> groups = new ArrayList<>();
        Map<String, Group> groupsById = new LinkedHashMap<>();

        // ---- groups.csv ----
        List<String[]> groupRows = readRows(GROUPS_FILE, 3);

        for (int i = 0; i < groupRows.size(); i++) {
            String[] row = groupRows.get(i);
            try {
                Group group = new Group(row[0], row[1]);

                if (groupsById.containsKey(group.getGroupId())) {
                    throw new IllegalArgumentException(
                            "duplicate group ID " + group.getGroupId());
                }

                for (User member : lookUpUsers(row[2], usersById)) {
                    group.addMember(member);
                }

                groupsById.put(group.getGroupId(), group);
                groups.add(group);

            } catch (IllegalArgumentException e) {
                warnBadRow(GROUPS_FILE, row, e.getMessage());
            }
        }

        // ---- expenses.csv ----
        List<String[]> expenseRows = readRows(EXPENSES_FILE, 9);

        for (int i = 0; i < expenseRows.size(); i++) {
            String[] row = expenseRows.get(i);
            try {
                String expenseId = row[0];
                Group group = groupsById.get(row[1]);
                String splitType = row[2];
                BigDecimal amount = parseMoney(row[3]);
                User payer = lookUpUser(row[4], usersById);
                List<User> participants = lookUpUsers(row[5], usersById);
                String category = row[6];
                String description = row[7];
                Map<User, BigDecimal> splitDetails =
                        parseSplitDetails(row[8], usersById);

                if (group == null) {
                    throw new IllegalArgumentException("unknown group ID " + row[1]);
                }

                // The Factory decides which Expense subclass to build.
                // Its constructors re-check everything (totals, percentages...),
                // so a tampered file cannot sneak in an invalid expense.
                Expense expense = expenseFactory.createExpense(
                        splitType, expenseId, amount, payer, participants,
                        category, description, splitDetails);

                // addExpense also checks that payer and participants are members.
                group.addExpense(expense);

            } catch (IllegalArgumentException e) {
                warnBadRow(EXPENSES_FILE, row, e.getMessage());
            }
        }

        if (loadHadProblems) {
            System.out.println("Note: the data above was skipped. Your original "
                    + "files will be backed up before the next save.");
        }

        return groups;
    }

    // =====================================================================
    // READING AND WRITING FILES
    // =====================================================================

    private void writeLines(String fileName, List<String> lines) throws IOException {
        Files.write(dataFolder.resolve(fileName), lines, StandardCharsets.UTF_8);
    }

    /**
     * Reads a CSV file and returns its data rows (header removed),
     * each already split into columns.
     *
     * Never throws: a missing file gives an empty list, an unreadable file
     * gives an empty list plus a warning, and a row with the wrong number of
     * columns is skipped with a warning.
     */
    private List<String[]> readRows(String fileName, int expectedColumns) {
        List<String[]> rows = new ArrayList<>();
        Path file = dataFolder.resolve(fileName);

        if (!Files.exists(file)) {
            return rows; // First run: nothing saved yet. That is normal.
        }

        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            loadHadProblems = true;
            System.out.println("Warning: could not read " + fileName
                    + " (" + e.getMessage() + "). Starting without that data.");
            return rows;
        }

        // Line 0 is the header, so data starts at line 1.
        for (int i = 1; i < lines.size(); i++) {
            String line = lines.get(i);

            if (line.trim().isEmpty()) {
                continue; // ignore blank lines
            }

            try {
                List<String> columns = parseCsvLine(line);

                if (columns.size() != expectedColumns) {
                    throw new IllegalArgumentException("expected " + expectedColumns
                            + " columns but found " + columns.size());
                }

                rows.add(columns.toArray(new String[0]));

            } catch (IllegalArgumentException e) {
                loadHadProblems = true;
                // i is the index in the file, and people count lines from 1.
                System.out.println("Warning: skipped line " + (i + 1) + " of "
                        + fileName + ": " + e.getMessage());
            }
        }

        return rows;
    }

    /** row[0] is always the ID, which tells the user which record was skipped. */
    private void warnBadRow(String fileName, String[] row, String reason) {
        loadHadProblems = true;
        System.out.println("Warning: skipped \"" + row[0] + "\" in "
                + fileName + ": " + reason);
    }

    // =====================================================================
    // CSV FORMAT HELPERS
    // =====================================================================

    /**
     * Joins values into one CSV line, adding quotes where needed.
     * The "String..." means you can pass any number of strings.
     */
    private String toCsvLine(String... values) {
        StringBuilder line = new StringBuilder();

        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                line.append(',');
            }
            line.append(escapeCsv(values[i]));
        }

        return line.toString();
    }

    /**
     * A value that contains a comma or a quote must be wrapped in quotes,
     * and any quote inside it is doubled.  Example:
     *   Pizza, "large"   becomes   "Pizza, ""large"""
     * Line breaks are replaced with spaces so each record stays on one line.
     */
    private String escapeCsv(String value) {
        String clean = value.replace("\r", " ").replace("\n", " ");

        if (clean.contains(",") || clean.contains("\"")) {
            return "\"" + clean.replace("\"", "\"\"") + "\"";
        }

        return clean;
    }

    /**
     * Splits one CSV line into its columns, undoing escapeCsv.
     * Walks through the line one character at a time and remembers
     * whether it is currently inside quotes.
     */
    private List<String> parseCsvLine(String line) {
        List<String> columns = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean insideQuotes = false;

        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);

            if (insideQuotes) {
                if (c == '"') {
                    boolean nextIsQuote = i + 1 < line.length()
                            && line.charAt(i + 1) == '"';
                    if (nextIsQuote) {
                        current.append('"'); // "" means one real quote
                        i++;
                    } else {
                        insideQuotes = false; // closing quote
                    }
                } else {
                    current.append(c);
                }
            } else {
                if (c == '"') {
                    insideQuotes = true; // opening quote
                } else if (c == ',') {
                    columns.add(current.toString()); // end of a column
                    current.setLength(0);
                } else {
                    current.append(c);
                }
            }
        }

        if (insideQuotes) {
            throw new IllegalArgumentException("a quote was never closed");
        }

        columns.add(current.toString()); // the last column
        return columns;
    }

    // =====================================================================
    // HELPERS FOR LISTS INSIDE ONE COLUMN
    // =====================================================================

    /** [User u1, User u2]  ->  "u1;u2" */
    private String joinUserIds(List<User> users) {
        List<String> ids = new ArrayList<>();
        for (User user : users) {
            ids.add(user.getUserId());
        }
        return String.join(LIST_SEPARATOR, ids);
    }

    /** {u1: 60, u2: 40}  ->  "u1=60;u2=40"  (empty map -> "") */
    private String joinSplitDetails(Map<User, BigDecimal> details) {
        List<String> pairs = new ArrayList<>();
        for (Map.Entry<User, BigDecimal> entry : details.entrySet()) {
            pairs.add(entry.getKey().getUserId() + PAIR_SEPARATOR
                    + entry.getValue().toPlainString());
        }
        return String.join(LIST_SEPARATOR, pairs);
    }

    /** "u1;u2"  ->  [User u1, User u2]   ("" -> empty list) */
    private List<User> lookUpUsers(String idList, Map<String, User> usersById) {
        List<User> result = new ArrayList<>();
        if (idList.trim().isEmpty()) {
            return result;
        }
        for (String id : idList.split(LIST_SEPARATOR)) {
            result.add(lookUpUser(id, usersById));
        }
        return result;
    }

    private User lookUpUser(String id, Map<String, User> usersById) {
        User user = usersById.get(id.trim());
        if (user == null) {
            throw new IllegalArgumentException("unknown user ID " + id.trim());
        }
        return user;
    }

    /** "u1=60;u2=40"  ->  {u1: 60, u2: 40}   ("" -> empty map) */
    private Map<User, BigDecimal> parseSplitDetails(String text,
                                                    Map<String, User> usersById) {
        Map<User, BigDecimal> details = new LinkedHashMap<>();
        if (text.trim().isEmpty()) {
            return details;
        }
        for (String pair : text.split(LIST_SEPARATOR)) {
            String[] parts = pair.split(PAIR_SEPARATOR);
            if (parts.length != 2) {
                throw new IllegalArgumentException("bad split detail \"" + pair + "\"");
            }
            details.put(lookUpUser(parts[0], usersById), parseMoney(parts[1]));
        }
        return details;
    }

    /**
     * Turns text into a BigDecimal. new BigDecimal("abc") throws
     * NumberFormatException, which is a kind of IllegalArgumentException,
     * so the catch blocks above handle it. We just give a clearer message.
     */
    private BigDecimal parseMoney(String text) {
        try {
            return new BigDecimal(text.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("\"" + text + "\" is not a number");
        }
    }
}
