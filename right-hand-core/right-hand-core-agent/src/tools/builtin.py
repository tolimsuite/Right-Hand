"""Built-in agent tools: memory documents, canvas op proposals, and finish."""

from __future__ import annotations

import re
import uuid
from collections.abc import Callable, Mapping
from typing import Any, Protocol

from tools.registry import Tool, ToolRegistry

_OPERATION_TYPE = re.compile(r"^[a-z][a-z0-9_]*\.[a-z][a-z0-9_]*$")
_SESSION_PARAMETERS: dict[str, Any] = {
    "type": "object",
    "properties": {
        "session_id": {"type": "string", "minLength": 1, "description": "Memory session id."},
    },
    "required": ["session_id"],
    "additionalProperties": False,
}


class MemoryDocument(Protocol):
    def read(self) -> str: ...

    def merge_save(self, content: str) -> str: ...


DocTool = Callable[[str], MemoryDocument]


def memory_doc_read_tool(doc_tool: DocTool) -> Tool:
    def handler(args: Mapping[str, Any]) -> dict[str, str]:
        session_id = _required_text(args, "session_id", "memory_doc_read")
        return {"document": doc_tool(session_id).read()}

    return Tool(
        name="memory_doc_read",
        description="Read the memory document owned by the given session.",
        handler=handler,
        parameters=_SESSION_PARAMETERS,
    )


def memory_doc_merge_save_tool(doc_tool: DocTool) -> Tool:
    def handler(args: Mapping[str, Any]) -> dict[str, str]:
        session_id = _required_text(args, "session_id", "memory_doc_merge_save")
        content = _required_content(args, "content", "memory_doc_merge_save")
        return {"document": doc_tool(session_id).merge_save(content)}

    return Tool(
        name="memory_doc_merge_save",
        description="Merge content into the memory document owned by the given session.",
        handler=handler,
        parameters={
            "type": "object",
            "properties": {
                "session_id": {"type": "string", "minLength": 1, "description": "Memory session id."},
                "content": {"type": "string", "minLength": 1, "description": "Markdown to merge."},
            },
            "required": ["session_id", "content"],
            "additionalProperties": False,
        },
    )


def canvas_apply_ops_plan_tool(*, id_factory: Callable[[], str] | None = None) -> Tool:
    next_id = id_factory or (lambda: str(uuid.uuid4()))

    def handler(args: Mapping[str, Any]) -> dict[str, Any]:
        task_id = _required_uuid(args, "task_id", "canvas_apply_ops_plan")
        canvas_id = _required_uuid(args, "canvas_id", "canvas_apply_ops_plan")
        canvas_version = args.get("canvas_version")
        if isinstance(canvas_version, bool) or not isinstance(canvas_version, int) or canvas_version < 0:
            raise ValueError("tool_invalid_args: canvas_apply_ops_plan.canvas_version")
        raw_operations = args.get("operations")
        if not isinstance(raw_operations, list):
            raise ValueError("tool_invalid_args: canvas_apply_ops_plan.operations")
        operations: list[dict[str, Any]] = []
        for index, raw in enumerate(raw_operations, start=1):
            operations.append(
                _proposed_operation(
                    raw,
                    task_id=task_id,
                    canvas_id=canvas_id,
                    canvas_version=canvas_version,
                    index=index,
                    operation_id=next_id(),
                )
            )
        return {"applied": False, "operations": operations}

    return Tool(
        name="canvas_apply_ops_plan",
        description="Propose contract-shaped canvas operations without applying them.",
        handler=handler,
        parameters={
            "type": "object",
            "properties": {
                "task_id": {"type": "string", "description": "Task id (UUID)."},
                "canvas_id": {"type": "string", "description": "Canvas id (UUID)."},
                "canvas_version": {"type": "integer", "minimum": 0},
                "operations": {
                    "type": "array",
                    "minItems": 1,
                    "items": {
                        "type": "object",
                        "properties": {
                            "type": {
                                "type": "string",
                                "pattern": "^[a-z][a-z0-9_]*\\.[a-z][a-z0-9_]*$",
                                "description": "Operation type, for example element.add.",
                            },
                            "params": {"type": "object", "description": "Operation parameters."},
                            "element_id": {
                                "type": "string",
                                "description": "Target element id (UUID) for element operations.",
                            },
                        },
                        "required": ["type"],
                        "additionalProperties": False,
                    },
                },
            },
            "required": ["task_id", "canvas_id", "canvas_version", "operations"],
            "additionalProperties": False,
        },
    )


def finish_tool() -> Tool:
    def handler(args: Mapping[str, Any]) -> dict[str, Any]:
        summary = _required_content(args, "summary", "finish")
        return {"finished": True, "summary": summary}

    return Tool(
        name="finish",
        description="Declare the current agent turn complete with a short summary.",
        handler=handler,
        parameters={
            "type": "object",
            "properties": {
                "summary": {"type": "string", "minLength": 1, "description": "One-line summary."},
            },
            "required": ["summary"],
            "additionalProperties": False,
        },
    )


def default_tools(
    *,
    doc_tool: DocTool | None = None,
    id_factory: Callable[[], str] | None = None,
) -> ToolRegistry:
    registry = ToolRegistry()
    if doc_tool is not None:
        registry.register(memory_doc_read_tool(doc_tool))
        registry.register(memory_doc_merge_save_tool(doc_tool))
    registry.register(canvas_apply_ops_plan_tool(id_factory=id_factory))
    registry.register(finish_tool())
    return registry


def _proposed_operation(
    raw: object,
    *,
    task_id: str,
    canvas_id: str,
    canvas_version: int,
    index: int,
    operation_id: str,
) -> dict[str, Any]:
    if not isinstance(raw, Mapping):
        raise ValueError(f"tool_invalid_args: canvas_apply_ops_plan.operations[{index}]")
    operation_type = raw.get("type")
    if not isinstance(operation_type, str) or not _OPERATION_TYPE.match(operation_type):
        raise ValueError(f"tool_invalid_args: canvas_apply_ops_plan.operations[{index}].type")
    params = raw.get("params", {})
    if not isinstance(params, Mapping):
        raise ValueError(f"tool_invalid_args: canvas_apply_ops_plan.operations[{index}].params")
    target: dict[str, str] = {"canvasId": canvas_id}
    element_id = raw.get("element_id")
    if element_id is not None:
        target["elementId"] = _validate_uuid(element_id, "canvas_apply_ops_plan.element_id")
    return {
        "operationId": operation_id,
        "taskId": task_id,
        "type": operation_type,
        "target": target,
        "params": dict(params),
        "idempotencyKey": f"{task_id}-plan-{index}",
        "canvasVersion": canvas_version,
    }


def _required_text(args: Mapping[str, Any], key: str, tool_name: str) -> str:
    value = args.get(key)
    if not isinstance(value, str) or not value.strip():
        raise ValueError(f"tool_invalid_args: {tool_name}.{key}")
    return value.strip()


def _required_content(args: Mapping[str, Any], key: str, tool_name: str) -> str:
    value = args.get(key)
    if not isinstance(value, str) or not value.strip():
        raise ValueError(f"tool_invalid_args: {tool_name}.{key}")
    return value


def _required_uuid(args: Mapping[str, Any], key: str, tool_name: str) -> str:
    return _validate_uuid(args.get(key), f"{tool_name}.{key}")


def _validate_uuid(value: object, label: str) -> str:
    if not isinstance(value, str):
        raise ValueError(f"tool_invalid_args: {label}")
    try:
        return str(uuid.UUID(value))
    except ValueError as exception:
        raise ValueError(f"tool_invalid_args: {label}") from exception
