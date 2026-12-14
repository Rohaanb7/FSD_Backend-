"""Python validation for LLM outputs: owners, real dates, priorities, and JSON."""

from __future__ import annotations

import json
import re
from datetime import datetime
from typing import Any

UNASSIGNED_TOKENS = {
    "",
    "unassigned",
    "none",
    "null",
    "n/a",
    "na",
    "tbd",
    "unknown",
    "not stated",
    "not specified",
    "nobody",
    "no one",
}

NOT_STATED_DATE_TOKENS = {
    "",
    "not stated",
    "not specified",
    "none",
    "null",
    "n/a",
    "na",
    "tbd",
    "asap",
    "soon",
    "unknown",
    "unscheduled",
    "no deadline",
}

RELATIVE_DATE_PATTERN = re.compile(
    r"\b(today|tomorrow|yesterday|next|this|coming|later|week|month|year|"
    r"monday|tuesday|wednesday|thursday|friday|saturday|sunday|"
    r"mon|tue|tues|wed|thu|thur|thurs|fri|sat|sun|eod|eow|eom|q[1-4])\b",
    re.IGNORECASE,
)

EXPLICIT_DATE_FORMATS: tuple[str, ...] = (
    "%Y-%m-%d",
    "%Y/%m/%d",
    "%d-%m-%Y",
    "%d/%m/%Y",
    "%m/%d/%Y",
    "%m-%d-%Y",
    "%B %d, %Y",
    "%b %d, %Y",
    "%B %d %Y",
    "%b %d %Y",
    "%d %B %Y",
    "%d %b %Y",
    "%d-%b-%Y",
    "%d-%B-%Y",
)

# Require an explicit 4-digit year and a day/month token so partial dates fail cleanly.
HAS_FOUR_DIGIT_YEAR = re.compile(r"\b\d{4}\b")
PRIORITY_MAP = {
    "high": "High",
    "p0": "High",
    "p1": "High",
    "urgent": "High",
    "medium": "Medium",
    "med": "Medium",
    "normal": "Medium",
    "p2": "Medium",
    "low": "Low",
    "p3": "Low",
}


def strip_markdown_fences(raw_text: str) -> str:
    """Remove optional markdown code fences wrapping an LLM response."""
    cleaned = raw_text.strip()
    if cleaned.startswith("```"):
        cleaned = re.sub(r"^```[a-zA-Z0-9_-]*\s*", "", cleaned)
        cleaned = re.sub(r"\s*```$", "", cleaned)
    return cleaned.strip()


def validate_owner(raw_owner: Any, attendees: list[str]) -> str:
    """Validate an extracted owner against listed attendees; else return 'Unassigned'."""
    if not isinstance(raw_owner, str):
        return "Unassigned"

    candidate = " ".join(raw_owner.strip().split())
    if candidate.lower() in UNASSIGNED_TOKENS:
        return "Unassigned"

    clean_attendees = [" ".join(a.strip().split()) for a in attendees if a and a.strip()]
    if not clean_attendees:
        return "Unassigned"

    exact_lookup = {name.lower(): name for name in clean_attendees}
    if candidate.lower() in exact_lookup:
        return exact_lookup[candidate.lower()]

    # Allow unambiguous first-name match only when exactly one attendee matches.
    first_token = candidate.lower()
    if " " not in first_token:
        matches = [
            name for name in clean_attendees if name.lower().split()[0] == first_token
        ]
        if len(matches) == 1:
            return matches[0]

    return "Unassigned"


def validate_due_date(raw_due_date: Any) -> str:
    """Validate that a due date is a real calendar date; else return 'Not stated'."""
    if not isinstance(raw_due_date, str):
        return "Not stated"

    candidate = " ".join(raw_due_date.strip().split())
    if candidate.lower() in NOT_STATED_DATE_TOKENS:
        return "Not stated"

    if RELATIVE_DATE_PATTERN.search(candidate):
        return "Not stated"

    # Strip ordinal suffixes like "15th" -> "15" before strict format parsing.
    normalized = re.sub(r"\b(\d{1,2})(st|nd|rd|th)\b", r"\1", candidate, flags=re.I)
    if not HAS_FOUR_DIGIT_YEAR.search(normalized):
        return "Not stated"

    for fmt in EXPLICIT_DATE_FORMATS:
        try:
            parsed = datetime.strptime(normalized, fmt)
            return parsed.strftime("%Y-%m-%d")
        except ValueError:
            continue

    return "Not stated"


def validate_priority(raw_priority: Any) -> str:
    """Normalize extracted priority into High, Medium, or Low."""
    if not isinstance(raw_priority, str):
        return "Medium"
    return PRIORITY_MAP.get(raw_priority.strip().lower(), "Medium")


def parse_action_items_response(
    raw_text: str,
    attendees: list[str],
) -> tuple[list[dict[str, str]], str | None]:
    """Parse and validate LLM JSON action items against critical AI rules."""
    cleaned = strip_markdown_fences(raw_text)
    if not cleaned:
        return [], "Model returned an empty response."

    try:
        payload = json.loads(cleaned)
    except json.JSONDecodeError as exc:
        return [], f"Invalid JSON returned by model: {exc.msg}"

    if isinstance(payload, dict) and isinstance(payload.get("action_items"), list):
        payload = payload["action_items"]

    if not isinstance(payload, list):
        return [], "Invalid AI output: expected a JSON array of action items."

    validated_items: list[dict[str, str]] = []
    for entry in payload:
        if not isinstance(entry, dict):
            return [], "Invalid AI output: each action item must be a JSON object."

        task = str(entry.get("task", "")).strip()
        if not task:
            continue

        validated_items.append(
            {
                "task": task,
                "owner": validate_owner(entry.get("owner"), attendees),
                "due_date": validate_due_date(entry.get("due_date")),
                "priority": validate_priority(entry.get("priority")),
            }
        )

    return validated_items, None


def parse_summary_response(raw_text: str) -> tuple[str, str | None]:
    """Validate and normalize a 3-line meeting summary."""
    cleaned = strip_markdown_fences(raw_text)
    lines = [line.strip() for line in cleaned.splitlines() if line.strip()]
    if not lines:
        return "", "Model returned an empty summary."

    if len(lines) >= 3:
        return "\n".join(lines[:3]), None

    while len(lines) < 3:
        lines.append("None noted.")
    return "\n".join(lines), None


def parse_open_questions_response(raw_text: str) -> tuple[list[str], str | None]:
    """Parse and validate JSON list of open questions without an owner."""
    cleaned = strip_markdown_fences(raw_text)
    if not cleaned:
        return [], "Model returned an empty response for open questions."

    try:
        payload = json.loads(cleaned)
    except json.JSONDecodeError as exc:
        return [], f"Invalid JSON for open questions: {exc.msg}"

    if isinstance(payload, dict) and isinstance(payload.get("open_questions"), list):
        payload = payload["open_questions"]

    if not isinstance(payload, list):
        return [], "Invalid AI output: expected a JSON array of open questions."

    questions: list[str] = []
    seen: set[str] = set()
    for item in payload:
        text = str(item).strip() if item is not None else ""
        if text and text.lower() not in seen:
            seen.add(text.lower())
            questions.append(text)

    return questions, None
