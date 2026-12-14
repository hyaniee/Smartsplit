# SmartSplit Test Report

Run on 2026-12-12 12:00 with Java 25.0.2. **44 of 44 tests passed.**

| ID | Area | Input | Expected | Actual | Result |
|---|---|---|---|---|---|
| T01 | Equal split | $100.00 split equally by Alice, Bob, Chen | 33.34, 33.33, 33.33 (sum 100.00) | 33.34, 33.33, 33.33 (sum 100.00) | PASS |
| T02 | Equal split / rounding | $0.10 split equally by 3 people | 0.04, 0.03, 0.03 (sum 0.10) | 0.04, 0.03, 0.03 (sum 0.10) | PASS |
| T03 | Equal split / rounding | $45.50 split equally by 4 people | 11.38, 11.38, 11.37, 11.37 (sum 45.50) | 11.38, 11.38, 11.37, 11.37 (sum 45.50) | PASS |
| T04 | Exact split | $2400.00 rent: Alice 900, Bob 750, Chen 750 | 900.00, 750.00, 750.00 (sum 2400.00) | 900.00, 750.00, 750.00 (sum 2400.00) | PASS |
| T05 | Exact split / validation | $10.00 with exact shares 3 + 3 + 3 (= 9.00) | IllegalArgumentException | IllegalArgumentException: The sum of exact shares must equal the expense amount. | PASS |
| T06 | Exact split / validation | Exact share with 3 decimals (3.333) | IllegalArgumentException | IllegalArgumentException: Share cannot have more than two decimal places. | PASS |
| T07 | Percentage split | $90.00 electricity at 30% / 30% / 40% | 27.00, 27.00, 36.00 (sum 90.00) | 27.00, 27.00, 36.00 (sum 90.00) | PASS |
| T08 | Percentage split / rounding | $10.00 at 33.33% / 33.33% / 33.34% | 3.33, 3.33, 3.34 (sum 10.00) | 3.33, 3.33, 3.34 (sum 10.00) | PASS |
| T09 | Percentage split / rounding | $100.00 at 33.3333% / 33.3333% / 33.3334% (largest remainder gets the extra cent) | 33.33, 33.33, 33.34 (sum 100.00) | 33.33, 33.33, 33.34 (sum 100.00) | PASS |
| T10 | Percentage split / validation | $10.00 at 33.33% x 3 (= 99.99%) | IllegalArgumentException | IllegalArgumentException: The sum of percentages must equal 100%. | PASS |
| T11 | Factory pattern | createExpense("equal" / "EXACT" / "Percentage", ...) | EqualExpense, ExactExpense, PercentageExpense | EqualExpense, ExactExpense, PercentageExpense | PASS |
| T12 | Factory pattern | createExpense("RANDOM", ...) | IllegalArgumentException | IllegalArgumentException: Unsupported split type: RANDOM | PASS |
| T13 | Expense rules | Expense with amount -5.00 | IllegalArgumentException | IllegalArgumentException: Amount must be positive. | PASS |
| T14 | Expense rules | Participants Alice, Alice (listed twice) | IllegalArgumentException | IllegalArgumentException: Duplicate participants are not allowed. | PASS |
| T15 | Group rules | Add Alice to a group twice | IllegalArgumentException | IllegalArgumentException: User is already a member of this group. | PASS |
| T16 | Group rules | Expense paid by Zed, who is not in the group | IllegalArgumentException | IllegalArgumentException: Payer must be a member of this group. | PASS |
| T17 | Net balances | Alice pays $90.00, split equally by Alice, Bob, Chen | Alice +60.00, Bob -30.00, Chen -30.00 | Alice +60.00, Bob -30.00, Chen -30.00 | PASS |
| T18 | Greedy settlement | Balances from T17 | Bob pays Alice $30.00; Chen pays Alice $30.00 | Bob pays Alice $30.00; Chen pays Alice $30.00 | PASS |
| T19 | Greedy settlement | Everyone's balance is 0.00 | (no payments) | (no payments) | PASS |
| T20 | Greedy settlement | Alice +50, Bob +30, Chen -60, Dana -20 | Chen pays Alice $50.00; Chen pays Bob $10.00; Dana pays Bob $20.00 | Chen pays Alice $50.00; Chen pays Bob $10.00; Dana pays Bob $20.00 | PASS |
| T21 | Demo data | Load demo data into empty lists | 4 users, 2 groups, 5 + 5 expenses | 4 users, 2 groups, 5 + 5 expenses | PASS |
| T22 | Demo data / balances | Group "Roommates" (apt) net balances | Alice Wang +1438.41, Bob Smith -749.08, Chen Li -689.33 | Alice Wang +1438.41, Bob Smith -749.08, Chen Li -689.33 | PASS |
| T23 | Demo data / balances | Group "Spring Break Trip" (trip) net balances | Alice Wang -127.98, Bob Smith -228.28, Chen Li -118.87, Dana Lopez +475.13 | Alice Wang -127.98, Bob Smith -228.28, Chen Li -118.87, Dana Lopez +475.13 | PASS |
| T24 | Demo data / settlement | Settlement plan for "Spring Break Trip" | Alice Wang pays Dana Lopez $127.98; Bob Smith pays Dana Lopez $228.28; Chen Li pays Dana Lopez $118.87 | Alice Wang pays Dana Lopez $127.98; Bob Smith pays Dana Lopez $228.28; Chen Li pays Dana Lopez $118.87 | PASS |
| T25 | Demo data | Load demo data a second time | IllegalStateException | IllegalStateException: Demo data is already loaded. Use group ID "apt" or "trip". | PASS |
| T26 | Input validation | parseAmount("$12.50"), parseAmount("12") | 12.50, 12 | 12.50, 12 | PASS |
| T27 | Input validation | parseAmount of "abc", "-5", "12.345", "1e9" | all rejected (null) | all rejected (null) | PASS |
| T28 | Input validation | parsePercentage("50%") | 50 | 50 | PASS |
| T29 | Input validation | validateUserDetails("amy;b", "Amy") | false | false | PASS |
| T30 | Input validation | validateUserDetails("alice", "") (empty name) | false | false | PASS |
| T31 | Input validation | validateSplit($10.00, [a, b, c], PERCENTAGE, 33.33% each) | false | false | PASS |
| T32 | Input validation | validateSplit($10.00, [a, b], EXACT, a = 6.00, b = 4.00) | true | true | PASS |
| T33 | File storage | Load from an empty folder (no CSV files yet) | 0 users, 0 groups | 0 users, 0 groups | PASS |
| T34 | File storage | Save demo data, then load it with a new FileManager | 4 users, 2 groups, 10 expenses, same balances | 4 users, 2 groups, 10 expenses, same balances | PASS |
| T35 | File storage | Save a description with a comma and quotes: Dinner, "Joe's" | Dinner, "Joe's" | Dinner, "Joe's" | PASS |
| T36 | File storage / errors | users.csv with one damaged line (ID "amy;b") | bad line skipped: 1 user loaded, hadLoadProblems = true | bad line skipped: 1 user loaded, hadLoadProblems = true | PASS |
| T37 | Filter by category | Roommates expenses, filter "food" (lower case) | 2 expenses: Weekly groceries, Pizza night | 2 expenses: Weekly groceries, Pizza night | PASS |
| T38 | Summary report | generateSummary(Roommates) | contains "Total spending: $2687.50" and "Alice Wang is owed $1438.41" | contains "Total spending: $2687.50" and "Alice Wang is owed $1438.41" | PASS |
| T39 | Export text report | exportTextReport(summary, "apt-summary") | file apt-summary.txt created with the same text | file apt-summary.txt created with the same text | PASS |
| T40 | Export text report / safety | File name "../users" | IllegalArgumentException | IllegalArgumentException: File name can only contain letters, numbers, '_' and '-'. | PASS |
| T41 | CLI workflow | Menu 1,1,2,3,3: create Uma (u1), Vic (u2), group Flat (g1), add both; menu 4: $30 lunch paid by u1, split equally; menu 5 and 6 | "Uma is owed $15.00", "Vic owes $15.00", "Vic pays Uma $15.00" | "Uma is owed $15.00", "Vic owes $15.00", "Vic pays Uma $15.00" | PASS |
| T42 | CLI workflow / saving | Restart: load the folder saved by T41 | 2 users, 1 group, 1 expense | 2 users, 1 group, 1 expense | PASS |
| T43 | CLI workflow / validation | Menu 4 with percentages 33.33% + 33.33%, then 50% + 50% | error shown, split asked again, expense recorded | error shown, split asked again, expense recorded | PASS |
| T44 | CLI workflow / validation | Menu 1 with user ID "bad id" (contains a space) | error message shown, no user created | error message shown, no user created | PASS |
