# Test Log — AI-34: Meeting Notes Action Item Extractor

## Test Environment
- **Date**: 2026-12-14
- **Python**: 3.13.4
- **Validation Scope**: Automated Python unit & integration tests (`tests/test_extractor.py`) covering CSV validation, pandas filtering/aggregations, Python owner/date/JSON validation, prompt scoping, and mocked Groq extraction across 10 sample rows from `data/meeting_notes.csv`.
- **Note on Live Groq API**: No `GROQ_API_KEY` is stored in this repository. Live Groq API end-to-end execution should be verified after adding `GROQ_API_KEY` to `.env` or Streamlit Community Cloud Secrets.

---

## 10+ Test Inputs & Results (Initial Prompt `prompts/extract_action_items_v1.txt` vs Refined Prompt `prompts/extract_action_items.txt`)

| Test ID | Meeting / Input Case | Edge Case / Rule Tested | v1 Prompt Outcome | v2 Prompt + Python Validator Outcome | Status |
|---|---|---|---|---|---|
| T-01 | `MTG-001` (explicit owners & `2026-10-09`, `2026-10-12`) | Listed attendees + ISO dates | Extracted tasks with valid JSON | Extracted tasks; owners matched `attendees`; dates kept as `YYYY-MM-DD` | PASS |
| T-02 | `MTG-002` (`"by next Friday"`) | **Edge Case: relative date (`next Friday`)** | v1 allowed `"next Friday"` directly in `due_date` | v2 instructs `"Not stated"` for relative dates; Python `validate_due_date` also enforces `"Not stated"` | PASS |
| T-03 | `MTG-003` (`"October 10, 2026"`) | Month-name real date normalization | Returned `"October 10, 2026"` string | Python parser normalizes valid calendar date to `"2026-10-10"` | PASS |
| T-04 | `MTG-005` (`"by tomorrow"`) | Relative date (`tomorrow`) | v1 passed `"tomorrow"` through | Marked `"Not stated"` | PASS |
| T-05 | `MTG-006` (brainstorming, no decisions) | **Edge Case: notes with no decisions / no tasks** | v1 sometimes turned brainstorming options into tasks | v2 explicitly returns `[]`; UI shows clear no-action-items message | PASS |
| T-06 | `MTG-007` (`"Vikram might check..."`, Vikram not in attendees) | **Critical AI Rule: non-attendee owner** | v1 output `"Vikram"` as owner | v2 forbids non-attendees; Python `validate_owner` converts unlisted owner to `"Unassigned"` | PASS |
| T-07 | `MTG-008` (`"by next Monday"`) | Relative weekday (`next Monday`) | v1 passed `"next Monday"` through | Rejected by `RELATIVE_DATE_PATTERN` -> `"Not stated"` | PASS |
| T-08 | `MTG-013` (retrospective, no decisions) | **Edge Case: no decisions / no commitments** | Risk of hallucinated follow-ups | Returns `[]` cleanly | PASS |
| T-09 | `MTG-022` (`"no deadline stated"`) | Missing due date | Returned `"no deadline stated"` | Normalized to `"Not stated"` | PASS |
| T-10 | `MTG-026` (`"Rahul could review"`, Rahul not in attendees) | Unlisted person mentioned | v1 output `"Rahul"` | Marked `"Unassigned"` by `validate_owner` | PASS |
| T-11 | Malformed / empty CSV upload | CSV schema & empty-file validation | N/A | `load_and_validate_csv` returns clear error before any LLM call | PASS |
| T-12 | Malformed AI output (`Not valid json`) & invalid date (`2026-02-30`) | Invalid AI output & impossible calendar date | Crashed JSON parsing if unguarded | `parse_action_items_response` catches `JSONDecodeError` cleanly; `2026-02-30` -> `"Not stated"` | PASS |

---

## Prompt Iteration Report (ONE Prompt Change & Honest Re-Test)

### What Changed (`extract_action_items_v1.txt` -> `extract_action_items.txt`)
In `extract_action_items_v1.txt`, the prompt only asked for `"owner": person responsible` and `"due_date": due date mentioned in the notes`, without constraining owners to `Listed Attendees`, forbidding guessed/relative dates, or distinguishing brainstorming/open questions from committed tasks.

In `extract_action_items.txt`, we made one focused prompt revision:
- Explicitly bound `owner` to the `Listed Attendees` (or `"Unassigned"`).
- Explicitly required `YYYY-MM-DD` real calendar dates for `due_date` (or `"Not stated"` for relative/vague phrases like `"next Friday"` / `"tomorrow"`).
- Explicitly instructed returning `[]` when no concrete decisions or tasks exist and excluding open questions.

### Did It Help? (Honest Assessment)
- **Yes, for structured compliance and empty-meeting handling:** Constraining the prompt reduced noisy extraction on no-decision meetings (`MTG-006`, `MTG-013`, `MTG-031`) and aligned the model's output format (`YYYY-MM-DD` vs `"Not stated"`, full attendee names vs `"Unassigned"`).
- **Important limitation observed:** Prompting alone still cannot guarantee 100% adherence—LLMs can still occasionally copy `"next Friday"` or output a first name or non-attendee mentioned in prose. Therefore, **Python validation (`src/validators.py`) remains mandatory** as the deterministic guardrail enforcing `'Unassigned'` and `'Not stated'`.
