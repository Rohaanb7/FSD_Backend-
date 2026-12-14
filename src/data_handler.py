"""Pandas CSV loading, schema validation, filtering, and analytics."""

from __future__ import annotations

from datetime import date
from typing import Any

import pandas as pd

from src.config import REQUIRED_COLUMNS

TRACKER_COLUMNS: list[str] = [
    "meeting_id",
    "meeting_date",
    "team",
    "task",
    "owner",
    "due_date",
    "priority",
    "status",
]

OPEN_QUESTIONS_COLUMNS: list[str] = [
    "meeting_id",
    "meeting_date",
    "team",
    "open_question",
]


def parse_attendees(attendees_value: Any) -> list[str]:
    """Split semicolon-separated attendee names into a clean list."""
    if attendees_value is None or (isinstance(attendees_value, float) and pd.isna(attendees_value)):
        return []
    return [" ".join(part.strip().split()) for part in str(attendees_value).split(";") if part.strip()]


def load_and_validate_csv(source: Any) -> tuple[pd.DataFrame | None, str | None]:
    """Load a CSV file/buffer and validate required columns, non-emptiness, and dates."""
    try:
        df = pd.read_csv(source, dtype=str, keep_default_na=False)
    except pd.errors.EmptyDataError:
        return None, "The uploaded CSV file is empty."
    except pd.errors.ParserError as exc:
        return None, f"Could not parse CSV file: {exc}"
    except Exception as exc:
        return None, f"Failed to read CSV file: {exc}"

    df.columns = [str(col).strip() for col in df.columns]
    missing_cols = [col for col in REQUIRED_COLUMNS if col not in df.columns]
    if missing_cols:
        return None, (
            "Missing required column(s): "
            + ", ".join(missing_cols)
            + ". Expected columns: "
            + ", ".join(REQUIRED_COLUMNS)
        )

    if df.empty:
        return None, "The CSV contains headers but has 0 meeting rows."

    for col in REQUIRED_COLUMNS:
        df[col] = df[col].astype(str).str.strip()

    # Drop completely blank rows before validating content.
    df = df[df[list(REQUIRED_COLUMNS)].ne("").any(axis=1)].copy()
    if df.empty:
        return None, "The CSV contains only empty rows."

    blank_ids = df["meeting_id"].eq("").sum()
    blank_notes = df["notes"].eq("").sum()
    if blank_ids > 0:
        return None, f"Found {int(blank_ids)} row(s) with an empty 'meeting_id'."
    if blank_notes > 0:
        return None, f"Found {int(blank_notes)} row(s) with empty 'notes'."

    parsed_dates = pd.to_datetime(df["meeting_date"], errors="coerce")
    invalid_date_count = int(parsed_dates.isna().sum())
    if invalid_date_count > 0:
        bad_rows = df.loc[parsed_dates.isna(), "meeting_id"].tolist()[:5]
        return None, (
            f"Found {invalid_date_count} row(s) with invalid 'meeting_date' "
            f"(e.g., {', '.join(bad_rows)}). Use YYYY-MM-DD."
        )

    df["meeting_date_dt"] = parsed_dates.dt.date
    df["meeting_date"] = parsed_dates.dt.strftime("%Y-%m-%d")
    return df.reset_index(drop=True), None


def filter_meetings(
    df: pd.DataFrame,
    selected_teams: list[str] | None = None,
    start_date: date | None = None,
    end_date: date | None = None,
) -> pd.DataFrame:
    """Filter meetings DataFrame by teams and meeting_date range using pandas."""
    if df.empty:
        return df.copy()

    mask = pd.Series(True, index=df.index)
    if selected_teams is not None:
        mask &= df["team"].isin(selected_teams)
    if start_date is not None:
        mask &= df["meeting_date_dt"] >= start_date
    if end_date is not None:
        mask &= df["meeting_date_dt"] <= end_date

    return df.loc[mask].copy().reset_index(drop=True)


