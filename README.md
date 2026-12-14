# Meeting Notes Action Item Extractor (AI-34)

A Streamlit + Groq API + Pandas application that converts raw meeting notes into a validated, filterable action-item tracker with 3-line meeting summaries and ownerless open-question detection.

---

## 1. Problem & Dataset Source

Project teams often capture raw meeting notes across teams in unstructured text, making it hard to track who owns what, which deadlines are real dates vs. vague mentions, and which open questions still lack an owner.

- **Dataset file**: `data/meeting_notes.csv`
- **Source**: Synthetic dataset generated specifically for this assignment (no real personal or confidential data).
- **Row count**: 32 synthetic meetings (`MTG-001` through `MTG-032`) across 5 teams (`Engineering`, `Product`, `Design`, `Data`, `QA`).
- **Required columns**: `meeting_id`, `meeting_date`, `team`, `attendees` (semicolon-separated names), `notes`.

---

## 2. Architecture & AI Workflow

The application separates deterministic data processing/validation (`src/`) from the Streamlit UI (`app.py`):

1. **CSV Upload & Pandas Validation (`src/data_handler.py`)**:
   - Reads uploaded CSV (or bundled `data/meeting_notes.csv`), verifies non-emptiness and required columns, and parses `meeting_date`.
   - Computes team breakdown (`compute_meetings_per_team`), date/team filters (`filter_meetings`), tracker filters (`filter_action_tracker`), and all counts/totals/averages (`compute_tracker_metrics`) strictly with **pandas**—never via the LLM.
2. **Scoped Groq API Calls (`src/groq_extractor.py`)**:
   - Iterates row-by-row and sends **only the columns needed by each prompt** (never pastes the whole CSV into a prompt):
     - `prompts/extract_action_items.txt` -> uses only `meeting_date`, `attendees`, `notes` -> returns JSON array (`task`, `owner`, `due_date`, `priority`).
     - `prompts/summarize_meeting.txt` -> uses only `meeting_id`, `meeting_date`, `team`, `notes` -> returns a 3-line summary.
     - `prompts/detect_open_questions.txt` -> uses only `attendees`, `notes` -> returns JSON array of ownerless open questions.
3. **Critical Python Validation (`src/validators.py`)**:
   - `validate_owner()`: Validates extracted owners against semicolon-separated `attendees` (exact match or unambiguous single first-name match); otherwise sets **`Unassigned`**.
   - `validate_due_date()`: Rejects relative/vague dates (`"next Friday"`, `"tomorrow"`, `"ASAP"`, `"TBD"`) and invalid calendar dates (`"2026-02-30"`), normalizes valid real dates to `YYYY-MM-DD`, and otherwise sets **`Not stated`**.
   - Catches invalid JSON, empty responses, missing API keys, and Groq API errors with clear UI messages.

### Prompts Used
- `prompts/extract_action_items_v1.txt` (initial baseline prompt)
- `prompts/extract_action_items.txt` (refined production prompt)
- `prompts/summarize_meeting.txt`
- `prompts/detect_open_questions.txt`

---

## 3. Model Name Used

- Default model: **`openai/gpt-oss-120b`** (via Groq API)
- Optional selectable models in UI: **`qwen/qwen3.8-27b`**, **`openai/gpt-oss-20b`**

---

## 4. Test Results (Pass / Fail) & Prompt Improvement

See [test-log.md](./test-log.md) for the full 12-case live Groq test table, 10-item spot check, and prompt change evaluation.

- **Live Groq Run (`openai/gpt-oss-120b`)**: Tested 12 diverse meetings (`MTG-001`, `MTG-002`, `MTG-003`, `MTG-005`, `MTG-006`, `MTG-007`, `MTG-008`, `MTG-012`, `MTG-013`, `MTG-022`, `MTG-026`, `MTG-031`) -> extracted 18 validated action items, 12 3-line summaries, and 16 open questions with `0` errors (**12/12 PASS** on v2 + Python validation).
- **Automated Unit Suite (`tests/test_extractor.py`)**: **15/15 PASS** covering CSV validation, pandas aggregations/filtering, Python owner/date/JSON validation, prompt scoping, and 10-row pipeline execution.
- **Prompt Improvement & Re-Test**: On live Groq calls, v1 (`extract_action_items_v1.txt`) guessed wrong calendar dates for relative phrases (e.g., `"next Friday"` -> `"2026-10-07"` on `MTG-002`), returned `null` dates, and assigned an unlisted person (`"Rahul"` on `MTG-026`). Updating to `extract_action_items.txt` fixed those issues and kept relative dates as `"Not stated"`, backed by Python validation in `src/validators.py`.

---

## 5. Responsible AI Checks

- **No guessed owners**: Owners not found in the meeting's `attendees` list (or ambiguous first names) are automatically converted to `Unassigned`.
- **No fabricated deadlines**: Relative phrases (`next Friday`, `tomorrow`, `end of next week`) and non-dates are marked `Not stated` rather than guessed.
- **10-item manual check**: Verified 10 extracted items directly against the raw notes in `data/meeting_notes.csv` (see [test-log.md](./test-log.md)).
- **Synthetic data only**: `data/meeting_notes.csv` uses fictional names and scenarios; no real personal or confidential data is included.
- **No committed secrets**: `GROQ_API_KEY` is read exclusively from `st.secrets` or `.env` (`.env.example` contains placeholders only; `.env` and `.streamlit/secrets.toml` are gitignored).

---

## 6. Local Setup & Live App Link

### Run Locally
```bash
pip install -r requirements.txt
cp .env.example .env
# Add your GROQ_API_KEY inside .env
streamlit run app.py
```

### Run Unit Tests
```bash
python -m unittest discover -s tests -v
```

### Live App Link (Streamlit Community Cloud)
- **Live Deployment URL**: _Pending Streamlit Community Cloud deployment (`Rohaanb7/FSD_Backend-`, branch `main`, main file `app.py`, with `GROQ_API_KEY` in App Secrets)._
