import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.KeyEvent;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.swing.AbstractAction;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * The "Add expense" window (sequence diagram 4, graphical version).
 *
 * While the user types, it shows whether the exact amounts or percentages
 * add up, and a preview of each person's share (built by ExpenseFactory, so
 * the preview is exactly what will be saved). Clicking "Add expense" checks
 * everything with InputValidator, builds the expense with ExpenseFactory and
 * adds it to the group. The main window then saves.
 */
@SuppressWarnings("serial") // Swing classes are Serializable; we never serialize them.
class ExpenseDialog extends JDialog {

    private static final String[] DEFAULT_CATEGORIES =
            {"Food", "Rent", "Utilities", "Travel", "Entertainment", "Other"};
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private final Group group;
    private final InputValidator iv;
    private final ExpenseFactory factory;
    private final String expenseId;
    private Expense createdExpense;

    private final JTextField descriptionField = new JTextField(24);
    private final JComboBox<String> categoryBox = new JComboBox<>();
    private final JTextField amountField = new JTextField(10);
    private final JComboBox<User> payerBox = new JComboBox<>();
    private final Map<User, JCheckBox> participantBoxes = new LinkedHashMap<>();
    private final JRadioButton equalButton = new JRadioButton("Equally", true);
    private final JRadioButton exactButton = new JRadioButton("Exact amounts");
    private final JRadioButton percentButton = new JRadioButton("Percentages");

    // One text field per participant for EXACT / PERCENTAGE.
    private final JPanel detailsPanel = new JPanel(new GridBagLayout());
    private final Map<User, JTextField> detailFields = new LinkedHashMap<>();
    // Remembers typed values when the split type or participants change.
    private final Map<String, String> typedValues = new HashMap<>();
    private String detailsType = "EQUAL";

    private final JLabel totalLabel = UiStyle.label(" ", Font.BOLD, 12f, UiStyle.MUTED);
    private final JLabel previewLabel = UiStyle.label(" ", Font.PLAIN, 12f, UiStyle.TEXT);
    private final JLabel errorLabel = UiStyle.label(" ", Font.BOLD, 12f, UiStyle.NEGATIVE);

    private final DocumentListener onTyping = new DocumentListener() {
        @Override
        public void insertUpdate(DocumentEvent e) {
            updateStatus();
        }

        @Override
        public void removeUpdate(DocumentEvent e) {
            updateStatus();
        }

        @Override
        public void changedUpdate(DocumentEvent e) {
            updateStatus();
        }
    };

    ExpenseDialog(Frame owner, Group group, InputValidator iv, ExpenseFactory factory,
                  ReportGenerator rg, String expenseId) {
        super(owner, "Add expense", true);
        this.group = group;
        this.iv = iv;
        this.factory = factory;
        this.expenseId = expenseId;

        // Categories already used in this group come first, then common ones.
        List<String> categories = new ArrayList<>(rg.getCategories(group.getExpenses()));
        for (String category : DEFAULT_CATEGORIES) {
            boolean present = false;
            for (String existing : categories) {
                present |= existing.equalsIgnoreCase(category);
            }
            if (!present) {
                categories.add(category);
            }
        }
        for (String category : categories) {
            categoryBox.addItem(category);
        }
        categoryBox.setEditable(true);
        categoryBox.setSelectedItem("");

        for (User member : group.getMembers()) {
            payerBox.addItem(member);
        }
        payerBox.setRenderer(new UserNameRenderer());

        buildUi();
        rebuildDetails();
        updateStatus();
        setResizable(false);
        pack();
        setLocationRelativeTo(owner);
    }

    /** The expense that was added, or null if the dialog was cancelled. */
    Expense getCreatedExpense() {
        return createdExpense;
    }

    // =====================================================================
    // LAYOUT
    // =====================================================================

    private void buildUi() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        int row = 0;
        addRow(form, row++, "Description", descriptionField);
        addRow(form, row++, "Category", categoryBox);
        addRow(form, row++, "Amount ($)", amountField);
        addRow(form, row++, "Paid by", payerBox);

        JPanel participants = new JPanel(new GridLayout(0, 2, 12, 2));
        participants.setOpaque(false);
        for (User member : group.getMembers()) {
            JCheckBox box = new JCheckBox(member.getName(), true);
            box.setOpaque(false);
            box.addActionListener(e -> {
                rebuildDetails();
                updateStatus();
            });
            participantBoxes.put(member, box);
            participants.add(box);
        }
        addRow(form, row++, "Shared by", participants);

        ButtonGroup splitGroup = new ButtonGroup();
        JPanel splitRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        splitRow.setOpaque(false);
        for (JRadioButton button : new JRadioButton[] {equalButton, exactButton, percentButton}) {
            button.setOpaque(false);
            splitGroup.add(button);
            splitRow.add(button);
            button.addActionListener(e -> {
                rebuildDetails();
                updateStatus();
            });
        }
        addRow(form, row++, "Split", splitRow);

        detailsPanel.setOpaque(false);
        addRow(form, row++, "", detailsPanel);
        addRow(form, row++, "", totalLabel);
        addRow(form, row++, "", previewLabel);

