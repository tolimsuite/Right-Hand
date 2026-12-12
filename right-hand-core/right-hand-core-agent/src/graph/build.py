"""LangGraph orchestration turning a run request into canvas operations."""

from __future__ import annotations

import asyncio
import json
import logging
import re
import uuid
from collections.abc import Awaitable, Callable, Mapping, Sequence
from functools import lru_cache
from typing import TYPE_CHECKING, Any, NotRequired, TypedDict

from langgraph.graph import END, START, StateGraph
from langgraph.graph.state import CompiledStateGraph

from contracts.agent_api import Operation, RunRequest
from kernel.service import consolidate as kernel_consolidate, recall_context, record_message
from llm.chat import (
    ChatCompletion,
    ToolCall as ModelToolCall,
    complete,
    complete_chat,
    stream_chat,
)
from moderation.gate import check_request
from skills.loader import DEFAULT_SKILL_NAME, DEFAULT_SKILL_VERSION, Skill, load_skill
from steering.apply import apply_steering
from steering.queue import SteerNote
from tools.registry import ToolRegistry, as_openai_tools
from write.extraction import build_llm_extractor

if TYPE_CHECKING:
    from config.settings import Settings
    from sessions.store import SessionStore
    from steering.queue import SessionRunQueue
    from write.extraction import AtomExtractor

_logger = logging.getLogger(__name__)

MAX_OPERATIONS = 3
MAX_TOOL_STEPS = 6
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
    plan_sink: NotRequired[Callable[[str], Awaitable[None]] | None]
    tools: NotRequired[ToolRegistry | None]
    steer_notes: NotRequired[Sequence[SteerNote] | None]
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
        await _emit_plan(state, plan_text)
        return {
            "plan": plan_text,
            "prompt_tokens": state.get("prompt_tokens", 0) + prompt_tokens,
            "completion_tokens": state.get("completion_tokens", 0) + completion_tokens,
        }

    async def agent(state: GraphState) -> dict[str, Any]:
        _raise_if_cancelled(state)
        return await _tool_loop(state, settings)

    def build_operations(state: GraphState) -> dict[str, list[Operation]]:
        _raise_if_cancelled(state)
        proposed = state.get("operations")
        if proposed:
            return {"operations": proposed}
        return {"operations": _operations(state)}

    builder = StateGraph(GraphState)
    builder.add_node("memory_search", memory_search)
    builder.add_node("plan", plan)
    builder.add_node("agent", agent)
    builder.add_node("build_operations", build_operations)
    builder.add_edge(START, "memory_search")
    builder.add_edge("memory_search", "plan")
    builder.add_edge("plan", "agent")
    builder.add_edge("agent", "build_operations")
    builder.add_edge("build_operations", END)
    return builder.compile()


async def run_task(
    request: RunRequest,
    settings: Settings,
    is_cancelled: Callable[[], bool] | None = None,
    on_delta: Callable[[str], Awaitable[None]] | None = None,
    usage_sink: Callable[[int, int], None] | None = None,
    *,
    on_plan: Callable[[str], Awaitable[None]] | None = None,
    tools: ToolRegistry | None = None,
    sessions: SessionStore | None = None,
    steering: SessionRunQueue | None = None,
) -> list[Operation]:
    await check_request(request.prompt, settings)
    skill = _select_skill(request.options or {})
    session_id = str(request.taskId)
    if sessions is not None:
        _open_session(sessions, session_id)
    state: GraphState = {
        "task_id": session_id,
        "canvas_id": str(request.canvasId),
        "canvas_version": request.canvasVersion,
        "prompt": request.prompt,
        "skill_name": skill.name,
        "skill_version": skill.version,
        "skill_body": skill.body,
        "is_cancelled": is_cancelled,
        "delta_sink": on_delta,
        "plan_sink": on_plan,
        "tools": tools,
    }
    if steering is not None:
        notes = steering.drain(session_id)
        if notes:
            state["steer_notes"] = notes
            state.update(apply_steering(state))
    _record_prompt(session_id, request.prompt)
    if sessions is not None:
        sessions.append_message(session_id, "user", request.prompt)
    result = await _compiled_graph(settings).ainvoke(state)
    await asyncio.to_thread(_remember, session_id, result["text"], _configured_extractor(settings))
    if sessions is not None:
        sessions.append_message(session_id, "assistant", result["text"])
    if usage_sink is not None:
        usage_sink(result.get("prompt_tokens", 0), result.get("completion_tokens", 0))
    return result["operations"]


async def _tool_loop(state: GraphState, settings: Settings) -> dict[str, Any]:
    registry = state.get("tools")
    tool_schemas = as_openai_tools(registry.all()) if registry is not None else []
    messages: list[dict[str, Any]] = [{"role": "user", "content": _generate_prompt(state)}]
    prompt_tokens = 0
    completion_tokens = 0
    operations: list[Operation] | None = None
    text = ""
    for _step in range(MAX_TOOL_STEPS):
        _raise_if_cancelled(state)
        completion = await _chat_round(state, messages, settings, tool_schemas)
        prompt_tokens += completion.prompt_tokens
        completion_tokens += completion.completion_tokens
        if not completion.tool_calls:
            text = completion.content.strip()
            break
        messages.append(_assistant_message(completion))
        finished, round_operations = await _run_tool_calls(state, completion, messages, registry)
        if round_operations is not None:
            operations = round_operations
        if finished is not None:
            text = completion.content.strip() or finished
            break
    else:
        raise RuntimeError("agent_tool_step_limit")
    return {
        "text": text,
        "operations": operations,
        "prompt_tokens": state.get("prompt_tokens", 0) + prompt_tokens,
        "completion_tokens": state.get("completion_tokens", 0) + completion_tokens,
    }


