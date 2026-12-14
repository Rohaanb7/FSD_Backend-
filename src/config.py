"""Configuration, secret resolution, and prompt loading helpers."""

from __future__ import annotations

import os
from pathlib import Path

from dotenv import load_dotenv

PROJECT_ROOT = Path(__file__).resolve().parent.parent
DATA_DIR = PROJECT_ROOT / "data"
PROMPTS_DIR = PROJECT_ROOT / "prompts"
SAMPLE_CSV_PATH = DATA_DIR / "meeting_notes.csv"

REQUIRED_COLUMNS: tuple[str, ...] = (
    "meeting_id",
    "meeting_date",
    "team",
    "attendees",
    "notes",
)

DEFAULT_MODEL = "openai/gpt-oss-120b"
SUPPORTED_MODELS: tuple[str, ...] = (
    "openai/gpt-oss-120b",
    "qwen/qwen3.8-27b",
    "openai/gpt-oss-20b",
)


def get_groq_api_key() -> str:
    """Resolve GROQ_API_KEY from Streamlit secrets or environment/.env without failing."""
    try:
        import streamlit as st

        secret_value = st.secrets.get("GROQ_API_KEY", "")
        if isinstance(secret_value, str) and secret_value.strip():
            return secret_value.strip()
    except Exception:
        pass

    load_dotenv(dotenv_path=PROJECT_ROOT / ".env", override=False)
    return os.getenv("GROQ_API_KEY", "").strip()


def get_default_model() -> str:
    """Resolve the default Groq model from environment/.env or fallback."""
    load_dotenv(dotenv_path=PROJECT_ROOT / ".env", override=False)
    env_model = os.getenv("GROQ_MODEL", "").strip()
    return env_model or DEFAULT_MODEL


def load_prompt(prompt_name: str) -> str:
    """Load a prompt template from the prompts/ directory."""
    prompt_path = PROMPTS_DIR / f"{prompt_name}.txt"
    if not prompt_path.exists():
        raise FileNotFoundError(f"Prompt template not found: {prompt_path}")
    return prompt_path.read_text(encoding="utf-8")
