"""Configuration management for GatherPoint (聚点) server."""

from __future__ import annotations

from functools import lru_cache
from pathlib import Path

from pydantic_settings import BaseSettings, SettingsConfigDict

SERVER_DIR = Path(__file__).resolve().parents[1]
REPO_ROOT = SERVER_DIR.parent
DEFAULT_ENV_FILE = SERVER_DIR / ".env"


class Settings(BaseSettings):
    """Runtime settings loaded from environment variables and `server/.env`."""

    model_config = SettingsConfigDict(
        env_file=str(DEFAULT_ENV_FILE),
        env_file_encoding="utf-8",
        extra="ignore",
        case_sensitive=False,
    )

    # Amap Web Service API
    amap_web_key: str = ""
    amap_qps_limit: float = 2.0
    amap_search_monthly_limit: int = 4500
    amap_search_daily_limit: int = 200
    amap_lbs_monthly_limit: int = 120000
    amap_lbs_daily_limit: int = 5000

    # QWeather API (shared quota bucket across all endpoints)
    qweather_api_host: str = ""
    qweather_api_key: str = ""
    qweather_monthly_limit: int = 45000
    qweather_daily_limit: int = 1800

    # DeepSeek OpenAI-compatible LLM (text + native vision)
    llm_base_url: str = "https://api.deepseek.com/v1"
    llm_api_key: str = ""
    llm_model: str = "deepseek-flash"
    llm_chat_daily_limit: int = 500
    llm_vision_daily_limit: int = 100

    # Public URL & dual SQLite paths + session shared album storage
    public_base_url: str = "http://127.0.0.1:8000"
    db_path: str = "data/gatherpoint.db"
    checkpoint_db_path: str = "data/langgraph_checkpoints.db"
    session_photo_dir: str = "data/session_photos"
    session_photo_max_bytes: int = 2 * 1024 * 1024
    session_photo_max_per_session: int = 6
    session_photo_total_quota_bytes: int = 200 * 1024 * 1024

    # Cache / retention TTLs
    poi_cache_days: int = 7
    ai_tag_cache_days: int = 30
    thread_ttl_days: int = 7

    # AI assistant Layer 1 clean history window (trimmed by complete user/assistant pairs only)
    assistant_history_max_turns: int = 30
    assistant_history_max_tokens: int = 16384

    # Server bind
    host: str = "0.0.0.0"
    port: int = 8000

    @staticmethod
    def _resolve_server_path(raw_path: str) -> Path:
        path = Path(raw_path)
        if path.is_absolute():
            return path
        if path.parts and path.parts[0] == "server":
            return (REPO_ROOT / path).resolve()
        return (SERVER_DIR / path).resolve()

    @property
    def resolved_db_path(self) -> Path:
        """Absolute path to the main business SQLite database."""
        return self._resolve_server_path(self.db_path)

    @property
    def resolved_checkpoint_db_path(self) -> Path:
        """Absolute path to the isolated AI checkpoint SQLite database."""
        return self._resolve_server_path(self.checkpoint_db_path)

    @property
    def resolved_session_photo_dir(self) -> Path:
        """Absolute path to persisted session shared-album photos (under server/data)."""
        return self._resolve_server_path(self.session_photo_dir)

    def default_quota_limits(self) -> dict[tuple[str, str], tuple[int, int]]:
        """Map `(provider, quota_bucket)` to `(daily_limit, monthly_limit)`."""
        return {
            ("amap", "search"): (self.amap_search_daily_limit, self.amap_search_monthly_limit),
            ("amap", "lbs"): (self.amap_lbs_daily_limit, self.amap_lbs_monthly_limit),
            ("qweather", "weather"): (self.qweather_daily_limit, self.qweather_monthly_limit),
            ("llm", "chat"): (self.llm_chat_daily_limit, self.llm_chat_daily_limit * 31),
            ("llm", "vision"): (self.llm_vision_daily_limit, self.llm_vision_daily_limit * 31),
        }


@lru_cache(maxsize=1)
def get_settings() -> Settings:
    """Return cached runtime settings instance."""
    return Settings()
