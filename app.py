"""Streamlit application for AI-34: Meeting Notes Action Item Extractor."""

from __future__ import annotations

import streamlit as st

from src.config import SAMPLE_CSV_PATH, SUPPORTED_MODELS, get_default_model, get_groq_api_key
from src.data_handler import (
    build_action_tracker_df,
    build_open_questions_df,
    compute_meetings_per_team,
    compute_tracker_metrics,
    filter_action_tracker,
    filter_meetings,
    load_and_validate_csv,
)
from src.groq_extractor import analyze_meetings

st.set_page_config(
    page_title="Meeting Notes Action Item Extractor",
    page_icon="📋",
    layout="wide",
)


def _init_session_state() -> None:
    """Initialize Streamlit session state keys used across tabs."""
    defaults = {
        "action_items": [],
        "summaries": [],
        "open_questions": [],
        "extraction_errors": [],
        "fatal_error": None,
        "has_run": False,
        "dataset_signature": None,
    }
    for key, value in defaults.items():
        if key not in st.session_state:
            st.session_state[key] = value


def _clear_extraction_state() -> None:
    """Reset cached AI results when the loaded dataset changes."""
    st.session_state["action_items"] = []
    st.session_state["summaries"] = []
    st.session_state["open_questions"] = []
    st.session_state["extraction_errors"] = []
    st.session_state["fatal_error"] = None
    st.session_state["has_run"] = False


