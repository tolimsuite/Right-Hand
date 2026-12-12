"""LangGraph orchestration turning a run request into canvas operations."""

from __future__ import annotations

import logging
import re
import uuid
from collections.abc import Awaitable, Callable
from functools import lru_cache
from typing import TYPE_CHECKING, Any, NotRequired, TypedDict

from langgraph.graph import END, START, StateGraph
from langgraph.graph.state import CompiledStateGraph

from contracts.agent_api import Operation, RunRequest
from kernel.service import consolidate as kernel_consolidate, recall_context, record_message
from llm.chat import complete, stream_complete
from moderation.gate import check_request
from skills.loader import DEFAULT_SKILL_NAME, DEFAULT_SKILL_VERSION, Skill, load_skill

if TYPE_CHECKING:
    from config.settings import Settings

_logger = logging.getLogger(__name__)

MAX_OPERATIONS = 3
ELEMENT_WIDTH = 480.0
ELEMENT_HEIGHT = 120.0
ELEMENT_VERTICAL_GAP = 160.0


class RunCancelled(Exception): ...


class GraphState(TypedDict):
    task_id: str
    canvas_id: str
    canvas_version: int
    prompt: str
    skill_name: str
    skill_version: int
    skill_body: str
    is_cancelled: NotRequired[Callable[[], bool] | None]
    delta_sink: NotRequired[Callable[[str], Awaitable[None]] | None]
    recalled: NotRequired[str]
    system_context: NotRequired[str]
    plan: NotRequired[str]
    text: NotRequired[str]
    operations: NotRequired[list[Operation]]
    prompt_tokens: NotRequired[int]
    completion_tokens: NotRequired[int]


@lru_cache(maxsize=1)
def _compiled_graph(settings: Settings) -> CompiledStateGraph:
    async def memory_search(state: GraphState) -> dict[str, str]:
        _raise_if_cancelled(state)
        session_id = state["task_id"]
        recalled, stable = recall_context(session_id, state["prompt"])
        return {"recalled": recalled, "system_context": stable}

    async def plan(state: GraphState) -> dict[str, str]:
        _raise_if_cancelled(state)
        plan_text, prompt_tokens, completion_tokens = await complete(_plan_prompt(state), settings)
        return {
            "plan": plan_text,
            "prompt_tokens": state.get("prompt_tokens", 0) + prompt_tokens,
            "completion_tokens": state.get("completion_tokens", 0) + completion_tokens,
        }

    async def generate(state: GraphState) -> dict[str, str]:
        _raise_if_cancelled(state)
        sink = state.get("delta_sink")
        if sink is None:
            text, prompt_tokens, completion_tokens = await complete(_generate_prompt(state), settings)
        else:
            text, prompt_tokens, completion_tokens = await stream_complete(
                _generate_prompt(state), settings, sink)
        return {
            "text": text,
            "prompt_tokens": state.get("prompt_tokens", 0) + prompt_tokens,
            "completion_tokens": state.get("completion_tokens", 0) + completion_tokens,
        }

    def build_operations(state: GraphState) -> dict[str, list[Operation]]:
        _raise_if_cancelled(state)
        return {"operations": _operations(state)}

    builder = StateGraph(GraphState)
    builder.add_node("memory_search", memory_search)
    builder.add_node("plan", plan)
    builder.add_node("generate", generate)
    builder.add_node("build_operations", build_operations)
    builder.add_edge(START, "memory_search")
    builder.add_edge("memory_search", "plan")
    builder.add_edge("plan", "generate")
    builder.add_edge("generate", "build_operations")
    builder.add_edge("build_operations", END)
    return builder.compile()


async def run_task(
    request: RunRequest,
    settings: Settings,
    is_cancelled: Callable[[], bool] | None = None,
    on_delta: Callable[[str], Awaitable[None]] | None = None,
    usage_sink: Callable[[int, int], None] | None = None,
) -> list[Operation]:
    await check_request(request.prompt, settings)
    skill = _select_skill(request.options or {})
    state: GraphState = {
        "task_id": str(request.taskId),
        "canvas_id": str(request.canvasId),
        "canvas_version": request.canvasVersion,
        "prompt": request.prompt,
        "skill_name": skill.name,
        "skill_version": skill.version,
        "skill_body": skill.body,
        "is_cancelled": is_cancelled,
        "delta_sink": on_delta,
    }
    _record_prompt(state["task_id"], state["prompt"])
    result = await _compiled_graph(settings).ainvoke(state)
    _remember(state["task_id"], result["text"])
    if usage_sink is not None:
        usage_sink(result.get("prompt_tokens", 0), result.get("completion_tokens", 0))
    return result["operations"]


