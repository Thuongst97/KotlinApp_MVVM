# 04. Proving coverage with numbers

All numbers come from [`../scripts/ux_coverage.py`](../scripts/ux_coverage.py). Never count by hand, estimate, or edit `coverage.md`.

## 1. Files

```
docs/ux/<feature>/          <- <spec-dir>, committed with the app
├─ inventory.json           items, exclusions, screens, edges
├─ scenarios.json           Given / When / Then
├─ figma/*.xml              raw get_metadata output, one per frame
├─ figma/interactions.json  raw get_interaction_context output
├─ coverage.md              generated report
└─ coverage.json            the same numbers, for CI
```

A complete example is in [`../examples/climate-demo/`](../examples/climate-demo/).

## 2. When to run it

| When | Command | What it proves |
|---|---|---|
| After the inventory | `ux_coverage.py check <spec-dir>` | Nothing drawn in Figma was forgotten |
| **Before writing tests** | `ux_coverage.py report <spec-dir>` | What the plan covers, and what it does not |
| After writing tests | `... report <spec-dir> --tests <dir>` | What has a test |
| After running tests | `... report <spec-dir> --tests <dir> --results <path> --env "<device>"` | What was really verified |
| CI | the same, plus `--gate 100` | Fails (exit 3) if any P0 item is not verified |

## 3. Four different numbers

| Column | Counts |
|---|---|
| **Planned** | `auto` items covered by a scenario |
| **Written** | `auto` items covered by a real test with an assertion |
| **Executed** | Items with a final result, pass or fail |
| **Verified by test** | Items whose tests **all** passed |

Always say which one you mean. "90% coverage" with tests that never ran is **0% verified**.

The denominator is **all** items of the type, including the ones Compose cannot check. Do not quote a percentage of the automatable items without giving the other one next to it. Manually verified items have their own column.

## 4. Status of each item

| `method` | Meaning | Needs |
|---|---|---|
| `auto` | A Compose test can check it | |
| `screenshot` | Needs comparison with an approved image (glyphs, shapes, gradients, shadows) | `reason` |
| `manual` | Needs a person, a vehicle or special hardware | `reason` |
| `blocked` | Could be automated, but something is missing (access, approved source change) | `reason` |
| `unclear` | The design does not say | `reason` = the question |

| Report status | Meaning |
|---|---|
| `VERIFIED` | Every test that covers it passed |
| `VERIFIED (manual)` | A person checked it and `manual_result` holds the evidence |
| `FAILING` | At least one test that covers it failed. Triage it |
| `WRITTEN, NOT RUN` | A test exists but has no result (also after a crash in the middle of a run) |
| `PLANNED` | In a scenario, no test yet |
| `GAP` | Automatable, but in no scenario |

Record a manual check only when a person really did it. The agent never fills this in on its own:

```json
"manual_result": {"status": "pass", "by": "<name or role>", "date": "2026-12-22", "evidence": "<video, photo or ticket>"}
```

## 5. What the numbers do not prove

Say this in the report too:
- An item is only as good as its assertion. The script checks that a test has an assertion, not that it is the right one. Section 6 helps with that.
- Coverage is against **the design as read on one date**.
- A missing state in Figma is not in the denominator unless someone added it as an item.
- 100% verified means "matches the listed items", not "good to use". Usability needs people.

## 6. Check that the tests can fail

A test that never fails proves nothing. For the P0 items, break the app on purpose in a **scratch copy** (never in the user's working tree): change the button height, swap a string, enable a disabled button. The test for that item must fail with a clear message. List the changes tried and the ones that were not caught.