def main() -> None:
    """Render the Streamlit UI and connect CSV handling, Groq AI, and pandas filters."""
    _init_session_state()

    st.title("Meeting Notes Action Item Extractor")
    st.caption(
        "Convert raw meeting notes into a validated action-item tracker, "
        "3-line summaries, and ownerless open questions."
    )

    # Sidebar: configuration & API key status
    with st.sidebar:
        st.header("Configuration")
        default_model = get_default_model()
        model_options = list(SUPPORTED_MODELS)
        if default_model not in model_options:
            model_options.insert(0, default_model)
        selected_model = st.selectbox("Groq Model", options=model_options, index=0)

        api_key = get_groq_api_key()
        if api_key:
            st.success("GROQ_API_KEY detected from Secrets / .env")
        else:
            st.warning(
                "GROQ_API_KEY not found. Add it to `.env` locally or Streamlit App Secrets."
            )

        st.divider()
        use_sample = st.checkbox(
            "Use bundled sample CSV (data/meeting_notes.csv)",
            value=True,
            help="Uncheck or upload your own CSV file to analyze custom meeting notes.",
        )

    # Step 1: CSV Upload & Validation
    st.subheader("1. Upload & Validate Meeting Notes CSV")
    uploaded_file = st.file_uploader(
        "Upload meeting_notes.csv",
        type=["csv"],
        help="Required columns: meeting_id, meeting_date, team, attendees, notes",
    )

    csv_source = None
    source_label = ""
    if uploaded_file is not None:
        csv_source = uploaded_file
        source_label = f"uploaded:{uploaded_file.name}:{uploaded_file.size}"
    elif use_sample:
        if not SAMPLE_CSV_PATH.exists():
            st.error(f"Sample CSV not found at `{SAMPLE_CSV_PATH}`.")
            return
        csv_source = SAMPLE_CSV_PATH
        source_label = f"sample:{SAMPLE_CSV_PATH.stat().st_mtime}"
    else:
        st.info("Upload a CSV file above or enable the bundled sample CSV in the sidebar.")
        return

    meetings_df, csv_error = load_and_validate_csv(csv_source)
    if csv_error or meetings_df is None:
        st.error(csv_error or "Unable to load CSV.")
        return

    if st.session_state["dataset_signature"] != source_label:
        st.session_state["dataset_signature"] = source_label
        _clear_extraction_state()

    with st.expander("Preview Validated Meeting Notes Dataset", expanded=True):
        preview_df = meetings_df.drop(columns=["meeting_date_dt"])
        st.dataframe(preview_df, use_container_width=True, hide_index=True)

    # Step 2: Pandas Team & Date Range Filters + Meetings per Team
    st.subheader("2. Filter Meetings & View Team Breakdown (Pandas)")
    all_teams = sorted(meetings_df["team"].unique().tolist())
    min_date = meetings_df["meeting_date_dt"].min()
    max_date = meetings_df["meeting_date_dt"].max()

    col_f1, col_f2 = st.columns([2, 2])
    with col_f1:
        selected_teams = st.multiselect("Filter by Team", options=all_teams, default=all_teams)
    with col_f2:
        date_range = st.date_input(
            "Filter by Meeting Date Range",
            value=(min_date, max_date),
            min_value=min_date,
            max_value=max_date,
        )

    if isinstance(date_range, tuple) and len(date_range) == 2:
        start_date, end_date = date_range
    else:
        start_date = min_date
        end_date = max_date

    filtered_meetings = filter_meetings(
        meetings_df,
        selected_teams=selected_teams,
        start_date=start_date,
        end_date=end_date,
    )

    team_counts_df = compute_meetings_per_team(filtered_meetings)
    col_m1, col_m2 = st.columns([1, 2])
    with col_m1:
        st.markdown("**Meetings per Team**")
        st.dataframe(team_counts_df, use_container_width=True, hide_index=True)
    with col_m2:
        st.markdown("**Meetings per Team Chart**")
        if not team_counts_df.empty:
            st.bar_chart(team_counts_df.set_index("team")["meeting_count"])
        else:
            st.info("No meetings match the selected team/date filters.")

    if filtered_meetings.empty:
        st.warning("No meetings match the selected filters. Adjust filters to continue.")
        return

    # Step 3: Run Groq Extraction
    st.subheader("3. Extract Action Items, Summaries & Open Questions (Groq API)")
    meeting_ids = filtered_meetings["meeting_id"].tolist()
    analyze_mode = st.radio(
        "Meetings to analyze",
        options=["All filtered meetings", "Select specific meeting IDs"],
        horizontal=True,
    )

    if analyze_mode == "Select specific meeting IDs":
        chosen_ids = st.multiselect(
            "Choose Meeting IDs",
            options=meeting_ids,
            default=meeting_ids[: min(5, len(meeting_ids))],
        )
        target_meetings = filtered_meetings[filtered_meetings["meeting_id"].isin(chosen_ids)].copy()
    else:
        target_meetings = filtered_meetings.copy()

    st.caption(
        f"Ready to analyze {len(target_meetings)} meeting(s). "
        "Each prompt sends only the single meeting's required columns."
    )

    run_clicked = st.button(
        "Run AI Extraction",
        type="primary",
        disabled=target_meetings.empty,
    )

    if run_clicked:
        if not api_key:
            st.error(
                "Cannot run extraction without GROQ_API_KEY. "
                "Set it in `.env` or Streamlit Secrets and reload."
            )
        else:
            progress_bar = st.progress(0.0, text="Starting Groq extraction...")

            def _update_progress(idx: int, total: int, meeting_id: str) -> None:
                progress_bar.progress(
                    idx / total,
                    text=f"Analyzing {meeting_id} ({idx}/{total})...",
                )

            result = analyze_meetings(
                target_meetings,
                api_key=api_key,
                model=selected_model,
                progress_callback=_update_progress,
            )
            progress_bar.empty()

            st.session_state["action_items"] = result.action_items
            st.session_state["summaries"] = result.summaries
            st.session_state["open_questions"] = result.open_questions
            st.session_state["extraction_errors"] = result.errors
            st.session_state["fatal_error"] = result.fatal_error
            st.session_state["has_run"] = True

    if not st.session_state["has_run"]:
        st.info("Click **Run AI Extraction** above to extract action items, summaries, and open questions.")
        return

    if st.session_state["fatal_error"]:
        st.error(st.session_state["fatal_error"])
        return

    if st.session_state["extraction_errors"]:
        st.warning(
            f"Completed with {len(st.session_state['extraction_errors'])} row warning(s)."
        )
        with st.expander("View row warnings"):
            for err in st.session_state["extraction_errors"]:
                st.write(f"- {err}")

    # Step 4: Display Output & Pandas Analytics
    tracker_df = build_action_tracker_df(st.session_state["action_items"])
    open_questions_df = build_open_questions_df(st.session_state["open_questions"])
    summaries_list = st.session_state["summaries"]

    metrics = compute_tracker_metrics(target_meetings, tracker_df, open_questions_df)
    st.subheader("4. Results & Action Item Tracker")

    k1, k2, k3, k4, k5 = st.columns(5)
    k1.metric("Meetings Analyzed", metrics["total_meetings"])
    k2.metric("Action Items", metrics["total_action_items"])
    k3.metric("Avg Items / Meeting", metrics["avg_items_per_meeting"])
    k4.metric("Unassigned Owners", metrics["unassigned_count"])
    k5.metric("Open Questions", metrics["open_questions_count"])

    tab_tracker, tab_summaries, tab_questions = st.tabs(
        ["Combined Action Tracker", "3-Line Summaries", "Open Questions (No Owner)"]
    )

    with tab_tracker:
        if tracker_df.empty:
            st.info(
                "No concrete action items were extracted from the analyzed meetings "
                "(e.g., brainstorming or status-only sessions with no decisions)."
            )
        else:
            owner_options = sorted(tracker_df["owner"].unique().tolist())
            priority_options = [p for p in ["High", "Medium", "Low"] if p in tracker_df["priority"].unique()]

            fc1, fc2, fc3 = st.columns([2, 1.5, 1.5])
            with fc1:
                selected_owners = st.multiselect(
                    "Filter by Owner",
                    options=owner_options,
                    default=owner_options,
                )
            with fc2:
                due_filter_mode = st.selectbox(
                    "Filter by Due Date",
                    options=["All", "Dated only", "Not stated", "Date range"],
                )
            with fc3:
                selected_priorities = st.multiselect(
                    "Filter by Priority",
                    options=priority_options,
                    default=priority_options,
                )

            due_start = None
            due_end = None
            if due_filter_mode == "Date range":
                valid_dates = (
                    tracker_df.loc[tracker_df["due_date"] != "Not stated", "due_date"]
                )
                if not valid_dates.empty:
                    import pandas as pd

                    parsed_valid = pd.to_datetime(valid_dates).dt.date
                    d_min, d_max = parsed_valid.min(), parsed_valid.max()
                    due_range = st.date_input(
                        "Due Date Range",
                        value=(d_min, d_max),
                        min_value=d_min,
                        max_value=d_max,
                    )
                    if isinstance(due_range, tuple) and len(due_range) == 2:
                        due_start, due_end = due_range
                else:
                    st.info("No action items currently have an explicit calendar due date.")

            filtered_tracker = filter_action_tracker(
                tracker_df,
                selected_owners=selected_owners,
                due_date_filter=due_filter_mode,
                due_start=due_start,
                due_end=due_end,
                selected_priorities=selected_priorities,
            )

            if filtered_tracker.empty:
                st.warning("No action items match the current tracker filters.")
            else:
                edited_tracker = st.data_editor(
                    filtered_tracker,
                    use_container_width=True,
                    hide_index=True,
                    disabled=[
                        "meeting_id",
                        "meeting_date",
                        "team",
                        "task",
                        "owner",
                        "due_date",
                        "priority",
                    ],
                    column_config={
                        "status": st.column_config.SelectboxColumn(
                            "Status",
                            options=["Open", "In Progress", "Done"],
                            required=True,
                        )
                    },
                )
                csv_bytes = edited_tracker.to_csv(index=False).encode("utf-8")
                st.download_button(
                    label="Download Action Tracker as CSV",
                    data=csv_bytes,
                    file_name="action_item_tracker.csv",
                    mime="text/csv",
                )

    with tab_summaries:
        if not summaries_list:
            st.info("No meeting summaries available.")
        else:
            for item in summaries_list:
                with st.container(border=True):
                    st.markdown(
                        f"**{item['meeting_id']}** · {item['team']} · {item['meeting_date']}"
                    )
                    st.text(item["summary"])

    with tab_questions:
        if open_questions_df.empty:
            st.info("No ownerless open questions were detected in the analyzed meetings.")
        else:
            st.dataframe(open_questions_df, use_container_width=True, hide_index=True)


if __name__ == "__main__":
    main()
