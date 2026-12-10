import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;
import javax.swing.event.AncestorEvent;
import javax.swing.event.AncestorListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

/**
 * The main SmartSplit window (graphical version of CLIController).
 *
 *   Left:   the list of groups and the list of people.
 *   Right:  the selected group, with three tabs:
 *             Expenses              (history + filter by category)
 *             Balances & settle up  (net balances + suggested payments)
 *             Summary report        (the ReportGenerator report + export)
 *   Top:    New user, New group, Load demo data.
 *
 * Like CLIController, it does no maths itself: it uses Group, ExpenseFactory,
 * DebtSimplificationStrategy, ReportGenerator, InputValidator and FileManager,
 * and it saves after every change.
 */
@SuppressWarnings("serial") // Swing classes are Serializable; we never serialize them.
public class SmartSplitGUI extends JFrame {

    private static final String EMPTY_CARD = "empty";
    private static final String GROUP_CARD = "group";
    private static final String ALL_CATEGORIES = "All categories";
    private static final int AMOUNT_COLUMN = 6;

    private final FileManager fm;
    private final InputValidator iv = new InputValidator();
    private final ExpenseFactory factory = new ExpenseFactory();
    private final ReportGenerator rg = new ReportGenerator("reports");

    // Everything is kept in memory while the program runs, as in CLIController.
    private final List<User> users;
    private final List<Group> groups;

    // ---- left side ----
    private final DefaultListModel<Group> groupModel = new DefaultListModel<>();
    private final JList<Group> groupList = new JList<>(groupModel);
    private final DefaultListModel<User> userModel = new DefaultListModel<>();
    private final JList<User> userList = new JList<>(userModel);
    private final JLabel groupCountLabel = UiStyle.label("0", Font.BOLD, 11f, UiStyle.MUTED);
    private final JLabel userCountLabel = UiStyle.label("0", Font.BOLD, 11f, UiStyle.MUTED);
    private boolean refreshing = false;

    // ---- right side ----
    private final CardLayout cards = new CardLayout();
    private final JPanel content = new JPanel(cards);
    private final JLabel groupTitle = UiStyle.label("", Font.BOLD, 22f, UiStyle.TEXT);
    private final JLabel groupSubtitle = UiStyle.label("", Font.PLAIN, 12f, UiStyle.MUTED);
    private final JLabel totalStat = UiStyle.label("", Font.BOLD, 20f, UiStyle.TEXT);
    private final JLabel expenseStat = UiStyle.label("", Font.BOLD, 20f, UiStyle.TEXT);
    private final JLabel memberStat = UiStyle.label("", Font.BOLD, 20f, UiStyle.TEXT);
    private final JTabbedPane tabs = new JTabbedPane();
    private Group shownGroup;

