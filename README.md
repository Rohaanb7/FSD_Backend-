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

- Default model: **`llama-3.3-70b-versatile`** (via Groq API)
- Optional faster model selectable in UI: **`llama-3.1-8b-instant`**

---

## 4. Test Results (Pass / Fail) & Prompt Improvement

See [test-log.md](./test-log.md) for the full 12-case test table and prompt change evaluation.

- **Automated Test Suite (`tests/test_extractor.py`)**: Covers 10+ meeting input scenarios (including relative dates like `"next Friday"`, meetings with no decisions, unlisted owners, invalid CSVs, and malformed JSON responses) using deterministic mocked Groq responses alongside real `pandas` and Python validation checks.
- **Prompt Improvement & Re-Test**: Updated `extract_action_items_v1.txt` -> `extract_action_items.txt` to constrain owners to `Listed Attendees`, require `YYYY-MM-DD` or `"Not stated"` for relative dates, and return `[]` when no decisions exist. This improved empty-meeting handling and formatting consistency, while Python validation in `src/validators.py` remains essential as the final deterministic safeguard.

---

## 5. Responsible AI Checks

- **No guessed owners**: Owners not found in the meeting's `attendees` list (or ambiguous first names) are automatically converted to `Unassigned`.
- **No fabricated deadlines**: Relative phrases (`next Friday`, `tomorrow`, `end of next week`) and non-dates are marked `Not stated` rather than guessed.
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
- **Live Deployment URL**: _Pending deployment — deploy `app.py` to Streamlit Community Cloud and add `GROQ_API_KEY` in App Settings -> Secrets._
