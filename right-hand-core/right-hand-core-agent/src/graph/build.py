"""LangGraph orchestration turning a run request into canvas operations."""

from __future__ import annotations

import uuid
from functools import lru_cache
from typing import TYPE_CHECKING, NotRequired, TypedDict

from langgraph.graph import END, START, StateGraph
from langgraph.graph.state import CompiledStateGraph

from contracts.agent_api import Operation, RunRequest
from llm.chat import complete

if TYPE_CHECKING:
    from config.settings import Settings


class GraphState(TypedDict):
    task_id: str
    canvas_id: str
    canvas_version: int
    prompt: str
    text: NotRequired[str]


@lru_cache(maxsize=1)
def _compiled_graph(settings: Settings) -> CompiledStateGraph:
    async def generate(state: GraphState) -> dict[str, str]:
        text, _, _ = await complete(state["prompt"], settings)
        return {"text": text}

    builder = StateGraph(GraphState)
    builder.add_node("generate", generate)
    builder.add_edge(START, "generate")
    builder.add_edge("generate", END)
    return builder.compile()


async def run_task(request: RunRequest, settings: Settings) -> list[Operation]:
    state: GraphState = {
        "task_id": str(request.taskId),
        "canvas_id": str(request.canvasId),
        "canvas_version": request.canvasVersion,
        "prompt": request.prompt,
    }
    result = await _compiled_graph(settings).ainvoke(state)
    operation = Operation.model_validate(
        {
            "operationId": str(uuid.uuid4()),
            "taskId": request.taskId,
            "type": "element.add",
            "target": {"canvasId": request.canvasId},
            "params": {
                "node": {
                    "type": "text",
                    "x": 0,
                    "y": 0,
                    "width": 480,
                    "height": 120,
                    "data": {"content": result["text"]},
                }
            },
            "idempotencyKey": f"{request.taskId}-op-1",
            "canvasVersion": request.canvasVersion,
        }
    )
    return [operation]