def compute_meetings_per_team(df: pd.DataFrame) -> pd.DataFrame:
    """Compute meeting counts per team strictly using pandas."""
    if df.empty:
        return pd.DataFrame(columns=["team", "meeting_count"])

    counts = (
        df.groupby("team", as_index=False)["meeting_id"]
        .count()
        .rename(columns={"meeting_id": "meeting_count"})
        .sort_values(by=["meeting_count", "team"], ascending=[False, True])
        .reset_index(drop=True)
    )
    return counts


def build_action_tracker_df(items: list[dict[str, str]]) -> pd.DataFrame:
    """Build a normalized action tracker DataFrame with guaranteed columns."""
    if not items:
        return pd.DataFrame(columns=TRACKER_COLUMNS)

    df = pd.DataFrame(items)
    for col in TRACKER_COLUMNS:
        if col not in df.columns:
            df[col] = "Open" if col == "status" else ""
    return df[TRACKER_COLUMNS].copy()


def build_open_questions_df(rows: list[dict[str, str]]) -> pd.DataFrame:
    """Build a normalized open questions DataFrame with guaranteed columns."""
    if not rows:
        return pd.DataFrame(columns=OPEN_QUESTIONS_COLUMNS)

    df = pd.DataFrame(rows)
    for col in OPEN_QUESTIONS_COLUMNS:
        if col not in df.columns:
            df[col] = ""
    return df[OPEN_QUESTIONS_COLUMNS].copy()


def filter_action_tracker(
    tracker_df: pd.DataFrame,
    selected_owners: list[str] | None = None,
    due_date_filter: str = "All",
    due_start: date | None = None,
    due_end: date | None = None,
    selected_priorities: list[str] | None = None,
) -> pd.DataFrame:
    """Filter combined action tracker by owner, due date, and priority with pandas."""
    if tracker_df.empty:
        return tracker_df.copy()

    mask = pd.Series(True, index=tracker_df.index)
    if selected_owners is not None:
        mask &= tracker_df["owner"].isin(selected_owners)
    if selected_priorities is not None:
        mask &= tracker_df["priority"].isin(selected_priorities)

    parsed_due = pd.to_datetime(tracker_df["due_date"], errors="coerce").dt.date
    if due_date_filter == "Dated only":
        mask &= parsed_due.notna()
        if due_start is not None:
            mask &= parsed_due >= due_start
        if due_end is not None:
            mask &= parsed_due <= due_end
    elif due_date_filter == "Not stated":
        mask &= tracker_df["due_date"].eq("Not stated")
    elif due_date_filter == "Date range" and (due_start is not None or due_end is not None):
        mask &= parsed_due.notna()
        if due_start is not None:
            mask &= parsed_due >= due_start
        if due_end is not None:
            mask &= parsed_due <= due_end

    return tracker_df.loc[mask].copy().reset_index(drop=True)


def compute_tracker_metrics(
    meetings_df: pd.DataFrame,
    tracker_df: pd.DataFrame,
    open_questions_df: pd.DataFrame,
) -> dict[str, int | float]:
    """Compute all counts, totals, and averages strictly with pandas."""
    total_meetings = int(len(meetings_df))
    total_items = int(len(tracker_df))
    unassigned_count = (
        int(tracker_df["owner"].eq("Unassigned").sum()) if not tracker_df.empty else 0
    )
    not_stated_due_count = (
        int(tracker_df["due_date"].eq("Not stated").sum()) if not tracker_df.empty else 0
    )
    high_priority_count = (
        int(tracker_df["priority"].eq("High").sum()) if not tracker_df.empty else 0
    )
    avg_items_per_meeting = (
        round(float(total_items / total_meetings), 2) if total_meetings > 0 else 0.0
    )
    open_questions_count = int(len(open_questions_df))

    return {
        "total_meetings": total_meetings,
        "total_action_items": total_items,
        "unassigned_count": unassigned_count,
        "not_stated_due_count": not_stated_due_count,
        "high_priority_count": high_priority_count,
        "avg_items_per_meeting": avg_items_per_meeting,
        "open_questions_count": open_questions_count,
    }
