"""Unit tests for AI-34 CSV validation, pandas filters, Python AI validators, and Groq pipeline."""

from __future__ import annotations

import io
import unittest
from datetime import date
from unittest.mock import MagicMock, patch

from src.config import SAMPLE_CSV_PATH, load_prompt
from src.data_handler import (
    build_action_tracker_df,
    build_open_questions_df,
    compute_meetings_per_team,
    compute_tracker_metrics,
    filter_action_tracker,
    filter_meetings,
    load_and_validate_csv,
    parse_attendees,
)
from src.groq_extractor import analyze_meetings
from src.validators import (
    parse_action_items_response,
    parse_open_questions_response,
    parse_summary_response,
    validate_due_date,
    validate_owner,
    validate_priority,
)


class TestDataHandler(unittest.TestCase):
    """Verify CSV loading, validation, and pandas analytics."""

    def test_sample_csv_has_at_least_30_valid_rows(self) -> None:
        df, err = load_and_validate_csv(SAMPLE_CSV_PATH)
        self.assertIsNone(err)
        self.assertIsNotNone(df)
        self.assertGreaterEqual(len(df), 30)

    def test_empty_csv_returns_clear_error(self) -> None:
        df, err = load_and_validate_csv(io.StringIO(""))
        self.assertIsNone(df)
        self.assertIn("empty", err.lower())

    def test_missing_required_columns_returns_clear_error(self) -> None:
        csv_data = io.StringIO("meeting_id,team,notes\nMTG-1,Engineering,Test note\n")
        df, err = load_and_validate_csv(csv_data)
        self.assertIsNone(df)
        self.assertIn("meeting_date", err)
        self.assertIn("attendees", err)

    def test_invalid_meeting_date_returns_error(self) -> None:
        csv_data = io.StringIO(
            "meeting_id,meeting_date,team,attendees,notes\n"
            "MTG-1,not-a-date,Engineering,Aarav Mehta,Notes here\n"
        )
        df, err = load_and_validate_csv(csv_data)
        self.assertIsNone(df)
        self.assertIn("invalid 'meeting_date'", err.lower())

    def test_pandas_team_counts_and_filters(self) -> None:
        df, err = load_and_validate_csv(SAMPLE_CSV_PATH)
        self.assertIsNone(err)
        counts = compute_meetings_per_team(df)
        self.assertEqual(int(counts["meeting_count"].sum()), len(df))

        filtered = filter_meetings(
            df,
            selected_teams=["Engineering", "QA"],
            start_date=date(2026, 10, 1),
            end_date=date(2026, 10, 20),
        )
        self.assertTrue(set(filtered["team"]).issubset({"Engineering", "QA"}))
        self.assertTrue((filtered["meeting_date_dt"] >= date(2026, 10, 1)).all())
        self.assertTrue((filtered["meeting_date_dt"] <= date(2026, 10, 20)).all())

    def test_tracker_filters_and_pandas_metrics(self) -> None:
        df, _ = load_and_validate_csv(SAMPLE_CSV_PATH)
        items = [
            {
                "meeting_id": "MTG-001",
                "meeting_date": "2026-10-01",
                "team": "Engineering",
                "task": "Add Redis caching",
                "owner": "Aarav Mehta",
                "due_date": "2026-10-09",
                "priority": "High",
                "status": "Open",
            },
            {
                "meeting_id": "MTG-002",
                "meeting_date": "2026-10-02",
                "team": "Product",
                "task": "Schedule calls",
                "owner": "Unassigned",
                "due_date": "Not stated",
                "priority": "Medium",
                "status": "Open",
            },
        ]
        tracker_df = build_action_tracker_df(items)
        oq_df = build_open_questions_df(
            [
                {
                    "meeting_id": "MTG-001",
                    "meeting_date": "2026-10-01",
                    "team": "Engineering",
                    "open_question": "Should we use read replicas?",
                }
            ]
        )

        dated_only = filter_action_tracker(tracker_df, due_date_filter="Dated only")
        self.assertEqual(len(dated_only), 1)
        self.assertEqual(dated_only.iloc[0]["owner"], "Aarav Mehta")

        not_stated = filter_action_tracker(tracker_df, due_date_filter="Not stated")
        self.assertEqual(len(not_stated), 1)
        self.assertEqual(not_stated.iloc[0]["owner"], "Unassigned")

        metrics = compute_tracker_metrics(df.head(2), tracker_df, oq_df)
        self.assertEqual(metrics["total_meetings"], 2)
        self.assertEqual(metrics["total_action_items"], 2)
        self.assertEqual(metrics["unassigned_count"], 1)
        self.assertEqual(metrics["not_stated_due_count"], 1)
        self.assertEqual(metrics["high_priority_count"], 1)
        self.assertEqual(metrics["avg_items_per_meeting"], 1.0)
        self.assertEqual(metrics["open_questions_count"], 1)