async def _chat_round(
    state: GraphState,
    messages: Sequence[Mapping[str, Any]],
    settings: Settings,
    tool_schemas: Sequence[Mapping[str, Any]],
) -> ChatCompletion:
    sink = state.get("delta_sink")
    if sink is None:
        return await complete_chat(messages, settings, tools=tool_schemas)
    return await stream_chat(messages, settings, tools=tool_schemas, on_text=sink)


async def _run_tool_calls(
    state: GraphState,
    completion: ChatCompletion,
    messages: list[dict[str, Any]],
    registry: ToolRegistry | None,
) -> tuple[str | None, list[Operation] | None]:
    finished: str | None = None
    operations: list[Operation] | None = None
    for call in completion.tool_calls:
        _raise_if_cancelled(state)
        payload, failed = await _invoke_tool(call, registry)
        messages.append(_tool_message(call, payload))
        await _emit_plan(state, _tool_progress(call.name, failed))
        if failed:
            continue
        if call.name == "finish":
            finished = str(payload["summary"])
            break
        if call.name == "canvas_apply_ops_plan":
            operations = [Operation.model_validate(item) for item in payload.get("operations", [])]
    return finished, operations


async def _invoke_tool(
    call: ModelToolCall, registry: ToolRegistry | None
) -> tuple[dict[str, Any], bool]:
    if registry is None:
        return {"error": f"tool_not_available: {call.name}"}, True
    try:
        arguments = _tool_arguments(call)
        tool = registry.get(call.name)
        return _tool_payload(await asyncio.to_thread(tool.handler, arguments)), False
    except (LookupError, ValueError) as error:
        # Rejections caused by model output are reported back so the next step can correct itself.
        return {"error": str(error)}, True
    except Exception as error:
        _logger.warning("tool execution failed name=%s error=%s", call.name, type(error).__name__)
        return {"error": "tool_failed"}, True


def _tool_arguments(call: ModelToolCall) -> dict[str, Any]:
    if not call.arguments.strip():
        return {}
    try:
        parsed = json.loads(call.arguments)
    except json.JSONDecodeError as error:
        raise ValueError(f"tool_invalid_arguments: {call.name}") from error
    if not isinstance(parsed, dict):
        raise ValueError(f"tool_invalid_arguments: {call.name}")
    return parsed


def _tool_payload(result: Any) -> dict[str, Any]:
    if isinstance(result, Mapping):
        return dict(result)
    if isinstance(result, str):
        return {"result": result}
    raise ValueError(f"tool_invalid_result: {type(result).__name__}")


def _assistant_message(completion: ChatCompletion) -> dict[str, Any]:
    return {
        "role": "assistant",
        "content": completion.content,
        "tool_calls": [
            {
                "id": call.call_id,
                "type": "function",
                "function": {"name": call.name, "arguments": call.arguments},
            }
            for call in completion.tool_calls
        ],
    }


def _tool_message(call: ModelToolCall, payload: Mapping[str, Any]) -> dict[str, Any]:
    return {
        "role": "tool",
        "tool_call_id": call.call_id,
        "content": json.dumps(payload, ensure_ascii=False, default=str),
    }


def _tool_progress(name: str, failed: bool) -> str:
    return f"tool {name} failed\n" if failed else f"tool {name} done\n"


async def _emit_plan(state: GraphState, text: str) -> None:
    sink = state.get("plan_sink")
    if sink is None or not text:
        return
    await sink(text if text.endswith("\n") else text + "\n")


def _raise_if_cancelled(state: GraphState) -> None:
    cancelled = state.get("is_cancelled")
    if cancelled is not None and cancelled():
        raise RunCancelled()


def _open_session(sessions: SessionStore, session_id: str) -> None:
    sessions.ensure(session_id, title=f"run {session_id[:8]}")
    if sessions.is_stopped(session_id):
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


def _remember(session_id: str, text: str, extractor: AtomExtractor | None) -> None:
    try:
        record_message(session_id, text, role="assistant")
        kernel_consolidate(session_id, extractor=extractor)
    except Exception:
        # Memory is auxiliary: a failed write must not fail an otherwise valid run.
        _logger.warning("memory write skipped sessionId=%s", session_id, exc_info=True)


def _configured_extractor(settings: Settings) -> AtomExtractor | None:
    if settings.inference_base_url is None or settings.inference_api_key is None:
        return None

    def run(prompt: str) -> str:
        # Consolidation runs on a worker thread, so asyncio.run has no serving loop to collide with.
        text, _prompt_tokens, _completion_tokens = asyncio.run(complete(prompt, settings))
        return text

    return build_llm_extractor(run)
