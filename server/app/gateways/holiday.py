"""Local offline Chinese holiday / makeup-workday helper backed by chinesecalendar."""

from __future__ import annotations

from datetime import date, datetime, timedelta, timezone
from typing import Any

_BEIJING_TZ = timezone(timedelta(hours=8))

_WEEKDAY_LABELS = ("周一", "周二", "周三", "周四", "周五", "周六", "周日")

_HOLIDAY_ZH_MAP: dict[str, str] = {
    "New Year's Day": "元旦",
    "Spring Festival": "春节",
    "Tomb-sweeping Day": "清明节",
    "Labour Day": "劳动节",
    "Dragon Boat Festival": "端午节",
    "Mid-autumn Festival": "中秋节",
    "National Day": "国庆节",
    "Anti-Fascist 70th Day": "抗战胜利纪念日",
}


def _localize_holiday_name(raw_name: Any) -> str | None:
    if not raw_name:
        return None
    name = str(raw_name).strip()
    if not name:
        return None
    return _HOLIDAY_ZH_MAP.get(name, name)


def _build_badge(
    target_date: date,
    weekday_label: str,
    is_workday: bool,
    is_holiday: bool,
    is_in_lieu: bool,
    holiday_name: str | None,
    chinese_calendar: Any,
) -> str:
    if is_holiday and holiday_name:
        return f"{holiday_name}假期"
    if is_in_lieu or (target_date.weekday() >= 5 and is_workday):
        return f"{weekday_label}调休上班"

    tomorrow = target_date + timedelta(days=1)
    try:
        tom_workday, tom_raw_name = chinese_calendar.get_holiday_detail(tomorrow)
        tom_name = _localize_holiday_name(tom_raw_name)
        tom_is_holiday = chinese_calendar.is_holiday(tomorrow)
        tom_is_in_lieu = bool(
            hasattr(chinese_calendar, "is_in_lieu") and chinese_calendar.is_in_lieu(tomorrow)
        )
        if tomorrow.weekday() >= 5 and (not tom_is_holiday or tom_is_in_lieu):
            return "明日调休上班"
        if tom_is_holiday and tom_name:
            return f"明日{tom_name}"
        if tom_is_holiday and not tom_workday:
            return "明日正常休"
        return "明日正常上班"
    except Exception:
        return "明日正常休" if tomorrow.weekday() >= 5 else "明日正常上班"


def get_holiday_status(
    target_date: date | None = None,
) -> tuple[dict[str, Any] | None, list[str]]:
    """Return HolidayInfo-compatible dict computed locally (0 external API quota)."""
    day = target_date or datetime.now(_BEIJING_TZ).date()
    weekday_label = _WEEKDAY_LABELS[day.weekday()]
    try:
        import chinese_calendar  # type: ignore[import-untyped]

        is_hol = bool(chinese_calendar.is_holiday(day))
        is_work = bool(chinese_calendar.is_workday(day))
        is_lieu = bool(
            hasattr(chinese_calendar, "is_in_lieu") and chinese_calendar.is_in_lieu(day)
        )
        _, raw_name = chinese_calendar.get_holiday_detail(day)
        holiday_name = _localize_holiday_name(raw_name)
        # For normal weekends where get_holiday_detail returns None, keep holiday_name=None.
        badge_text = _build_badge(
            target_date=day,
            weekday_label=weekday_label,
            is_workday=is_work,
            is_holiday=is_hol,
            is_in_lieu=is_lieu,
            holiday_name=holiday_name,
            chinese_calendar=chinese_calendar,
        )
        return (
            {
                "date": day.isoformat(),
                "weekday_label": weekday_label,
                "holiday_name": holiday_name,
                "badge_text": badge_text,
                "is_workday": is_work,
                "is_holiday": is_hol,
                "is_in_lieu": is_lieu,
            },
            [],
        )
    except Exception:
        return None, ["HOLIDAY_DATA_UNAVAILABLE"]


def get_upcoming_14d_windows(
    start_date: date | None = None,
    days: int = 14,
) -> list[dict[str, Any]]:
    """Return noteworthy upcoming days (holidays, weekends, makeup workdays) within [0, days).

    100% local offline calculation backed by chinesecalendar (0 external API quota).
    """
    base = start_date or datetime.now(_BEIJING_TZ).date()
    horizon = max(1, min(days, 31))
    try:
        import chinese_calendar  # type: ignore[import-untyped]
    except Exception:
        chinese_calendar = None

    windows: list[dict[str, Any]] = []
    for offset in range(horizon):
        day = base + timedelta(days=offset)
        weekday_label = _WEEKDAY_LABELS[day.weekday()]
        if chinese_calendar is not None:
            try:
                is_hol = bool(chinese_calendar.is_holiday(day))
                is_work = bool(chinese_calendar.is_workday(day))
                is_lieu = bool(
                    hasattr(chinese_calendar, "is_in_lieu") and chinese_calendar.is_in_lieu(day)
                )
                _, raw_name = chinese_calendar.get_holiday_detail(day)
                holiday_name = _localize_holiday_name(raw_name)
            except Exception:
                is_hol = day.weekday() >= 5
                is_work = not is_hol
                is_lieu = False
                holiday_name = None
        else:
            is_hol = day.weekday() >= 5
            is_work = not is_hol
            is_lieu = False
            holiday_name = None

        # Note: chinesecalendar.is_in_lieu(day) is True for swapped-in HOLIDAYS (e.g. 2026-01-02),
        # NOT weekend makeup workdays (which have weekday >= 5, is_holiday=False, is_workday=True).
        is_makeup = bool((not is_hol) and day.weekday() >= 5 and is_work)
        if is_hol:
            label = f"{holiday_name}假期" if holiday_name else "周末正常休"
        elif is_makeup:
            label = "调休上班"
        else:
            continue

        windows.append(
            {
                "date": day.isoformat(),
                "weekday_label": weekday_label,
                "label": label,
                "is_holiday": is_hol,
                "is_makeup_workday": is_makeup,
                "days_from_today": offset,
            }
        )
    return windows
