/**
 * Starts SmartSplit.
 *
 * Compile and run from the project folder:
 *   javac *.java
 *   java Main
 *
 * Data is saved in the "data" folder next to the code (ignored by git).
 */
public class Main {

    public static void main(String[] args) {
        FileManager fileManager = new FileManager("data");
        CLIController controller = new CLIController(fileManager);
        controller.run();
    }
}