class TestValidators(unittest.TestCase):
    """Verify critical AI rules: owner validation, real date parsing, and JSON parsing."""

    def test_validate_owner_listed_and_unlisted(self) -> None:
        attendees = parse_attendees("Aarav Mehta; Priya Nair; Priya Sharma")
        self.assertEqual(validate_owner("aarav mehta", attendees), "Aarav Mehta")
        self.assertEqual(validate_owner("Aarav", attendees), "Aarav Mehta")
        # Ambiguous first name must not guess between Priya Nair and Priya Sharma.
        self.assertEqual(validate_owner("Priya", attendees), "Unassigned")
        self.assertEqual(validate_owner("Rahul Verma", attendees), "Unassigned")
        self.assertEqual(validate_owner("", attendees), "Unassigned")

    def test_validate_due_date_accepts_real_dates_and_rejects_relative_dates(self) -> None:
        self.assertEqual(validate_due_date("2026-10-16"), "2026-10-16")
        self.assertEqual(validate_due_date("October 10, 2026"), "2026-10-10")
        self.assertEqual(validate_due_date("15 Oct 2026"), "2026-10-15")
        self.assertEqual(validate_due_date("next Friday"), "Not stated")
        self.assertEqual(validate_due_date("Friday"), "Not stated")
        self.assertEqual(validate_due_date("tomorrow"), "Not stated")
        self.assertEqual(validate_due_date("end of next week"), "Not stated")
        self.assertEqual(validate_due_date("2026-02-30"), "Not stated")
        self.assertEqual(validate_due_date("ASAP"), "Not stated")

    def test_validate_priority(self) -> None:
        self.assertEqual(validate_priority("high"), "High")
        self.assertEqual(validate_priority("P1"), "High")
        self.assertEqual(validate_priority("low"), "Low")
        self.assertEqual(validate_priority("unknown"), "Medium")

    def test_parse_action_items_handles_fences_and_invalid_json(self) -> None:
        attendees = ["Kavya Iyer", "Siddharth Rao"]
        fenced = (
            "```json\n"
            '[{"task": "Schedule calls", "owner": "Siddharth Rao", '
            '"due_date": "next Friday", "priority": "Medium"}, '
            '{"task": "Check billing", "owner": "Outsider", '
            '"due_date": "2026-10-18", "priority": "High"}]\n'
            "```"
        )
        items, err = parse_action_items_response(fenced, attendees)
        self.assertIsNone(err)
        self.assertEqual(len(items), 2)
        self.assertEqual(items[0]["due_date"], "Not stated")
        self.assertEqual(items[1]["owner"], "Unassigned")
        self.assertEqual(items[1]["due_date"], "2026-10-18")

        bad_items, bad_err = parse_action_items_response("Not valid json", attendees)
        self.assertEqual(bad_items, [])
        self.assertIn("Invalid JSON", bad_err)

    def test_parse_empty_no_decisions_array(self) -> None:
        items, err = parse_action_items_response("[]", ["Aarav Mehta"])
        self.assertIsNone(err)
        self.assertEqual(items, [])

    def test_parse_summary_and_open_questions(self) -> None:
        summary, err = parse_summary_response("Line 1\nLine 2\nLine 3\nExtra line")
        self.assertIsNone(err)
        self.assertEqual(len(summary.splitlines()), 3)

        questions, q_err = parse_open_questions_response('["Who owns Safari?", "Who owns Safari?"]')
        self.assertIsNone(q_err)
        self.assertEqual(questions, ["Who owns Safari?"])


