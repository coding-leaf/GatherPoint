"""Organizer async plan generation, polling, 0-API swap, and 0-search after-party endpoints."""

from __future__ import annotations

from typing import Any

from fastapi import APIRouter, Depends, Path, Request, Response

from app.routers.sessions import apply_weak_etag
from app.schemas.foundation import ErrorResponse
from app.schemas.party import (
    AfterPartyRequest,
    AfterPartyResponse,
    GeneratePlansRequest,
    GenerationJobResponse,
    PlansResultBundle,
    SwapPlanRequest,
    SwapPlanResponse,
)
from app.services.lifecycle import require_organizer_session
from app.services.planner import PlanningService

router = APIRouter(prefix="/api/v1/sessions/{session_id}", tags=["Planning"])


@router.post(
    "/generate",
    operation_id="startPlanGeneration",
    status_code=202,
    response_model=GenerationJobResponse,
    responses={
        401: {"model": ErrorResponse},
        404: {"model": ErrorResponse},
        409: {"model": ErrorResponse},
        422: {"model": ErrorResponse},
        503: {"model": ErrorResponse},
    },
)
async def start_plan_generation(
    req: GeneratePlansRequest,
    request: Request,
    session_id: str = Path(..., min_length=8, max_length=64),
    session: dict[str, Any] = Depends(require_organizer_session),
) -> GenerationJobResponse:
    """Enqueue async fairness planning job (or deduplicate matching active/succeeded job)."""
    planning_service: PlanningService = request.app.state.planning_service
    return await planning_service.start_generation_job(session, req)


@router.get(
    "/jobs/{job_id}",
    operation_id="getGenerationJob",
    response_model=GenerationJobResponse,
    responses={
        401: {"model": ErrorResponse},
        404: {"model": ErrorResponse},
    },
)
async def get_generation_job(
    request: Request,
    response: Response,
    session_id: str = Path(..., min_length=8, max_length=64),
    job_id: str = Path(..., min_length=8, max_length=64),
    session: dict[str, Any] = Depends(require_organizer_session),
) -> GenerationJobResponse:
    """Poll generation job status and terminal inline result/conflict/error."""
    planning_service: PlanningService = request.app.state.planning_service
    job_resp = await planning_service.get_job_response(session, job_id)
    return apply_weak_etag(request, response, job_resp)


@router.get(
    "/plans",
    operation_id="getSessionPlans",
    response_model=PlansResultBundle,
    responses={
        401: {"model": ErrorResponse},
        404: {"model": ErrorResponse},
    },
)
async def get_session_plans(
    request: Request,
    session_id: str = Path(..., min_length=8, max_length=64),
    session: dict[str, Any] = Depends(require_organizer_session),
) -> PlansResultBundle:
    """Fetch candidate hubs and plans from the latest succeeded generation job."""
    planning_service: PlanningService = request.app.state.planning_service
    return await planning_service.get_session_plans_bundle(session)


@router.post(
    "/plans/{plan_id}/swap",
    operation_id="swapPlanPoi",
    response_model=SwapPlanResponse,
    responses={
        401: {"model": ErrorResponse},
        404: {"model": ErrorResponse},
        409: {"model": ErrorResponse},
        422: {"model": ErrorResponse},
    },
)
async def swap_plan_poi(
    req: SwapPlanRequest,
    request: Request,
    session_id: str = Path(..., min_length=8, max_length=64),
    plan_id: str = Path(..., min_length=8, max_length=64),
    session: dict[str, Any] = Depends(require_organizer_session),
) -> SwapPlanResponse:
    """Swap a single stop from the persisted candidate pool (0 external API calls)."""
    planning_service: PlanningService = request.app.state.planning_service
    return await planning_service.swap_plan_poi(session, plan_id, req)


@router.post(
    "/after-party",
    operation_id="getAfterPartySuggestions",
    response_model=AfterPartyResponse,
    responses={
        401: {"model": ErrorResponse},
        404: {"model": ErrorResponse},
        409: {"model": ErrorResponse},
        422: {"model": ErrorResponse},
    },
)
async def get_after_party_suggestions(
    req: AfterPartyRequest,
    request: Request,
    session_id: str = Path(..., min_length=8, max_length=64),
    session: dict[str, Any] = Depends(require_organizer_session),
) -> AfterPartyResponse:
    """Pure-cache after-party suggestions around the confirmed dining venue (0 Amap search calls)."""
    planning_service: PlanningService = request.app.state.planning_service
    return await planning_service.get_after_party_suggestions(session, req)