def _raise_if_cancelled(state: GraphState) -> None:
    cancelled = state.get("is_cancelled")
    if cancelled is not None and cancelled():
        raise RunCancelled()


def _select_skill(options: dict[str, Any]) -> Skill:
    name = options.get("skillName")
    if not isinstance(name, str) or not name:
        name = DEFAULT_SKILL_NAME
    raw_version = options.get("skillVersion")
    version: int | None
    if raw_version is None:
        version = DEFAULT_SKILL_VERSION if name == DEFAULT_SKILL_NAME else None
    else:
        try:
            version = int(raw_version)
        except (TypeError, ValueError) as exception:
            raise ValueError(f"invalid_skill_version: {raw_version!r}") from exception
    return load_skill(name, version)


def _plan_prompt(state: GraphState) -> str:
    sections = _context_sections(state)
    sections.append(
        "Plan one to three storyboard beats that answer the request. "
        "Keep each beat short enough to become one canvas text element."
    )
    return "\n\n".join(sections)


def _generate_prompt(state: GraphState) -> str:
    sections = _context_sections(state)
    sections.append(f"# Plan\n{state['plan']}")
    sections.append("Write the final answer as one to three plain paragraphs, one paragraph per beat.")
    return "\n\n".join(sections)


def _context_sections(state: GraphState) -> list[str]:
    sections = [
        f"# Skill {state['skill_name']}@{state['skill_version']}",
        state["skill_body"],
    ]
    if state["system_context"]:
        sections.append(f"# Persistent memory\n{state['system_context']}")
    if state["recalled"]:
        sections.append(f"# Recalled memory\n{state['recalled']}")
    sections.append(f"# Request\n{state['prompt']}")
    return sections


def _operations(state: GraphState) -> list[Operation]:
    operations: list[Operation] = []
    for index, paragraph in enumerate(_paragraphs(state["text"]), start=1):
        operations.append(
            Operation.model_validate(
                {
                    "operationId": str(uuid.uuid4()),
                    "taskId": state["task_id"],
                    "type": "element.add",
                    "target": {"canvasId": state["canvas_id"]},
                    "params": {
                        "node": {
                            "id": str(uuid.uuid4()),
                            "type": "text",
                            "x": 0.0,
                            "y": (index - 1) * ELEMENT_VERTICAL_GAP,
                            "width": ELEMENT_WIDTH,
                            "height": ELEMENT_HEIGHT,
                            "data": {"content": paragraph},
                        }
                    },
                    "idempotencyKey": f"{state['task_id']}-op-{index}",
                    "canvasVersion": state["canvas_version"],
                }
            )
        )
    return operations


def _paragraphs(text: str) -> list[str]:
    paragraphs = [part.strip() for part in re.split(r"\n\s*\n", text) if part.strip()]
    if not paragraphs:
        raise RuntimeError("agent_empty_generation")
    if len(paragraphs) <= MAX_OPERATIONS:
        return paragraphs
    return [*paragraphs[: MAX_OPERATIONS - 1], "\n\n".join(paragraphs[MAX_OPERATIONS - 1 :])]


def _record_prompt(session_id: str, text: str) -> None:
    try:
        record_message(session_id, text, role="user")
    except Exception:
        # Memory is auxiliary: a failed write must not fail an otherwise valid run.
        _logger.warning("memory prompt write skipped sessionId=%s", session_id, exc_info=True)


def _remember(session_id: str, text: str) -> None:
    try:
        record_message(session_id, text, role="assistant")
        kernel_consolidate(session_id)
    except Exception:
        # Memory is auxiliary: a failed write must not fail an otherwise valid run.
        _logger.warning("memory write skipped sessionId=%s", session_id, exc_info=True)