class TestGroqPipeline(unittest.TestCase):
    """Verify prompt scoping, error handling, and 10+ input cases with mocked Groq client."""

    def test_prompt_templates_exist(self) -> None:
        for name in (
            "extract_action_items",
            "extract_action_items_v1",
            "summarize_meeting",
            "detect_open_questions",
        ):
            self.assertTrue(load_prompt(name).strip())

    def test_missing_api_key_returns_fatal_error(self) -> None:
        df, _ = load_and_validate_csv(SAMPLE_CSV_PATH)
        result = analyze_meetings(df.head(1), api_key="")
        self.assertIsNotNone(result.fatal_error)
        self.assertIn("GROQ_API_KEY", result.fatal_error)

    @patch("src.groq_extractor.Groq")
    def test_10_meeting_inputs_end_to_end_and_prompt_scoping(self, mock_groq_cls: MagicMock) -> None:
        """Run 10 rows from sample CSV verifying per-row scoping and validation."""
        df, _ = load_and_validate_csv(SAMPLE_CSV_PATH)
        sample_10 = df.head(10).copy()

        mock_client = MagicMock()
        mock_groq_cls.return_value = mock_client

        prompts_sent: list[str] = []

        def fake_create(*, model: str, messages: list[dict[str, str]], temperature: float):
            prompt_text = messages[0]["content"]
            prompts_sent.append(prompt_text)

            resp = MagicMock()
            msg = MagicMock()
            if "Extract ONLY explicit action items" in prompt_text:
                if "No formal decisions were made" in prompt_text:
                    msg.content = "[]"
                elif "next Friday" in prompt_text:
                    msg.content = (
                        '[{"task": "Schedule three user feedback calls", '
                        '"owner": "Siddharth Rao", "due_date": "next Friday", "priority": "Medium"}]'
                    )
                elif "Vikram might check analytics permissions" in prompt_text:
                    msg.content = (
                        '[{"task": "Check analytics permissions", '
                        '"owner": "Vikram", "due_date": "2026-10-16", "priority": "Low"}]'
                    )
                else:
                    msg.content = (
                        '[{"task": "Complete assigned follow-up", '
                        '"owner": "Aarav Mehta", "due_date": "2026-10-12", "priority": "High"}]'
                    )
            elif "3-line summary" in prompt_text:
                msg.content = "Discussed team topic.\nReviewed key updates.\nPending open questions noted."
            else:
                msg.content = '["Which team owns the unresolved item?"]'

            resp.choices = [MagicMock(message=msg)]
            return resp

        mock_client.chat.completions.create.side_effect = fake_create

        result = analyze_meetings(sample_10, api_key="test-key-not-real")
        self.assertIsNone(result.fatal_error)
        self.assertEqual(result.errors, [])
        self.assertEqual(len(result.summaries), 10)
        self.assertEqual(len(result.open_questions), 10)
        # Ensure MTG-006 (no decisions) produced 0 items, and relative/unlisted items were sanitized.
        self.assertFalse(any(item["meeting_id"] == "MTG-006" for item in result.action_items))
        mtg2_items = [i for i in result.action_items if i["meeting_id"] == "MTG-002"]
        self.assertEqual(mtg2_items[0]["due_date"], "Not stated")
        mtg7_items = [i for i in result.action_items if i["meeting_id"] == "MTG-007"]
        self.assertEqual(mtg7_items[0]["owner"], "Unassigned")

        # Verify each prompt only contains a single meeting's context, never the whole CSV.
        self.assertEqual(len(prompts_sent), 30)
        for p in prompts_sent:
            self.assertNotIn("MTG-001,2026-10-01,Engineering", p)


if __name__ == "__main__":
    unittest.main()
