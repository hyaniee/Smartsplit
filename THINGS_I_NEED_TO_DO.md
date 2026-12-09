# Things I Need To Do — Team Member 2

**SmartSplit:** a Java command-line app for tracking shared expenses (roommates, friends, travel groups).
It works fully offline: **no online account or database**. Data is stored in local CSV or JSON files.

**My role (from the proposal):** Interface, persistence, reports, and class diagram.

> Review the initial UML diagrams and create the complete class diagram; implement CLIController,
> input validation and error handling, FileManager, ReportGenerator, and a demonstration-data
> initializer; test file loading, saving, and CLI workflows.

---

## What Member 1 has already done

- [x] `User`: id + name; two users are equal if they have the same `userId`
- [x] `Group`: members, expenses, `addMember()`, `addExpense()`, `calculateNetBalances()`
- [x] `Expense` (abstract): id, amount, payer, participants, category, description, `calculateShares()`
  - [x] `EqualExpense`, `ExactExpense`, `PercentageExpense`
- [x] `ExpenseFactory`: `createExpense("EQUAL" | "EXACT" | "PERCENTAGE", ...)` (**Factory pattern**)
- [x] `DebtSimplificationStrategy` + `GreedyDebtSimplifier` → `List<DebtTransaction>` (**Strategy pattern**)
- [x] Use case diagram (`diagrams/usecase_gpt2.png`) and 8 sequence diagrams (`diagrams/seq1–8.png`)
- [x] No `main` method yet. **Done:** `Main` + `CLIController` added by Member 2
- [ ] **Use case descriptions** are a deliverable but aren't in the repo yet. Ask Member 1 about them.

All existing code compiles (`javac *.java`).

---

## My tasks, in suggested order

### 1. Review the initial UML diagrams
- [x] Look through `diagrams/usecase_gpt2.png` and `diagrams/seq1.png`–`seq8.png`
- [x] Check that the method names and flows match the actual code
- [x] Write down anything that's missing or wrong and send it to Member 1

### 2. Raise a problem with Member 1 (needed before persistence)
`FileManager` can't fully save and reload expenses with the current classes:
- [x] Nothing tells you which **split type** an expense uses. Suggest adding `getSplitType()` to `Expense` (or I use `instanceof`)
- [x] `ExactExpense` and `PercentageExpense` don't expose their **split details** (each person's amount or %). They need getters such as `getSplitDetails()`
- [x] Agree on who adds these (them or me)

### 3. `FileManager`: local persistence
Proposal: *"Save users, groups, and expenses to CSV or JSON files and reload them when the program starts."*
- [x] Choose a format: **CSV** (no extra libraries, easier) or JSON
- [x] Save **users**
- [x] Save **groups** and their member lists
- [x] Save **expenses**: id, group, amount, payer, participants, category, description, split type, split details
- [x] Load everything **automatically when the program starts**
- [x] Rebuild expenses through `ExpenseFactory`, not by calling the subclass constructors directly
- [x] Handle missing, empty or corrupted files without crashing (start with empty data and show a warning)

### 4. `ReportGenerator`: history and reporting
Proposal: *"View past expenses, filter by category, print spending and balance summaries, and export a text report."*
- [x] **Expense history:** list all past expenses in a group
- [x] **Filter by category** (food, rent, travel, ...)
- [x] **Spending summary:** total per category and/or per person
- [x] **Balance summary:** each member's net balance from `group.calculateNetBalances()`
  - positive = is owed money, negative = owes money
- [ ] **Suggested repayments** from `GreedyDebtSimplifier.simplifyDebts(...)` *(not in the report: shown by menu option 6 instead, as in seq 8. Add to the report if we want it)*
  - Note in the output that the greedy algorithm **reduces** the number of transfers but is **not guaranteed to find the minimum**
- [x] **Export a text report** to a `.txt` file
- [x] Format all money to 2 decimal places (rounded to the nearest cent)

### 5. Input validation and error handling
Proposal: *"Validate totals and handle rounding to the nearest cent."*
- [x] Safe input for menu choices, integers, and money amounts (`BigDecimal`)
- [x] Re-prompt on bad input instead of crashing (letters where a number is expected, negative amounts, blank names)
- [x] Check that user and group IDs exist, and reject duplicate IDs
- [x] **Exact split:** amounts must add up to the expense total
- [x] **Percentage split:** percentages must add up to 100
- [x] Payer and participants must be members of the group
- [x] Catch the `IllegalArgumentException`s thrown by the core classes and show their messages to the user

### 6. `CLIController` + `Main`: the command-line menu
The menu should cover every planned feature:
- [x] **User and group management:** create a user, create a group, add an existing user to a group
- [x] **Expense splitting:** add an expense with a category and choose an equal, exact or percentage split
- [x] **Balances:** view net balances, view suggested repayments (debt simplification)
- [x] **History and reports:** view history, filter by category, print summaries, export a report
- [x] **Persistence:** save (and/or auto-save on exit); data loads on startup
- [x] Exit
- [x] `Main` class with `public static void main(String[] args)` that starts the `CLIController`

### 7. `DemoDataInitializer`: demonstration data
- [x] Create sample users (e.g. 3–4 roommates or travel friends)
- [x] Create a sample group with at least one **equal**, one **exact**, and one **percentage** expense
- [x] Use several categories so the category filter has something to show
- [x] Add a menu option (or startup choice) to load the demo data for our presentation

### 8. Complete class diagram
- [x] Include **all** classes: Member 1's core classes plus mine (`CLIController`, `InputValidator`, `FileManager`, `ReportGenerator`, `DemoDataInitializer`, `Main`)
- [x] Show inheritance (`Expense` → 3 subclasses), the interface (`DebtSimplificationStrategy`), associations, and multiplicities
- [x] Label the **Factory** and **Strategy** patterns
- [x] Save it in `diagrams/`
- [ ] Render it to an image and check the layout *(PlantUML isn't installed yet)*

### 9. Testing (my area)
- [x] Save → quit → restart → data loads correctly
- [x] Load with missing or corrupted files
- [x] Each CLI workflow from start to finish (create user → group → add members → add expenses → balances → settle → report)
- [x] Bad input at every prompt
- [x] Rounding cases (e.g. $10.00 split 3 ways)

---

## Shared tasks (both members)
- [ ] Combine everything and test the full application together
- [ ] **Update the UML diagrams** (use case, sequence, class) to match the final code
- [ ] Both commit to GitHub under our own names. The repo must show **individual contributions**

## Final deliverables checklist (from the proposal)
- [ ] Working Java application (CLI)
- [ ] Use case diagram *(Member 1, done)*
- [ ] Use case descriptions *(Member 1, not in the repo yet)*
- [ ] Sequence diagrams *(Member 1, done; update at the end)*
- [ ] Class diagram *(me)*
- [ ] Demonstration data *(me)*
- [ ] GitHub repository showing individual contributions *(both)*

---

## Git workflow reminder
- `git pull` before starting work
- Commit often with clear messages, e.g. `Add FileManager with CSV save/load`
- Don't commit `.DS_Store` (add it to `.gitignore`)
