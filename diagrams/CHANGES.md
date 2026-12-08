# Diagram changes (from Member 1's originals)

Items marked **[default]** were a choice. Push back on any of them and they're easy to flip.

## All sequence diagrams
- **[default]** Removed the `cli : CLI` lifeline. No CLI class exists, and `Main` will only start the controller, so the User now talks straight to `ctrl : CLIController`, which reads input and prints output.
- **[default]** Added an `iv : InputValidator` lifeline. The old `validate...()` self-calls are now calls to InputValidator, since that class is in your plan.
- `findUser` / `findGroup` are now CLIController self-calls that search its in-memory `users` / `groups` lists. FileManager only saves and loads.
- `saveUser`, `saveGroup` and `saveData(users, groups, expenses)` are all now `fm.saveAll(users, groups)`, the real method. Expenses are saved through their groups.

## Per diagram
- **Seq 1 Create User:** **[default]** The user types the user ID and name, and the duplicate check is by ID. The `generateUniqueUserId()` step is gone (a generated unique ID can never be a duplicate). Adds `users.add(newUser)` before saving.
- **Seq 2 Create Group:** Dropped the `creator` parameter and `addMember(creator)` because there's no logged-in user. **[default]** The duplicate check is by group ID (typed by the user), not by name. Replaced `findGroupByName`.
- **Seq 3 Add Users to Group:** Only the lookup and save changes above.
- **Seq 4 Record Expense:** The split notes now name the real subclasses (EqualExpense, ExactExpense, PercentageExpense). Expense IDs are still generated with `generateExpenseId()`.
- **Seq 5 View Balances:** Dropped the unused FileManager lifeline.
- **Seq 6 Settlement Plan:** Only the CLI and validator changes.
- **Seq 7 Expense History:** **[default]** Category filtering moved to `rg.filterByCategory(expenses, category)`. FileManager is gone (it wasn't used after the lookup change), and ReportGenerator replaces it.
- **Seq 8 Summary Report:** **[default]** `rg.generateSummary(grp)` takes the group and reads both expenses and net balances, since the plan says the summary covers spending and balances. **[default]** `rg.exportTextReport(summaryReport, fileName)` writes the .txt file itself, replacing `generateTextReport` + `fm.saveTextReport`. FileManager is gone from this diagram.

## Use case diagram
- Added **Save Data** and **Load Demo Data** use cases.
- Moved the persistence note from Export Text Report to Save Data, and changed "CSV or JSON" to "CSV" to match FileManager.

## Methods you'll need to write (from these diagrams)
- CLIController: `findUser`, `findGroup`, `resolveUsers`, `generateExpenseId`, `createStrategy`, plus the `display...` output methods.
- InputValidator: `validateUserDetails`, `validateGroupDetails`, `validateIds`, `validateId`, `validateExpenseInput`.
- ReportGenerator: `filterByCategory`, `generateSummary`, `exportTextReport`.

## Rendering
Render with any PlantUML install, for example the PlantUML extension in VS Code or IntelliJ, or
`java -jar plantuml.jar *.puml` in this folder (sequence diagrams need only Java, the use case diagram also needs Graphviz).