    // Expenses tab
    private final DefaultTableModel expenseModel = new DefaultTableModel(
            new Object[] {"ID", "Description", "Category", "Paid by", "Split",
                    "Shared by", "Amount"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable expenseTable = new JTable(expenseModel);
    private final JComboBox<String> categoryFilter = new JComboBox<>();
    private final JLabel expenseDetail = UiStyle.label(" ", Font.PLAIN, 12f, UiStyle.MUTED);
    private final List<Expense> shownExpenses = new ArrayList<>();
    private boolean updatingFilter = false;

    // Balances tab
    private final JPanel balanceRows = verticalList();
    private final JPanel paymentRows = verticalList();

    // Report tab
    private final JTextArea reportArea = new JTextArea();

    public SmartSplitGUI(FileManager fileManager) {
        super("SmartSplit");
        if (fileManager == null) {
            throw new IllegalArgumentException("FileManager is required.");
        }
        this.fm = fileManager;

        // Load saved data when the program starts.
        this.users = new ArrayList<>(fm.loadUsers());
        this.groups = new ArrayList<>(fm.loadGroups(users));

        buildUi();
        refreshAll();

        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(1000, 640));
        setSize(1180, 740);
        setLocationRelativeTo(null);
    }

    /** Call after the window is shown: explains skipped data, if any. */
    public void warnAboutLoadProblems() {
        if (fm.hadLoadProblems()) {
            JOptionPane.showMessageDialog(this,
                    "Some saved data could not be loaded and was skipped.\n"
                            + "Your original files will be backed up in the data folder\n"
                            + "before anything is saved.",
                    "Some data was skipped", JOptionPane.WARNING_MESSAGE);
        }
    }

    // =====================================================================
    // BUILDING THE WINDOW
    // =====================================================================

    private void buildUi() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(UiStyle.BACKGROUND);
        root.add(buildHeader(), BorderLayout.NORTH);
        root.add(buildSidebar(), BorderLayout.WEST);

        content.setOpaque(false);
        content.add(buildEmptyView(), EMPTY_CARD);
        content.add(buildGroupView(), GROUP_CARD);
        root.add(content, BorderLayout.CENTER);

        setContentPane(root);
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(UiStyle.SURFACE);
        header.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 0, 1, 0, UiStyle.BORDER),
                new EmptyBorder(12, 20, 12, 20)));

        JPanel titles = new JPanel();
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        titles.setOpaque(false);
        titles.add(UiStyle.label("SmartSplit", Font.BOLD, 22f, UiStyle.ACCENT));
        titles.add(UiStyle.label("Track shared expenses and settle up fairly",
                Font.PLAIN, 12f, UiStyle.MUTED));

        JButton demoButton = UiStyle.secondaryButton("Load demo data");
        JButton userButton = UiStyle.secondaryButton("New user");
        JButton groupButton = UiStyle.primaryButton("New group");
        demoButton.addActionListener(e -> loadDemoData());
        userButton.addActionListener(e -> createUser());
        groupButton.addActionListener(e -> createGroup());

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(demoButton);
        actions.add(userButton);
        actions.add(groupButton);

        header.add(titles, BorderLayout.WEST);
        header.add(actions, BorderLayout.EAST);
        return header;
    }

    private JPanel buildSidebar() {
        JPanel side = new JPanel(new BorderLayout());
        side.setBackground(UiStyle.SURFACE);
        side.setPreferredSize(new Dimension(250, 0));
        side.setBorder(new MatteBorder(0, 0, 0, 1, UiStyle.BORDER));

        configureList(groupList, new GroupRenderer());
        configureList(userList, new UserRenderer());
        groupList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !refreshing) {
                showGroup(groupList.getSelectedValue());
            }
        });

        JPanel peopleSection = listSection("People", userCountLabel, userList);
        peopleSection.setBorder(new MatteBorder(1, 0, 0, 0, UiStyle.BORDER));
        peopleSection.setPreferredSize(new Dimension(250, 250));

        side.add(listSection("Groups", groupCountLabel, groupList), BorderLayout.CENTER);
        side.add(peopleSection, BorderLayout.SOUTH);
        return side;
    }

    private JPanel listSection(String title, JLabel countLabel, JList<?> list) {
        JPanel heading = new JPanel(new BorderLayout());
        heading.setOpaque(false);
        heading.setBorder(new EmptyBorder(14, 16, 6, 16));
        heading.add(UiStyle.sectionTitle(title), BorderLayout.WEST);
        heading.add(countLabel, BorderLayout.EAST);

        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(BorderFactory.createEmptyBorder());

        JPanel section = new JPanel(new BorderLayout());
        section.setOpaque(false);
        section.add(heading, BorderLayout.NORTH);
        section.add(scroll, BorderLayout.CENTER);
        return section;
    }

    private static <T> void configureList(JList<T> list, ListCellRenderer<T> renderer) {
        list.setCellRenderer(renderer);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setBackground(UiStyle.SURFACE);
        list.setBorder(new EmptyBorder(0, 6, 6, 6));
    }

    /** Shown when there are no groups yet. */
    private JPanel buildEmptyView() {
        JPanel box = UiStyle.card(null);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setBorder(new EmptyBorder(28, 36, 28, 36));

        JLabel title = UiStyle.label("Welcome to SmartSplit", Font.BOLD, 20f, UiStyle.TEXT);
        JLabel line1 = UiStyle.label("Create a group of people who share costs,",
                Font.PLAIN, 13f, UiStyle.MUTED);
        JLabel line2 = UiStyle.label("or load the demo data to try it out.",
                Font.PLAIN, 13f, UiStyle.MUTED);

        JButton demoButton = UiStyle.secondaryButton("Load demo data");
        JButton groupButton = UiStyle.primaryButton("New group");
        demoButton.addActionListener(e -> loadDemoData());
        groupButton.addActionListener(e -> createGroup());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
        buttons.setOpaque(false);
        buttons.add(demoButton);
        buttons.add(groupButton);

        for (JComponent c : new JComponent[] {title, line1, line2, buttons}) {
            c.setAlignmentX(Component.CENTER_ALIGNMENT);
        }
        box.add(title);
        box.add(Box.createVerticalStrut(8));
        box.add(line1);
        box.add(line2);
        box.add(Box.createVerticalStrut(18));
        box.add(buttons);

        JPanel outer = new JPanel(new GridBagLayout());
        outer.setBackground(UiStyle.BACKGROUND);
        outer.add(box);
        return outer;
    }

    /** Shown when a group is selected. */
    private JPanel buildGroupView() {
        JButton memberButton = UiStyle.secondaryButton("Add members");
        JButton expenseButton = UiStyle.primaryButton("+ Add expense");
        memberButton.addActionListener(e -> addMembers(shownGroup));
        expenseButton.addActionListener(e -> addExpense(shownGroup));

        JPanel titles = new JPanel();
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        titles.setOpaque(false);
        titles.add(groupTitle);
        titles.add(Box.createVerticalStrut(2));
        titles.add(groupSubtitle);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(memberButton);
        actions.add(expenseButton);

        JPanel titleRow = new JPanel(new BorderLayout());
        titleRow.setOpaque(false);
        titleRow.add(titles, BorderLayout.CENTER);
        titleRow.add(actions, BorderLayout.EAST);

        JPanel stats = new JPanel(new GridLayout(1, 3, 12, 0));
        stats.setOpaque(false);
        stats.add(statCard("Total spent", totalStat));
        stats.add(statCard("Expenses", expenseStat));
        stats.add(statCard("Members", memberStat));

        JPanel north = new JPanel(new BorderLayout(0, 14));
        north.setOpaque(false);
        north.add(titleRow, BorderLayout.NORTH);
        north.add(stats, BorderLayout.CENTER);

        tabs.addTab("Expenses", buildExpensesTab());
        tabs.addTab("Balances & settle up", buildBalancesTab());
        tabs.addTab("Summary report", buildReportTab());

        JPanel view = new JPanel(new BorderLayout(0, 14));
        view.setBackground(UiStyle.BACKGROUND);
        view.setBorder(new EmptyBorder(18, 20, 18, 20));
        view.add(north, BorderLayout.NORTH);
        view.add(tabs, BorderLayout.CENTER);
        return view;
    }

    private JPanel statCard(String title, JLabel value) {
        JPanel card = UiStyle.card(new BorderLayout(0, 4));
        card.add(UiStyle.label(title, Font.PLAIN, 12f, UiStyle.MUTED), BorderLayout.NORTH);
        card.add(value, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildExpensesTab() {
        JPanel filterRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        filterRow.setOpaque(false);
        filterRow.add(UiStyle.label("Category:", Font.PLAIN, 13f, UiStyle.TEXT));
        filterRow.add(categoryFilter);
        categoryFilter.addActionListener(e -> {
            if (!updatingFilter && shownGroup != null) {
                fillExpenseTable(shownGroup);
            }
        });

        expenseTable.setRowHeight(28);
        expenseTable.setShowGrid(false);
        expenseTable.setIntercellSpacing(new Dimension(0, 0));
        expenseTable.setFillsViewportHeight(true);
        expenseTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        expenseTable.setSelectionBackground(UiStyle.ACCENT_SOFT);
        expenseTable.setSelectionForeground(UiStyle.TEXT);
        expenseTable.getTableHeader().setReorderingAllowed(false);
        expenseTable.setDefaultRenderer(Object.class, new ExpenseCellRenderer());
        UiStyle.styleTable(expenseTable);
        int[] widths = {45, 200, 110, 120, 105, 215, 95};
        for (int i = 0; i < widths.length; i++) {
            expenseTable.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
        expenseTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                showExpenseDetail();
            }
        });

        JPanel scroll = UiStyle.roundedScroll(expenseTable, UiStyle.SURFACE);

        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBackground(UiStyle.SURFACE);
        panel.setBorder(new EmptyBorder(12, 12, 12, 12));
        panel.add(filterRow, BorderLayout.NORTH);
        panel.add(scroll, BorderLayout.CENTER);
        panel.add(expenseDetail, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildBalancesTab() {
        JPanel balances = UiStyle.card(new BorderLayout(0, 8));
        balances.add(UiStyle.sectionTitle("Net balances"), BorderLayout.NORTH);
        balances.add(scrollTop(balanceRows), BorderLayout.CENTER);
        balances.add(UiStyle.label("<html>Positive = is owed money. Negative = owes money.</html>",
                Font.PLAIN, 11f, UiStyle.MUTED), BorderLayout.SOUTH);

        JPanel payments = UiStyle.card(new BorderLayout(0, 8));
        payments.add(UiStyle.sectionTitle("Suggested payments to settle up"), BorderLayout.NORTH);
        payments.add(scrollTop(paymentRows), BorderLayout.CENTER);
        payments.add(UiStyle.label("<html>These payments settle every balance. The greedy method "
                        + "keeps the number of payments low, but it is not guaranteed to "
                        + "find the smallest possible number.</html>",
                Font.PLAIN, 11f, UiStyle.MUTED), BorderLayout.SOUTH);

        JPanel panel = new JPanel(new GridLayout(1, 2, 14, 0));
        panel.setBackground(UiStyle.SURFACE);
        panel.setBorder(new EmptyBorder(12, 12, 12, 12));
        panel.add(balances);
        panel.add(payments);
        return panel;
    }

    private JPanel buildReportTab() {
        reportArea.setEditable(false);
        reportArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        reportArea.setMargin(new Insets(12, 14, 12, 14));
        reportArea.setBackground(UiStyle.STRIPE);
        reportArea.setForeground(UiStyle.TEXT);

        JPanel scroll = UiStyle.roundedScroll(reportArea, UiStyle.STRIPE);

        JButton exportButton = UiStyle.primaryButton("Export to text file...");
        exportButton.addActionListener(e -> exportReport(shownGroup));

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setOpaque(false);
        bottom.add(UiStyle.label("Reports are saved as .txt files in the \"reports\" folder.",
                Font.PLAIN, 12f, UiStyle.MUTED), BorderLayout.WEST);
        bottom.add(exportButton, BorderLayout.EAST);

        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBackground(UiStyle.SURFACE);
        panel.setBorder(new EmptyBorder(12, 12, 12, 12));
        panel.add(scroll, BorderLayout.CENTER);
        panel.add(bottom, BorderLayout.SOUTH);
        return panel;
    }

    private static JPanel verticalList() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);
        return panel;
    }

    /** Puts rows at the top of a scrollable area instead of stretching them. */
    private static JScrollPane scrollTop(JPanel rows) {
        JPanel holder = new JPanel(new BorderLayout());
        holder.setOpaque(false);
        holder.add(rows, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(holder);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        return scroll;
    }

    // =====================================================================
    // SHOWING DATA
    // =====================================================================

    /** Rebuilds both lists and the selected group's view after any change. */
    private void refreshAll() {
        Group selected = groupList.getSelectedValue();

        refreshing = true;
        groupModel.clear();
        for (Group group : groups) {
            groupModel.addElement(group);
        }
        userModel.clear();
        for (User user : users) {
            userModel.addElement(user);
        }
        groupCountLabel.setText(String.valueOf(groups.size()));
        userCountLabel.setText(String.valueOf(users.size()));

        if (selected != null && groups.contains(selected)) {
            groupList.setSelectedValue(selected, true);
        } else if (!groups.isEmpty()) {
            groupList.setSelectedIndex(0);
        }
        refreshing = false;

        showGroup(groupList.getSelectedValue());
    }

    private void showGroup(Group group) {
        if (group == null) {
            shownGroup = null;
            cards.show(content, EMPTY_CARD);
            return;
        }
        boolean newGroup = group != shownGroup;
        shownGroup = group;
        cards.show(content, GROUP_CARD);

        List<User> members = group.getMembers();
        List<Expense> expenses = group.getExpenses();

        groupTitle.setText(group.getGroupName());
        groupSubtitle.setText("Group ID: " + group.getGroupId() + "     "
                + (members.isEmpty() ? "No members yet. Click \"Add members\"."
                : "Members: " + names(members)));
        totalStat.setText(UiStyle.money(totalOf(expenses)));
        expenseStat.setText(String.valueOf(expenses.size()));
        memberStat.setText(String.valueOf(members.size()));

        refillCategoryFilter(group, newGroup);
        fillExpenseTable(group);
        fillBalances(group);
        reportArea.setText(rg.generateSummary(group));
        reportArea.setCaretPosition(0);
    }

    private void refillCategoryFilter(Group group, boolean resetSelection) {
        updatingFilter = true;
        Object previous = categoryFilter.getSelectedItem();
        categoryFilter.removeAllItems();
        categoryFilter.addItem(ALL_CATEGORIES);
        for (String category : rg.getCategories(group.getExpenses())) {
            categoryFilter.addItem(category);
        }
        if (!resetSelection && previous != null) {
            categoryFilter.setSelectedItem(previous); // ignored if it no longer exists
        }
        updatingFilter = false;
    }

    private void fillExpenseTable(Group group) {
        expenseModel.setRowCount(0);
        shownExpenses.clear();

        List<Expense> expenses = group.getExpenses();
        Object category = categoryFilter.getSelectedItem();
        if (category != null && !ALL_CATEGORIES.equals(category)) {
            expenses = rg.filterByCategory(expenses, category.toString());
        }

        for (Expense expense : expenses) {
            shownExpenses.add(expense);
            expenseModel.addRow(new Object[] {
                    expense.getExpenseId(),
                    expense.getDescription(),
                    expense.getCategory(),
                    expense.getPayer().getName(),
                    splitName(expense),
                    sharedBy(group, expense),
                    UiStyle.money(expense.getAmount())
            });
        }

        if (group.getExpenses().isEmpty()) {
            expenseDetail.setText("No expenses yet. Click \"+ Add expense\" to record the first one.");
        } else if (expenses.isEmpty()) {
            expenseDetail.setText("No expenses in this category.");
        } else {
            expenseDetail.setText("Click an expense to see exactly how it was split.");
        }
    }

    private void showExpenseDetail() {
        int row = expenseTable.getSelectedRow();
        if (row < 0 || row >= shownExpenses.size()) {
            return;
        }
        Expense expense = shownExpenses.get(row);
        Map<User, BigDecimal> details = expense.getSplitDetails();

        List<String> parts = new ArrayList<>();
        for (Map.Entry<User, BigDecimal> share : expense.calculateShares().entrySet()) {
            String text = share.getKey().getName() + " " + UiStyle.money(share.getValue());
            if (expense.getSplitType().equals("PERCENTAGE")) {
                text += " (" + details.get(share.getKey()).stripTrailingZeros().toPlainString() + "%)";
            }
            parts.add(text);
        }
        expenseDetail.setText("<html><b>" + escapeHtml(expense.getDescription()) + "</b> split: "
                + escapeHtml(String.join("   ·   ", parts)) + "</html>");
    }

    private void fillBalances(Group group) {
        balanceRows.removeAll();
        paymentRows.removeAll();

        Map<User, BigDecimal> balances = group.calculateNetBalances();
        if (balances.isEmpty()) {
            balanceRows.add(mutedRow("No members yet."));
        }
        for (Map.Entry<User, BigDecimal> entry : balances.entrySet()) {
            balanceRows.add(balanceRow(entry.getKey(), entry.getValue()));
        }

        // Strategy pattern: we only know the interface type here.
        DebtSimplificationStrategy strategy = createStrategy();
        List<DebtTransaction> payments = strategy.simplifyDebts(balances);
        if (payments.isEmpty()) {
            paymentRows.add(mutedRow(group.getExpenses().isEmpty()
                    ? "Nothing to settle yet." : "Everyone is settled up."));
        }
        for (DebtTransaction payment : payments) {
            paymentRows.add(paymentRow(payment));
        }

        balanceRows.revalidate();
        balanceRows.repaint();
        paymentRows.revalidate();
        paymentRows.repaint();
    }

    private DebtSimplificationStrategy createStrategy() {
        return new GreedyDebtSimplifier();
    }

    private JPanel balanceRow(User user, BigDecimal balance) {
        String status;
        JLabel amount;
        if (balance.signum() > 0) {
            status = "is owed";
            amount = UiStyle.label("+" + UiStyle.money(balance), Font.BOLD, 15f, UiStyle.POSITIVE);
        } else if (balance.signum() < 0) {
            status = "owes";
            amount = UiStyle.label("-" + UiStyle.money(balance.negate()), Font.BOLD, 15f,
                    UiStyle.NEGATIVE);
        } else {
            status = "is settled up";
            amount = UiStyle.label(UiStyle.money(balance), Font.BOLD, 15f, UiStyle.MUTED);
        }

        JPanel names = new JPanel(new BorderLayout(0, 1));
        names.setOpaque(false);
        names.add(UiStyle.label(user.getName(), Font.BOLD, 13f, UiStyle.TEXT), BorderLayout.NORTH);
        names.add(UiStyle.label(status, Font.PLAIN, 12f, UiStyle.MUTED), BorderLayout.CENTER);

        return row(names, amount);
    }

    private JPanel paymentRow(DebtTransaction payment) {
        JLabel who = UiStyle.label("<html><b>" + escapeHtml(payment.getFrom().getName())
                        + "</b> &nbsp;pays&nbsp; <b>" + escapeHtml(payment.getTo().getName())
                        + "</b></html>", Font.PLAIN, 13f, UiStyle.TEXT);
        JLabel amount = UiStyle.label(UiStyle.money(payment.getAmount()), Font.BOLD, 15f,
                UiStyle.ACCENT);
        return row(who, amount);
    }

    private static JPanel row(JComponent left, JComponent right) {
        JPanel row = new JPanel(new BorderLayout(10, 0));
        row.setOpaque(false);
        row.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 0, 1, 0, UiStyle.BORDER),
                new EmptyBorder(9, 2, 9, 2)));
        row.add(left, BorderLayout.CENTER);
        row.add(right, BorderLayout.EAST);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
        return row;
    }

    private static JPanel mutedRow(String text) {
        JPanel row = new JPanel(new BorderLayout());
        row.setOpaque(false);
        row.setBorder(new EmptyBorder(9, 2, 9, 2));
        row.add(UiStyle.label(text, Font.PLAIN, 13f, UiStyle.MUTED), BorderLayout.CENTER);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        return row;
    }

    // =====================================================================
    // ACTIONS (the same use cases as the CLI menu)
    // =====================================================================

    /** Seq 1: create a user. */
    private void createUser() {
        String[] values = {"", ""};
        while (true) {
            values = showForm("New user", "Add a person who shares costs.",
                    new String[] {"User ID (e.g. alice)", "Full name"}, values);
            if (values == null) {
                return; // cancelled
            }
            String id = values[0].trim();
            String name = values[1].trim();

            if (!iv.validateUserDetails(id, name)) {
                showError(iv.getErrorMessage());
            } else if (findUser(id) != null) {
                showError("A user with ID \"" + id + "\" already exists.");
            } else {
                users.add(new User(id, name));
                save();
                refreshAll();
                return;
            }
        }
    }

    /** Seq 2: create a group, then offer to add members straight away. */
    private void createGroup() {
        String[] values = {"", ""};
        while (true) {
            values = showForm("New group", "A group is a set of people who share costs.",
                    new String[] {"Group ID (e.g. apt)", "Group name"}, values);
            if (values == null) {
                return;
            }
            String id = values[0].trim();
            String name = values[1].trim();

            if (!iv.validateGroupDetails(id, name)) {
                showError(iv.getErrorMessage());
            } else if (findGroup(id) != null) {
                showError("A group with ID \"" + id + "\" already exists.");
            } else {
                Group group = new Group(id, name);
                groups.add(group);
                save();
                refreshAll();
                groupList.setSelectedValue(group, true);
                if (!users.isEmpty()) {
                    addMembers(group);
                }
                return;
            }
        }
    }

    /** Seq 3: add existing users to the group (several at once). */
    private void addMembers(Group group) {
        if (group == null) {
            return;
        }
        List<User> available = new ArrayList<>();
        for (User user : users) {
            if (!group.containsMember(user)) {
                available.add(user);
            }
        }
        if (available.isEmpty()) {
            showInfo("Add members", users.isEmpty()
                    ? "There are no users yet. Click \"New user\" first."
                    : "Everyone is already in this group. Click \"New user\" to add someone new.");
            return;
        }

        JPanel boxes = new JPanel(new GridLayout(0, 1, 0, 4));
        Map<User, JCheckBox> choices = new LinkedHashMap<>();
        for (User user : available) {
            JCheckBox box = new JCheckBox(user.getName() + "  (" + user.getUserId() + ")");
            choices.put(user, box);
            boxes.add(box);
        }
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.add(UiStyle.label("Who should join " + group.getGroupName() + "?",
                Font.PLAIN, 13f, UiStyle.TEXT), BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(boxes);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setPreferredSize(new Dimension(300, Math.min(240, 30 * available.size() + 10)));
        panel.add(scroll, BorderLayout.CENTER);

        int answer = JOptionPane.showConfirmDialog(this, panel, "Add members",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (answer != JOptionPane.OK_OPTION) {
            return;
        }

        int added = 0;
        for (Map.Entry<User, JCheckBox> choice : choices.entrySet()) {
            if (choice.getValue().isSelected()) {
                group.addMember(choice.getKey());
                added++;
            }
        }
        if (added > 0) {
            save();
            refreshAll();
        }
    }

    /** Seq 4: record an expense through ExpenseDialog. */
    private void addExpense(Group group) {
        if (group == null) {
            return;
        }
        if (group.getMembers().isEmpty()) {
            showInfo("Add expense", "This group has no members yet. Click \"Add members\" first.");
            return;
        }
        ExpenseDialog dialog = new ExpenseDialog(this, group, iv, factory, rg,
                generateExpenseId(group));
        dialog.setVisible(true); // waits here until the dialog is closed

        if (dialog.getCreatedExpense() != null) {
            save();
            refreshAll();
            tabs.setSelectedIndex(0);
        }
    }

    /** Seq 8: export the summary report to reports/<name>.txt */
    private void exportReport(Group group) {
        if (group == null) {
            return;
        }
        String fileName = group.getGroupId() + "-summary";
        while (true) {
            Object answer = JOptionPane.showInputDialog(this,
                    "File name (letters, numbers, '_' and '-'):", "Export report",
                    JOptionPane.PLAIN_MESSAGE, null, null, fileName);
            if (answer == null) {
                return;
            }
            fileName = answer.toString().trim();
            try {
                Path target = rg.getReportPath(fileName); // also checks the name
                if (Files.exists(target)) {
                    int replace = JOptionPane.showConfirmDialog(this,
                            target.getFileName() + " already exists. Replace it?",
                            "Replace report?", JOptionPane.YES_NO_OPTION);
                    if (replace != JOptionPane.YES_OPTION) {
                        continue;
                    }
                }
                Path saved = rg.exportTextReport(rg.generateSummary(group), fileName);
                showInfo("Report saved", "Report saved to:\n" + saved.toAbsolutePath());
                return;
            } catch (IllegalArgumentException e) {
                showError(e.getMessage());
            } catch (IOException e) {
                showError("Could not write the report: " + e.getMessage());
                return;
            }
        }
    }

    /** Use case "Load Demo Data". */
    private void loadDemoData() {
        try {
            DemoDataInitializer demo = new DemoDataInitializer();
            demo.addDemoData(users, groups); // adds nothing if any ID is taken
            save();
            refreshAll();
            groupList.setSelectedValue(demo.getDemoGroups().get(0), true);
            showInfo("Demo data loaded", "Added 4 users and 2 groups: \"Roommates\" and "
                    + "\"Spring Break Trip\".\nPick a group on the left to explore it.");
        } catch (IllegalStateException e) {
            showInfo("Demo data", e.getMessage());
        }
    }

    private void save() {
        try {
            fm.saveAll(users, groups);
        } catch (IOException e) {
            showError("Could not save your data: " + e.getMessage()
                    + "\nYour change is kept until you close SmartSplit, but is not saved to disk.");
        }
    }

    // =====================================================================
    // SMALL HELPERS
    // =====================================================================

    private User findUser(String userId) {
        for (User user : users) {
            if (user.getUserId().equals(userId.trim())) {
                return user;
            }
        }
        return null;
    }

    private Group findGroup(String groupId) {
        for (Group group : groups) {
            if (group.getGroupId().equals(groupId.trim())) {
                return group;
            }
        }
        return null;
    }

    /** e1, e2, ... the first one not used in this group (same rule as the CLI). */
    private static String generateExpenseId(Group group) {
        int number = group.getExpenses().size() + 1;
        while (true) {
            String id = "e" + number;
            boolean used = false;
            for (Expense expense : group.getExpenses()) {
                if (expense.getExpenseId().equals(id)) {
                    used = true;
                }
            }
            if (!used) {
                return id;
            }
            number++;
        }
    }

    private static BigDecimal totalOf(List<Expense> expenses) {
        BigDecimal total = BigDecimal.ZERO;
        for (Expense expense : expenses) {
            total = total.add(expense.getAmount());
        }
        return total;
    }

    private static String names(List<User> list) {
        List<String> names = new ArrayList<>();
        for (User user : list) {
            names.add(user.getName());
        }
        return String.join(", ", names);
    }

    private static String splitName(Expense expense) {
        switch (expense.getSplitType()) {
            case "EXACT": return "Exact";
            case "PERCENTAGE": return "Percentage";
            default: return "Equal";
        }
    }

    private static String sharedBy(Group group, Expense expense) {
        if (expense.getParticipants().size() == group.getMembers().size()) {
            return "Everyone";
        }
        return names(expense.getParticipants());
    }

    private static String escapeHtml(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** Shows a small form. Returns what was typed, or null if cancelled. */
    private String[] showForm(String title, String intro, String[] labels, String[] values) {
        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(0, 0, 10, 10);
        c.gridx = 0;
        c.gridy = 0;
        c.gridwidth = 2;
        panel.add(UiStyle.label(intro, Font.PLAIN, 12f, UiStyle.MUTED), c);
        c.gridwidth = 1;

        JTextField[] fields = new JTextField[labels.length];
        for (int i = 0; i < labels.length; i++) {
            fields[i] = new JTextField(values[i], 22);
            c.gridy = i + 1;
            c.gridx = 0;
            panel.add(UiStyle.label(labels[i], Font.PLAIN, 13f, UiStyle.TEXT), c);
            c.gridx = 1;
            panel.add(fields[i], c);
        }
        focusWhenShown(fields[0]);

        int answer = JOptionPane.showConfirmDialog(this, panel, title,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (answer != JOptionPane.OK_OPTION) {
            return null;
        }
        String[] result = new String[fields.length];
        for (int i = 0; i < fields.length; i++) {
            result[i] = fields[i].getText();
        }
        return result;
    }

    private static void focusWhenShown(JComponent field) {
        field.addAncestorListener(new AncestorListener() {
            @Override
            public void ancestorAdded(AncestorEvent event) {
                SwingUtilities.invokeLater(field::requestFocusInWindow);
            }

            @Override
            public void ancestorRemoved(AncestorEvent event) {
            }

            @Override
            public void ancestorMoved(AncestorEvent event) {
            }
        });
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Please check", JOptionPane.WARNING_MESSAGE);
    }

    private void showInfo(String title, String message) {
        JOptionPane.showMessageDialog(this, message, title, JOptionPane.INFORMATION_MESSAGE);
    }

    // =====================================================================
    // HOW LIST ROWS AND TABLE CELLS ARE DRAWN
    // =====================================================================

    private static final class GroupRenderer extends JPanel implements ListCellRenderer<Group> {
        private final JLabel name = UiStyle.label("", Font.BOLD, 13f, UiStyle.TEXT);
        private final JLabel meta = UiStyle.label("", Font.PLAIN, 11f, UiStyle.MUTED);

        GroupRenderer() {
            super(new BorderLayout(0, 2));
            setBorder(new EmptyBorder(8, 10, 8, 10));
            add(name, BorderLayout.NORTH);
            add(meta, BorderLayout.CENTER);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Group> list, Group group,
                                                      int index, boolean selected, boolean focus) {
            name.setText(group.getGroupName());
            meta.setText(UiStyle.plural(group.getMembers().size(), "member") + "  ·  "
                    + UiStyle.plural(group.getExpenses().size(), "expense"));
            name.setForeground(selected ? UiStyle.ACCENT_DARK : UiStyle.TEXT);
            setBackground(selected ? UiStyle.ACCENT_SOFT : UiStyle.SURFACE);
            return this;
        }
    }

    private static final class UserRenderer extends JPanel implements ListCellRenderer<User> {
        private final JLabel name = UiStyle.label("", Font.PLAIN, 13f, UiStyle.TEXT);
        private final JLabel id = UiStyle.label("", Font.PLAIN, 11f, UiStyle.MUTED);

        UserRenderer() {
            super(new BorderLayout(8, 0));
            setBorder(new EmptyBorder(6, 10, 6, 10));
            add(name, BorderLayout.CENTER);
            add(id, BorderLayout.EAST);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends User> list, User user,
                                                      int index, boolean selected, boolean focus) {
            name.setText(user.getName());
            id.setText(user.getUserId());
            setBackground(selected ? UiStyle.ACCENT_SOFT : UiStyle.SURFACE);
            return this;
        }
    }

    /** Striped rows, grey ID column, bold right-aligned amounts. */
    private static final class ExpenseCellRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                                                       boolean selected, boolean focus,
                                                       int row, int column) {
            super.getTableCellRendererComponent(table, value, selected, false, row, column);
            setBorder(new EmptyBorder(0, 10, 0, 10));
            setHorizontalAlignment(column == AMOUNT_COLUMN
                    ? SwingConstants.RIGHT : SwingConstants.LEFT);
            setFont(UiStyle.font(column == AMOUNT_COLUMN ? Font.BOLD : Font.PLAIN, 13f));
            setForeground(column == 0 ? UiStyle.MUTED : UiStyle.TEXT);
            if (!selected) {
                setBackground(row % 2 == 0 ? UiStyle.SURFACE : UiStyle.STRIPE);
            }
            return this;
        }
    }
}
