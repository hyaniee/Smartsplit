import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds the reports from the proposal: expense history filtered by
 * category, a spending and balance summary, and exporting it as a text file.
 *
 *   Seq 7: filterByCategory(expenses, category)
 *   Seq 8: generateSummary(group)  and  exportTextReport(summaryReport, fileName)
 *
 * Categories are compared without caring about upper/lower case,
 * so "Food" and "food" are the same category.
 */
public class ReportGenerator {

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String LINE = "==================================================";
    private static final String FILE_NAME_PATTERN = "[A-Za-z0-9_-]+";
    private static final String TEXT_EXTENSION = ".txt";

    private final Path reportFolder;

    public ReportGenerator(String reportFolderName) {
        if (reportFolderName == null || reportFolderName.trim().isEmpty()) {
            throw new IllegalArgumentException("Report folder name cannot be empty.");
        }
        this.reportFolder = Paths.get(reportFolderName.trim());
    }

    // =====================================================================
    // SEQ 7: FILTER BY CATEGORY
    // =====================================================================

    /** Returns only the expenses in the given category (case does not matter). */
    public List<Expense> filterByCategory(List<Expense> expenses, String category) {
        if (expenses == null) {
            throw new IllegalArgumentException("Expenses cannot be null.");
        }
        if (category == null || category.trim().isEmpty()) {
            throw new IllegalArgumentException("Category cannot be empty.");
        }

        String wanted = categoryKey(category);
        List<Expense> result = new ArrayList<>();

        for (Expense expense : expenses) {
            if (categoryKey(expense.getCategory()).equals(wanted)) {
                result.add(expense);
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** The different categories used, in the order they first appear. */
    public List<String> getCategories(List<Expense> expenses) {
        Map<String, String> categories = new LinkedHashMap<>();
        for (Expense expense : expenses) {
            // Keep the first spelling we see, e.g. "Food" even if "food" comes later.
            categories.putIfAbsent(categoryKey(expense.getCategory()), expense.getCategory());
        }
        return new ArrayList<>(categories.values());
    }

    // =====================================================================
    // SEQ 8: SUMMARY REPORT
    // =====================================================================

    /**
     * Builds the summary report for one group as text:
     * totals, spending by category, spending by person, and net balances.
     */
    public String generateSummary(Group group) {
        if (group == null) {
            throw new IllegalArgumentException("Group cannot be null.");
        }

        List<Expense> expenses = group.getExpenses();
        Map<User, BigDecimal> netBalances = group.calculateNetBalances();
        List<User> members = group.getMembers();

        StringBuilder report = new StringBuilder();
        report.append(LINE).append('\n');
        report.append("SmartSplit Summary Report\n");
        report.append("Group: ").append(group.getGroupName())
                .append(" (").append(group.getGroupId()).append(")\n");
        report.append("Generated: ").append(LocalDateTime.now().format(TIME_FORMAT)).append('\n');
        report.append(LINE).append('\n');

        report.append("Members: ").append(members.size())
                .append("   Expenses: ").append(expenses.size())
                .append("   Total spending: ").append(formatMoney(totalSpending(expenses)))
                .append("\n\n");

        if (expenses.isEmpty()) {
            report.append("No expenses have been recorded yet.\n\n");
        } else {
            appendSpendingByCategory(report, expenses);
            appendSpendingByPerson(report, members, expenses, netBalances);
        }

        appendBalances(report, netBalances);
        report.append(LINE).append('\n');
        return report.toString();
    }

    private void appendSpendingByCategory(StringBuilder report, List<Expense> expenses) {
        // category key -> total, and category key -> number of expenses
        Map<String, BigDecimal> totals = new LinkedHashMap<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Expense expense : expenses) {
            String key = categoryKey(expense.getCategory());
            totals.put(key, totals.getOrDefault(key, BigDecimal.ZERO).add(expense.getAmount()));
            counts.put(key, counts.getOrDefault(key, 0) + 1);
        }

        List<String> names = getCategories(expenses);
        int width = Math.max("Category".length(), longest(names));

        report.append("Spending by category\n");
        for (String name : names) {
            String key = categoryKey(name);
            int count = counts.get(key);
            report.append("  ").append(padRight(name, width)).append("  ")
                    .append(padLeft(formatMoney(totals.get(key)), 12))
                    .append("  (").append(count).append(count == 1 ? " expense" : " expenses")
                    .append(")\n");
        }
        report.append('\n');
    }

    /**
     * Paid  = total of the expenses this person paid for.
     * Share = this person's part of every expense they took part in.
     * Net   = Paid - Share (the same as Group.calculateNetBalances()).
     */
    private void appendSpendingByPerson(StringBuilder report, List<User> members,
                                        List<Expense> expenses,
                                        Map<User, BigDecimal> netBalances) {
        Map<User, BigDecimal> paid = new LinkedHashMap<>();
        Map<User, BigDecimal> share = new LinkedHashMap<>();
        for (User member : members) {
            paid.put(member, BigDecimal.ZERO);
            share.put(member, BigDecimal.ZERO);
        }

        for (Expense expense : expenses) {
            User payer = expense.getPayer();
            paid.put(payer, paid.getOrDefault(payer, BigDecimal.ZERO).add(expense.getAmount()));

            for (Map.Entry<User, BigDecimal> entry : expense.calculateShares().entrySet()) {
                User participant = entry.getKey();
                share.put(participant,
                        share.getOrDefault(participant, BigDecimal.ZERO).add(entry.getValue()));
            }
        }

        int width = Math.max("Name".length(), longestName(members));

        report.append("Spending by person\n");
        report.append("  ").append(padRight("Name", width))
                .append("  ").append(padLeft("Paid", 12))
                .append("  ").append(padLeft("Share", 12))
                .append("  ").append(padLeft("Net", 12)).append('\n');

        for (User member : members) {
            BigDecimal net = netBalances.getOrDefault(member, BigDecimal.ZERO);
            report.append("  ").append(padRight(member.getName(), width))
                    .append("  ").append(padLeft(formatMoney(paid.get(member)), 12))
                    .append("  ").append(padLeft(formatMoney(share.get(member)), 12))
                    .append("  ").append(padLeft(formatSignedMoney(net), 12)).append('\n');
        }
        report.append('\n');
    }

    private void appendBalances(StringBuilder report, Map<User, BigDecimal> netBalances) {
        report.append("Balances\n");
        if (netBalances.isEmpty()) {
            report.append("  (no members yet)\n");
        }
        for (Map.Entry<User, BigDecimal> entry : netBalances.entrySet()) {
            BigDecimal balance = entry.getValue();
            report.append("  ").append(entry.getKey().getName()).append(' ');
            if (balance.signum() > 0) {
                report.append("is owed ").append(formatMoney(balance));
            } else if (balance.signum() < 0) {
                report.append("owes ").append(formatMoney(balance.negate()));
            } else {
                report.append("is settled up");
            }
            report.append('\n');
        }
    }

    // =====================================================================
    // SEQ 8: EXPORT TEXT REPORT
    // =====================================================================

    /**
     * Writes the report to reports/<fileName>.txt and returns where it went.
     * Replaces the file if it already exists (the CLI asks first).
     */
    public Path exportTextReport(String summaryReport, String fileName) throws IOException {
        if (summaryReport == null) {
            throw new IllegalArgumentException("Report cannot be null.");
        }
        Path file = getReportPath(fileName);
        Files.createDirectories(reportFolder);
        Files.write(file, summaryReport.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    /**
     * Where a report with this name would be saved. ".txt" is added if missing.
     * Only letters, numbers, '_' and '-' are allowed, so the name cannot point
     * outside the reports folder (for example "../users").
     */
    public Path getReportPath(String fileName) {
        if (fileName == null || fileName.trim().isEmpty()) {
            throw new IllegalArgumentException("File name cannot be empty.");
        }
        String name = fileName.trim();
        if (name.toLowerCase(Locale.ROOT).endsWith(TEXT_EXTENSION)) {
            name = name.substring(0, name.length() - TEXT_EXTENSION.length());
        }
        if (!name.matches(FILE_NAME_PATTERN)) {
            throw new IllegalArgumentException(
                    "File name can only contain letters, numbers, '_' and '-'.");
        }
        return reportFolder.resolve(name + TEXT_EXTENSION);
    }

    // =====================================================================
    // HELPERS
    // =====================================================================

    private static String categoryKey(String category) {
        return category.trim().toLowerCase(Locale.ROOT);
    }

    private static BigDecimal totalSpending(List<Expense> expenses) {
        BigDecimal total = BigDecimal.ZERO;
        for (Expense expense : expenses) {
            total = total.add(expense.getAmount());
        }
        return total;
    }

    /** 12.5 -> "$12.50" */
    public static String formatMoney(BigDecimal value) {
        return "$" + value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    /** 12.5 -> "+$12.50", -3 -> "-$3.00", 0 -> "$0.00" */
    private static String formatSignedMoney(BigDecimal value) {
        if (value.signum() > 0) {
            return "+" + formatMoney(value);
        } else if (value.signum() < 0) {
            return "-" + formatMoney(value.negate());
        }
        return formatMoney(value);
    }

    private static int longest(List<String> values) {
        int max = 0;
        for (String value : values) {
            max = Math.max(max, value.length());
        }
        return max;
    }

    private static int longestName(List<User> users) {
        int max = 0;
        for (User user : users) {
            max = Math.max(max, user.getName().length());
        }
        return max;
    }

    private static String padRight(String text, int width) {
        StringBuilder result = new StringBuilder(text);
        while (result.length() < width) {
            result.append(' ');
        }
        return result.toString();
    }

    private static String padLeft(String text, int width) {
        StringBuilder result = new StringBuilder();
        while (result.length() + text.length() < width) {
            result.append(' ');
        }
        return result.append(text).toString();
    }
}
