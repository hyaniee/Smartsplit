# SmartSplit

A Java-based shared expense management system. Users create groups, record shared expenses (equal, exact or percentage split), and see who owes whom, with a suggested settlement plan.

## Features

- Create users and groups, and add members to a group
- Record expenses with three split types: equal, exact amounts, percentage
- View each member's net balance and a suggested settlement plan
- View expense history, with a category filter
- Summary report, with export to a text file
- Load demo data
- Data is saved to CSV files and loaded again when the program starts

## How to run

Requires Java (JDK 11 or later). In the project folder:

```
javac *.java
java GuiMain     # window version
java Main        # command-line version
```

Both versions use the same `data/` folder, so they show the same data.

## How to run the tests

```
javac -d test-out *.java Test/SmartSplitTest.java
java -cp test-out SmartSplitTest
```

All 44 tests should pass. Test results are in `Test/test-report.md`.

## Project structure

| Path | Contents |
|---|---|
| `User`, `Group`, `Expense`, `EqualExpense`, `ExactExpense`, `PercentageExpense`, `ExpenseFactory`, `DebtSimplificationStrategy`, `GreedyDebtSimplifier`, `DebtTransaction` | Core logic |
| `InputValidator`, `FileManager`, `ReportGenerator`, `DemoDataInitializer` | Validation, saving/loading, reports, demo data |
| `CLIController`, `Main` | Command-line interface |
| `SmartSplitGUI`, `ExpenseDialog`, `UiStyle`, `GuiMain` | Graphical interface (Swing) |
| `Test/` | Test code |
| `diagrams/` | Use case, class and sequence diagrams (draw.io files and pictures) |
| `data/`, `reports/` | Saved data and exported reports, created when the program runs |

## Design patterns

- **Factory:** `ExpenseFactory` creates the right expense type.
- **Strategy:** `DebtSimplificationStrategy` with `GreedyDebtSimplifier` for the settlement plan.
