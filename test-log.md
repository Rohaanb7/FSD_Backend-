# Test Log — AI-34: Meeting Notes Action Item Extractor

## Test Environment
- **Date**: 2026-12-14
- **Python**: 3.13.4
- **Groq Model**: `openai/gpt-oss-120b` (live Groq API calls, `temperature=0.0`)
- **Automated Unit Suite**: `python -m unittest discover -s tests -v` (15/15 passing)
- **Live Evaluation**: 12 diverse meetings from `data/meeting_notes.csv` run end-to-end against the live Groq API comparing `prompts/extract_action_items_v1.txt` (v1) vs `prompts/extract_action_items.txt` + `src/validators.py` (v2).

---

## Live Groq Test Results (12 Meetings: v1 Prompt vs v2 Prompt + Python Validation)

| Test ID | Meeting ID & Edge Case | v1 Prompt Observed Output (`extract_action_items_v1.txt`) | v2 + Python Validation Observed Output (`extract_action_items.txt`) | Status |
|---|---|---|---|---|
| T-01 | `MTG-001` (explicit owners & `2026-10-09`, `2026-10-12`) | Extracted 2 tasks with `Aarav Mehta` (`2026-10-09`) and `Priya Nair` (`2026-10-12`) | Extracted 2 tasks; owners validated against `attendees`; dates `2026-10-09`, `2026-10-12` | PASS |
| T-02 | `MTG-002` (**relative date: `'next Friday'`** on `2026-10-02`) | **Failed rule**: guessed `"2026-10-07"` (incorrect calendar date for next Friday) | Marked `"Not stated"` for `"Schedule three user feedback calls"` (`Siddharth Rao`) | PASS |
| T-03 | `MTG-003` (named month `'October 10, 2026'`) | Normalized `"Update the Figma design tokens"` to `"2026-10-10"` | Both tasks valid; dates normalized to `"2026-10-10"` and `"2026-10-14"` | PASS |
| T-04 | `MTG-005` (**relative date: `'tomorrow'`**) | Guessed `"2026-10-07"` instead of explicit date or `"Not stated"` | `"Refresh synthetic test accounts"` marked `"Not stated"` | PASS |
| T-05 | `MTG-006` (**no decisions / brainstorming**) | Returned `[]` | Returned `[]` (no fabricated tasks) | PASS |
| T-06 | `MTG-007` (unconfirmed mention of unlisted `'Vikram'`) | Extracted only the 2 confirmed attendee tasks | Extracted only confirmed tasks; surfaced `"Will Vikram check analytics permissions?"` in open questions | PASS |
| T-07 | `MTG-008` (**relative date: `'next Monday'`**) | Guessed `"2026-10-12"` for `"Run a screen-reader check"` | Marked `"Not stated"` | PASS |
| T-08 | `MTG-012` (**relative date: `'end of next week'`**) | Guessed `"2026-10-20"` for `"Prepare a revenue sensitivity slide"` | Marked `"Not stated"` | PASS |
| T-09 | `MTG-013` (**no decisions / retrospective**) | Returned `[]` | Returned `[]` | PASS |
| T-10 | `MTG-022` (`'(no deadline stated)'`) | Returned `due_date: null` instead of `"Not stated"` | Normalized to `"Not stated"` | PASS |
| T-11 | `MTG-026` (**unlisted person `'Rahul'` suggested**) | **Failed rule**: extracted `"Review PagerDuty escalation rules"` with `"owner": "Rahul"` and `due_date: null` | Excluded unlisted person from committed tasks and flagged `"Review PagerDuty escalation rules"` as an ownerless open question | PASS |
| T-12 | `MTG-031` (**no decisions / velocity retro**) | Returned `[]` | Returned `[]` | PASS |

Additional deterministic unit tests in `tests/test_extractor.py` also verified:
- Empty CSV and missing-column CSV error handling (`load_and_validate_csv`)
- Malformed AI JSON, markdown-fenced JSON, and impossible calendar dates (`2026-02-30` -> `"Not stated"`)
- Missing `GROQ_API_KEY` error handling and per-row prompt scoping

---

## Prompt Iteration Report (ONE Prompt Change & Honest Re-Test)

### The Single Prompt Change (`extract_action_items_v1.txt` -> `extract_action_items.txt`)
In `extract_action_items_v1.txt`, the prompt asked generically for `"owner": person responsible` and `"due_date": due date mentioned in the notes`.

In `extract_action_items.txt`, we tightened the schema instructions:
- Constrained `owner` strictly to `Listed Attendees` (or `"Unassigned"`).
- Constrained `due_date` strictly to explicit `YYYY-MM-DD` real calendar dates (or `"Not stated"` for relative phrases like `"next Friday"`, `"tomorrow"`, `"end of next week"`).
- Explicitly instructed returning `[]` when no concrete action items exist and excluding open questions.

### Did It Help? (Honest Assessment)
- **Yes — significantly on live Groq runs (`openai/gpt-oss-120b`):**
  - On v1, the model repeatedly guessed dates for relative expressions (`MTG-002` `"next Friday"` -> `"2026-10-07"`, which wasn't even a Friday relative to `2026-10-02`), emitted `null` instead of `"Not stated"` (`MTG-022`, `MTG-026`), and assigned a task to an unlisted non-attendee (`"Rahul"` in `MTG-026`).
  - After the prompt change, v2 produced 18 validated action items, 12 3-line summaries, 16 open questions, and 0 errors across all 12 meetings—marking every relative/missing date as `"Not stated"` and avoiding non-attendee ownership assignments.
- **Why Python validation (`src/validators.py`) is still necessary:** Even with a stricter prompt, LLMs remain probabilistic; `validate_owner()` and `validate_due_date()` guarantee deterministic enforcement of `'Unassigned'` and `'Not stated'` on every run.

---

## Responsible AI Check: 10 Extracted Items Verified Against Notes

| # | Meeting | Extracted Task | Owner | Due Date | Matches Raw Notes? |
|---|---|---|---|---|---|
| 1 | `MTG-001` | Add Redis caching to the search endpoint | Aarav Mehta | 2026-10-09 | Yes (explicitly stated) |
| 2 | `MTG-001` | Benchmark database connection pooling | Priya Nair | 2026-10-12 | Yes (explicitly stated) |
| 3 | `MTG-002` | Finalize the new welcome checklist copy | Kavya Iyer | 2026-10-08 | Yes (explicitly stated) |
| 4 | `MTG-002` | Schedule three user feedback calls | Siddharth Rao | Not stated | Yes (`next Friday` -> `Not stated`) |
| 5 | `MTG-003` | Update Figma design tokens | Ananya Deshmukh | 2026-10-10 | Yes (`October 10, 2026` -> `2026-10-10`) |
| 6 | `MTG-003` | Share dark-mode contrast audit results | Kabir Joshi | 2026-10-14 | Yes (explicitly stated) |
| 7 | `MTG-005` | Write automated Playwright tests for coupon edge cases | Tanvi Sharma | 2026-10-13 | Yes (explicitly stated) |
| 8 | `MTG-005` | Refresh synthetic test accounts | Arjun Menon | Not stated | Yes (`tomorrow` -> `Not stated`) |
| 9 | `MTG-007` | Draft the release changelog | Neha Verma | 2026-10-16 | Yes (explicitly stated) |
| 10 | `MTG-026` | Create a Grafana latency panel | Priya Nair | 2026-11-10 | Yes (explicitly stated) |
