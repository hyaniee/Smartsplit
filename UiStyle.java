import java.awt.Color;
import java.awt.Cursor;
import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.UIManager;
import javax.swing.plaf.basic.BasicButtonUI;

/**
 * Colours, fonts and small widget helpers shared by the GUI classes
 * (SmartSplitGUI and ExpenseDialog), so every window looks the same.
 */
final class UiStyle {
    static final Color BACKGROUND = new Color(0xFDF2F8); // very soft pink
    static final Color SURFACE = Color.WHITE;
    static final Color BORDER = new Color(0xFBCFE8); // light pink outline
    static final Color TEXT = new Color(0x1F1F2E);
    static final Color MUTED = new Color(0x9D6B85); // dusty pink-grey
    static final Color ACCENT = new Color(0xEC4899); // main pink
    static final Color ACCENT_DARK = new Color(0xDB2777); // primary button hover
    static final Color ACCENT_SOFT = new Color(0xFCE7F3); // selected rows, highlights
    static final Color HOVER = new Color(0xFCE7F3); // secondary button hover
    static final Color STRIPE = new Color(0xFFF7FB); // alternate table rows
    static final Color POSITIVE = new Color(0x1A7F37);
    static final Color NEGATIVE = new Color(0xB91C1C);

    /** How round the corners of boxes are. 0 = square corners, bigger = rounder. */
    static final int CORNER_RADIUS = 18;

    /** How round the corners of buttons are. 0 = square, 16 or more = pill shape. */
    static final int BUTTON_RADIUS = 10;

    private UiStyle() {
    }

    /** Use the computer's own look (macOS, Windows...) for menus, tabs and fields. */
    static void installLookAndFeel() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            // Keep Java's default look. The program still works.
        }
    }

    static Font font(int style, float size) {
        Font base = UIManager.getFont("Label.font");
        if (base == null) {
            base = new Font(Font.SANS_SERIF, Font.PLAIN, 13);
        }
        return base.deriveFont(style, size);
    }

    static JLabel label(String text, int style, float size, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(font(style, size));
        label.setForeground(color);
        return label;
    }

    /** Small grey upper-case heading, e.g. "GROUPS". */
    static JLabel sectionTitle(String text) {
        return label(text.toUpperCase(), Font.BOLD, 11f, MUTED);
    }

    /** A white box with rounded corners and a thin outline, used for every panel of content. */
    static JPanel card(LayoutManager layout) {
        JPanel panel = roundedPanel(layout, SURFACE);
        panel.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        return panel;
    }

    /**
     * A panel that paints its own rounded background and outline.
     * It is not opaque, so the corners outside the curve show what is behind it.
     */
    @SuppressWarnings("serial")
    static JPanel roundedPanel(LayoutManager layout, Color fill) {
        JPanel panel = new JPanel(layout) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                int arc = CORNER_RADIUS * 2;
                g2.setColor(getBackground());
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
                g2.setColor(BORDER);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
                g2.dispose();
            }
        };
        panel.setOpaque(false);
        panel.setBackground(fill);
        return panel;
    }

    /**
     * Puts a table or text area in a scroll pane inside a rounded box.
     * The padding keeps the square content away from the curved corners.
     */
    static JPanel roundedScroll(JComponent content, Color fill) {
        JScrollPane scroll = new JScrollPane(content);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setBackground(fill);

        JPanel box = roundedPanel(new BorderLayout(), fill);
        int pad = CORNER_RADIUS / 2;
        box.setBorder(BorderFactory.createEmptyBorder(pad, pad, pad, pad));
        box.add(scroll, BorderLayout.CENTER);
        return box;
    }

    /** Pink button for the main action on a screen. */
    static JButton primaryButton(String text) {
        return button(text, ACCENT, ACCENT_DARK, Color.WHITE, ACCENT);
    }

    /** White button for the other actions. */
    static JButton secondaryButton(String text) {
        return button(text, SURFACE, HOVER, TEXT, BORDER);
    }

    /** Pink selection colours for any table. */
    static void styleTable(JTable table) {
        table.setSelectionBackground(ACCENT_SOFT);
        table.setSelectionForeground(TEXT);
    }


    private static JButton button(String text, Color background, Color hover,
                                  Color foreground, Color border) {
        JButton button = new JButton(text);
        // BasicButtonUI draws a plain flat button that uses our colours on every computer.
        // Here it first paints a rounded background and outline, then the text on top.
        button.setUI(new BasicButtonUI() {
            @Override
            public void paint(Graphics g, JComponent c) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                int arc = BUTTON_RADIUS * 2;
                g2.setColor(button.getModel().isPressed() ? hover : button.getBackground());
                g2.fillRoundRect(0, 0, c.getWidth() - 1, c.getHeight() - 1, arc, arc);
                g2.setColor(border);
                g2.drawRoundRect(0, 0, c.getWidth() - 1, c.getHeight() - 1, arc, arc);
                g2.dispose();
                super.paint(g, c);
            }
        });
        button.setFont(font(Font.BOLD, 13f));
        button.setForeground(foreground);
        button.setBackground(background);
        // Not opaque and no content area: Swing must not paint a square behind the rounded shape.
        button.setOpaque(false);
        button.setContentAreaFilled(false);
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBorder(BorderFactory.createEmptyBorder(8, 15, 8, 15));
        button.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                if (button.isEnabled()) {
                    button.setBackground(hover);
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                button.setBackground(background);
            }
        });
        return button;
    }

    /** 12.5 -> "$12.50" */
    static String money(java.math.BigDecimal value) {
        return ReportGenerator.formatMoney(value);
    }

    /** 1 -> "1 expense", 3 -> "3 expenses" */
    static String plural(int count, String word) {
        return count + " " + word + (count == 1 ? "" : "s");
    }
}