        amountField.getDocument().addDocumentListener(onTyping);

        JPanel heading = new JPanel(new BorderLayout(0, 2));
        heading.setOpaque(false);
        heading.add(UiStyle.label("Add expense to " + group.getGroupName(),
                Font.BOLD, 17f, UiStyle.TEXT), BorderLayout.NORTH);
        heading.add(UiStyle.label("It will get the ID " + expenseId + " automatically.",
                Font.PLAIN, 12f, UiStyle.MUTED), BorderLayout.CENTER);

        JButton cancelButton = UiStyle.secondaryButton("Cancel");
        JButton addButton = UiStyle.primaryButton("Add expense");
        cancelButton.addActionListener(e -> dispose());
        addButton.addActionListener(e -> onAdd());
        getRootPane().setDefaultButton(addButton);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "cancel");
        getRootPane().getActionMap().put("cancel", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                dispose();
            }
        });

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setOpaque(false);
        buttons.add(cancelButton);
        buttons.add(addButton);

        JPanel bottom = new JPanel(new BorderLayout(0, 10));
        bottom.setOpaque(false);
        bottom.add(errorLabel, BorderLayout.NORTH);
        bottom.add(buttons, BorderLayout.SOUTH);

        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBackground(UiStyle.SURFACE);
        root.setBorder(new EmptyBorder(18, 20, 16, 20));
        root.add(heading, BorderLayout.NORTH);
        root.add(form, BorderLayout.CENTER);
        root.add(bottom, BorderLayout.SOUTH);
        setContentPane(root);
    }

    private static void addRow(JPanel form, int row, String label, Component field) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.insets = new Insets(4, 0, 4, 12);
        c.anchor = GridBagConstraints.NORTHWEST;

        c.gridx = 0;
        JLabel text = UiStyle.label(label, Font.PLAIN, 13f, UiStyle.TEXT);
        text.setBorder(new EmptyBorder(4, 0, 0, 0));
        form.add(text, c);

        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        form.add(field, c);
    }

    /** Shows one field per participant for EXACT / PERCENTAGE (none for EQUAL). */
    private void rebuildDetails() {
        // Remember what was typed so switching back and forth keeps it.
        for (Map.Entry<User, JTextField> entry : detailFields.entrySet()) {
            typedValues.put(detailsType + ":" + entry.getKey().getUserId(),
                    entry.getValue().getText());
        }
        detailFields.clear();
        detailsPanel.removeAll();

        detailsType = selectedType();
        if (!detailsType.equals("EQUAL")) {
            boolean exact = detailsType.equals("EXACT");
            int row = 0;
            for (User participant : selectedParticipants()) {
                JTextField field = new JTextField(
                        typedValues.getOrDefault(detailsType + ":" + participant.getUserId(), ""), 7);
                field.getDocument().addDocumentListener(onTyping);
                detailFields.put(participant, field);

                GridBagConstraints c = new GridBagConstraints();
                c.gridy = row++;
                c.insets = new Insets(2, 0, 2, 8);
                c.anchor = GridBagConstraints.WEST;
                c.gridx = 0;
                detailsPanel.add(UiStyle.label(participant.getName(), Font.PLAIN, 13f,
                        UiStyle.TEXT), c);
                c.gridx = 1;
                detailsPanel.add(UiStyle.label(exact ? "$" : "", Font.PLAIN, 13f,
                        UiStyle.MUTED), c);
                c.gridx = 2;
                detailsPanel.add(field, c);
                c.gridx = 3;
                detailsPanel.add(UiStyle.label(exact ? "" : "%", Font.PLAIN, 13f,
                        UiStyle.MUTED), c);
            }
        }
        detailsPanel.setVisible(!detailsType.equals("EQUAL"));
        detailsPanel.revalidate();
        if (isDisplayable()) {
            pack();
        }
    }

    // =====================================================================
    // LIVE FEEDBACK
    // =====================================================================

    /** Runs after every key press: updates the running total and the preview. */
    private void updateStatus() {
        errorLabel.setText(" ");
        String type = selectedType();
        BigDecimal amount = iv.parseAmount(amountField.getText());

        if (type.equals("EQUAL")) {
            totalLabel.setText(" ");
        } else {
            boolean exact = type.equals("EXACT");
            BigDecimal target = exact ? amount : ONE_HUNDRED;
            BigDecimal sum = BigDecimal.ZERO;
            for (JTextField field : detailFields.values()) {
                BigDecimal value = exact ? iv.parseMoney(field.getText())
                        : iv.parsePercentage(field.getText());
                if (value != null) {
                    sum = sum.add(value);
                }
            }
            showRunningTotal(sum, target, exact);
        }

        Expense preview = build(false);
        if (preview == null) {
            previewLabel.setText(" ");
        } else {
            List<String> parts = new ArrayList<>();
            for (Map.Entry<User, BigDecimal> share : preview.calculateShares().entrySet()) {
                // &nbsp; keeps each "name $amount" together on one line.
                String name = share.getKey().getName()
                        .replace("&", "&amp;").replace("<", "&lt;").replace(" ", "&nbsp;");
                parts.add(name + "&nbsp;" + UiStyle.money(share.getValue()));
            }
            previewLabel.setText("<html><div style='width:330px'>Each person's share: <b>"
                    + String.join(" &nbsp;·&nbsp; ", parts)
                    + "</b></div></html>");
        }
        // The preview can add a line, so let the window grow to fit it.
        if (isDisplayable() && getHeight() < getPreferredSize().height) {
            pack();
        }
    }

    private void showRunningTotal(BigDecimal sum, BigDecimal target, boolean exact) {
        String assigned = exact ? UiStyle.money(sum) : percent(sum);
        if (target == null) {
            totalLabel.setText("Assigned " + assigned);
            totalLabel.setForeground(UiStyle.MUTED);
            return;
        }
        BigDecimal left = target.subtract(sum);
        String targetText = exact ? UiStyle.money(target) : "100%";
        String leftText = exact ? UiStyle.money(left.abs()) : percent(left.abs());

        if (left.signum() == 0) {
            totalLabel.setText("Assigned " + assigned + " of " + targetText + "  -  adds up");
            totalLabel.setForeground(UiStyle.POSITIVE);
        } else if (left.signum() > 0) {
            totalLabel.setText("Assigned " + assigned + " of " + targetText
                    + "  -  " + leftText + " still to assign");
            totalLabel.setForeground(UiStyle.MUTED);
        } else {
            totalLabel.setText("Assigned " + assigned + " of " + targetText
                    + "  -  " + leftText + " too much");
            totalLabel.setForeground(UiStyle.NEGATIVE);
        }
    }

    private static String percent(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString() + "%";
    }

    // =====================================================================
    // BUILDING THE EXPENSE
    // =====================================================================

    private void onAdd() {
        Expense expense = build(true);
        if (expense == null) {
            return; // build() has shown the reason
        }
        try {
            group.addExpense(expense); // checks payer and participants are members
        } catch (IllegalArgumentException e) {
            errorLabel.setText(e.getMessage());
            return;
        }
        createdExpense = expense;
        dispose();
    }

    /**
     * Turns the form into an Expense through ExpenseFactory.
     * strict = true:  every field is checked and problems are shown.
     * strict = false: only for the live preview; returns null quietly.
     */
    private Expense build(boolean strict) {
        String type = selectedType();

        BigDecimal amount = iv.parseAmount(amountField.getText());
        if (amount == null) {
            return fail(strict, iv.getErrorMessage());
        }
        List<User> participants = selectedParticipants();
        if (participants.isEmpty()) {
            return fail(strict, "Tick at least one person who shares this expense.");
        }
        User payer = (User) payerBox.getSelectedItem();

        List<String> ids = new ArrayList<>();
        Map<String, BigDecimal> detailsById = new LinkedHashMap<>();
        Map<User, BigDecimal> detailsByUser = new LinkedHashMap<>();
        for (User participant : participants) {
            ids.add(participant.getUserId());
            if (type.equals("EQUAL")) {
                continue;
            }
            String text = detailFields.get(participant).getText();
            BigDecimal value = type.equals("EXACT") ? iv.parseMoney(text) : iv.parsePercentage(text);
            if (value == null) {
                return fail(strict, participant.getName() + ": " + iv.getErrorMessage());
            }
            detailsById.put(participant.getUserId(), value);
            detailsByUser.put(participant, value);
        }

        String description = descriptionField.getText().trim();
        String category = categoryText();

        if (strict) {
            if (!iv.validateExpenseInput(amount, payer.getUserId(), ids, type, detailsById,
                    category, description)) {
                return fail(true, iv.getErrorMessage());
            }
        } else {
            if (!iv.validateSplit(amount, ids, type, detailsById)) {
                return null;
            }
            // The preview is thrown away, so placeholder text is fine here.
            description = "preview";
            category = "preview";
        }

        try {
            return factory.createExpense(type, expenseId, amount, payer, participants,
                    category, description, detailsByUser);
        } catch (IllegalArgumentException e) {
            return fail(strict, e.getMessage());
        }
    }

    private Expense fail(boolean strict, String message) {
        if (strict) {
            errorLabel.setText(message);
        }
        return null;
    }

    private String selectedType() {
        if (exactButton.isSelected()) {
            return "EXACT";
        }
        if (percentButton.isSelected()) {
            return "PERCENTAGE";
        }
        return "EQUAL";
    }

    private List<User> selectedParticipants() {
        List<User> result = new ArrayList<>();
        for (Map.Entry<User, JCheckBox> entry : participantBoxes.entrySet()) {
            if (entry.getValue().isSelected()) {
                result.add(entry.getKey());
            }
        }
        return result;
    }

    private String categoryText() {
        Object item = categoryBox.getEditor().getItem();
        return item == null ? "" : item.toString().trim();
    }

    /** Shows "Alice Wang" instead of User{userId='alice'...} in the payer list. */
    private static final class UserNameRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                      boolean selected, boolean focus) {
            Object text = value instanceof User ? ((User) value).getName() : value;
            return super.getListCellRendererComponent(list, text, index, selected, focus);
        }
    }
}
