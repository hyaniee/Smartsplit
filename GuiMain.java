import javax.swing.SwingUtilities;

/**
 * Starts SmartSplit in a window (the graphical version).
 *
 * Compile and run from the project folder:
 *   javac *.java
 *   java GuiMain
 *
 * The command-line version (java Main) still works. Both use the same
 * "data" folder, so they always show the same users, groups and expenses.
 */
public class GuiMain {

    public static void main(String[] args) {
        // Swing windows must be created on Swing's own thread.
        SwingUtilities.invokeLater(() -> {
            UiStyle.installLookAndFeel();
            SmartSplitGUI window = new SmartSplitGUI(new FileManager("data"));
            window.setVisible(true);
            window.warnAboutLoadProblems();
        });
    }
}
