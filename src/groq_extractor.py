"""Groq API extraction service sending only required per-meeting fields."""

from __future__ import annotations

from dataclasses import dataclass, field
from typing import Any, Callable

from groq import APIConnectionError, APIError, AuthenticationError, Groq, RateLimitError

from src.config import DEFAULT_MODEL, load_prompt
from src.data_handler import parse_attendees
from src.validators import (
    parse_action_items_response,
    parse_open_questions_response,
    parse_summary_response,
)


@dataclass
class ExtractionResult:
    """Structured result across a batch of analyzed meetings."""

    action_items: list[dict[str, str]] = field(default_factory=list)
    summaries: list[dict[str, str]] = field(default_factory=list)
    open_questions: list[dict[str, str]] = field(default_factory=list)
    errors: list[str] = field(default_factory=list)
    fatal_error: str | None = None


def _call_groq_chat(
    client: Groq,
    prompt: str,
    model: str,
    temperature: float = 0.0,
) -> tuple[str | None, str | None, bool]:
    """Call Groq chat completions API and classify transient vs fatal errors.

    Returns:
        (response_text, error_message, is_fatal)
    """
    try:
        completion = client.chat.completions.create(
            model=model,
            messages=[{"role": "user", "content": prompt}],
            temperature=temperature,
        )
        content = completion.choices[0].message.content if completion.choices else ""
        if not content or not content.strip():
            return None, "Groq API returned an empty completion.", False
        return content, None, False
    except AuthenticationError:
        return (
            None,
            "Authentication failed: check that GROQ_API_KEY is valid in .env or Streamlit Secrets.",
            True,
        )
    except RateLimitError:
        return None, "Groq API rate limit reached. Please wait briefly and try again.", False
    except APIConnectionError:
        return None, "Network error while connecting to the Groq API.", False
    except APIError as exc:
        return None, f"Groq API error: {exc}", False
    except Exception as exc:
        return None, f"Unexpected error calling Groq API: {exc}", False


def extract_action_items_for_meeting(
    client: Groq,
    meeting_row: dict[str, Any],
    model: str = DEFAULT_MODEL,
) -> tuple[list[dict[str, str]], str | None, bool]:
    """Extract and validate action items for one meeting row."""
    template = load_prompt("extract_action_items")
    prompt = template.format(
        meeting_date=meeting_row["meeting_date"],
        attendees=meeting_row["attendees"],
        notes=meeting_row["notes"],
    )
    raw_text, api_error, is_fatal = _call_groq_chat(client, prompt, model=model)
    if api_error:
        return [], api_error, is_fatal

    attendees = parse_attendees(meeting_row["attendees"])
    items, parse_error = parse_action_items_response(raw_text or "", attendees)
    if parse_error:
        return [], parse_error, False

    enriched = [
        {
            "meeting_id": str(meeting_row["meeting_id"]),
            "meeting_date": str(meeting_row["meeting_date"]),
            "team": str(meeting_row["team"]),
            "task": item["task"],
            "owner": item["owner"],
            "due_date": item["due_date"],
            "priority": item["priority"],
            "status": "Open",
        }
        for item in items
    ]
    return enriched, None, False


def summarize_single_meeting(
    client: Groq,
    meeting_row: dict[str, Any],
    model: str = DEFAULT_MODEL,
) -> tuple[str, str | None, bool]:
    """Generate a 3-line summary for one meeting row."""
    template = load_prompt("summarize_meeting")
    prompt = template.format(
        meeting_id=meeting_row["meeting_id"],
        meeting_date=meeting_row["meeting_date"],
        team=meeting_row["team"],
        notes=meeting_row["notes"],
    )
    raw_text, api_error, is_fatal = _call_groq_chat(client, prompt, model=model)
    if api_error:
        return "", api_error, is_fatal

    summary, parse_error = parse_summary_response(raw_text or "")
    return summary, parse_error, False


def detect_open_questions_for_meeting(
    client: Groq,
    meeting_row: dict[str, Any],
    model: str = DEFAULT_MODEL,
) -> tuple[list[str], str | None, bool]:
    """Detect ownerless open questions for one meeting row."""
    template = load_prompt("detect_open_questions")
    prompt = template.format(
        attendees=meeting_row["attendees"],
        notes=meeting_row["notes"],
    )
    raw_text, api_error, is_fatal = _call_groq_chat(client, prompt, model=model)
    if api_error:
        return [], api_error, is_fatal

    questions, parse_error = parse_open_questions_response(raw_text or "")
    return questions, parse_error, False


def analyze_meetings(
    meetings_df: Any,
    api_key: str,
    model: str = DEFAULT_MODEL,
    progress_callback: Callable[[int, int, str], None] | None = None,
) -> ExtractionResult:
    """Run all three Groq extractions row-by-row over the filtered meetings DataFrame."""
    result = ExtractionResult()
    if not api_key or not api_key.strip():
        result.fatal_error = (
            "GROQ_API_KEY is missing. Add it to .env or Streamlit Secrets before running extraction."
        )
        return result

    if meetings_df is None or meetings_df.empty:
        result.fatal_error = "No meetings available to analyze."
        return result

    client = Groq(api_key=api_key.strip())
    rows = meetings_df.to_dict(orient="records")
    total = len(rows)

    for idx, row in enumerate(rows, start=1):
        meeting_id = str(row["meeting_id"])
        if progress_callback:
            progress_callback(idx, total, meeting_id)

        items, err, is_fatal = extract_action_items_for_meeting(client, row, model=model)
        if is_fatal:
            result.fatal_error = err
            return result
        if err:
            result.errors.append(f"{meeting_id} (action items): {err}")
        else:
            result.action_items.extend(items)

        summary, err, is_fatal = summarize_single_meeting(client, row, model=model)
        if is_fatal:
            result.fatal_error = err
            return result
        if err:
            result.errors.append(f"{meeting_id} (summary): {err}")
        else:
            result.summaries.append(
                {
                    "meeting_id": meeting_id,
                    "meeting_date": str(row["meeting_date"]),
                    "team": str(row["team"]),
                    "summary": summary,
                }
            )

        questions, err, is_fatal = detect_open_questions_for_meeting(client, row, model=model)
        if is_fatal:
            result.fatal_error = err
            return result
        if err:
            result.errors.append(f"{meeting_id} (open questions): {err}")
        else:
            for question in questions:
                result.open_questions.append(
                    {
                        "meeting_id": meeting_id,
                        "meeting_date": str(row["meeting_date"]),
                        "team": str(row["team"]),
                        "open_question": question,
                    }
                )

    return result
