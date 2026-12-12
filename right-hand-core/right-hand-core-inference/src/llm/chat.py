"""Chat completion gateway for OpenAI-compatible inference APIs."""

from __future__ import annotations

import json
from collections.abc import Awaitable, Callable, Mapping, Sequence
from dataclasses import dataclass, field
from typing import TYPE_CHECKING, Any

import httpx

if TYPE_CHECKING:
    from config.settings import Settings

Message = Mapping[str, Any]
ToolSchema = Mapping[str, Any]
TextSink = Callable[[str], Awaitable[None]]


class InferenceNotConfigured(RuntimeError):

    def __init__(self) -> None:
        super().__init__("inference_not_configured")


class InferenceProtocolError(RuntimeError):
    pass


@dataclass(frozen=True, slots=True)
class ToolCall:
    call_id: str
    name: str
    arguments: str


@dataclass(frozen=True, slots=True)
class ChatCompletion:
    content: str
    tool_calls: tuple[ToolCall, ...] = ()
    prompt_tokens: int = 0
    completion_tokens: int = 0


@dataclass(slots=True)
class _PendingToolCall:
    call_id: str
    name: list[str] = field(default_factory=list)
    arguments: list[str] = field(default_factory=list)


def _endpoint(settings: Settings) -> str:
    if settings.inference_base_url is None or settings.inference_api_key is None:
        raise InferenceNotConfigured()
    return f"{settings.inference_base_url.rstrip('/')}/chat/completions"


def _headers(settings: Settings) -> dict[str, str]:
    return {"Authorization": f"Bearer {settings.inference_api_key}"}


def _payload(
    messages: Sequence[Message],
    settings: Settings,
    *,
    tools: Sequence[ToolSchema],
    stream: bool,
) -> dict[str, Any]:
    payload: dict[str, Any] = {
        "model": settings.inference_model,
        "messages": [dict(message) for message in messages],
    }
    if tools:
        payload["tools"] = [dict(tool) for tool in tools]
    if stream:
        payload["stream"] = True
        # OpenAI-compatible providers only report token usage for streams when asked.
        payload["stream_options"] = {"include_usage": True}
    return payload


async def complete(prompt: str, settings: Settings) -> tuple[str, int, int]:
    completion = await complete_chat([{"role": "user", "content": prompt}], settings)
    return completion.content, completion.prompt_tokens, completion.completion_tokens


async def complete_chat(
    messages: Sequence[Message],
    settings: Settings,
    *,
    tools: Sequence[ToolSchema] = (),
) -> ChatCompletion:
    url = _endpoint(settings)
    async with httpx.AsyncClient(timeout=settings.request_timeout_seconds) as client:
        response = await client.post(
            url,
            headers=_headers(settings),
            json=_payload(messages, settings, tools=tools, stream=False),
        )
        response.raise_for_status()
        body = _json_object(response.text)
    return _completion_of(body)


async def stream_chat(
    messages: Sequence[Message],
    settings: Settings,
    *,
    tools: Sequence[ToolSchema] = (),
    on_text: TextSink | None = None,
) -> ChatCompletion:
    url = _endpoint(settings)
    parts: list[str] = []
    pending: dict[int, _PendingToolCall] = {}
    prompt_tokens = 0
    completion_tokens = 0
    async with httpx.AsyncClient(timeout=settings.request_timeout_seconds) as client:
        async with client.stream(
            "POST",
            url,
            headers=_headers(settings),
            json=_payload(messages, settings, tools=tools, stream=True),
        ) as response:
            response.raise_for_status()
            async for line in response.aiter_lines():
                if not line.startswith("data:"):
                    continue
                data = line.removeprefix("data:").strip()
                if data == "[DONE]":
                    break
                chunk = _json_object(data)
                usage = chunk.get("usage")
                if isinstance(usage, Mapping):
                    prompt_tokens = int(usage.get("prompt_tokens", prompt_tokens))
                    completion_tokens = int(usage.get("completion_tokens", completion_tokens))
                choices = chunk.get("choices")
                if not isinstance(choices, list) or not choices:
                    continue
                delta = choices[0].get("delta")
                if not isinstance(delta, Mapping):
                    continue
                content = _delta_text(delta.get("content"))
                if content:
                    parts.append(content)
                    if on_text is not None:
                        await on_text(content)
                _merge_tool_deltas(pending, delta.get("tool_calls"))
    return ChatCompletion(
        "".join(parts), _finalize_tool_calls(pending), prompt_tokens, completion_tokens
    )


def _json_object(text: str) -> Mapping[str, Any]:
    try:
        document = json.loads(text)
    except json.JSONDecodeError as error:
        raise InferenceProtocolError("inference_invalid_json") from error
    if not isinstance(document, Mapping):
        raise InferenceProtocolError("inference_invalid_json: not an object")
    return document


def _completion_of(body: Mapping[str, Any]) -> ChatCompletion:
    choices = body.get("choices")
    if not isinstance(choices, list) or not choices:
        raise InferenceProtocolError("inference_invalid_response: choices")
    first = choices[0]
    message = first.get("message") if isinstance(first, Mapping) else None
    if not isinstance(message, Mapping):
        raise InferenceProtocolError("inference_invalid_response: message")
    usage = body.get("usage") if isinstance(body.get("usage"), Mapping) else {}
    return ChatCompletion(
        _message_text(message.get("content")),
        _tool_calls_of(message.get("tool_calls")),
        int(usage.get("prompt_tokens", 0)),
        int(usage.get("completion_tokens", 0)),
    )


def _message_text(raw: Any) -> str:
    if raw is None:
        return ""
    if isinstance(raw, str):
        return raw
    raise InferenceProtocolError("inference_invalid_response: content")


def _delta_text(raw: Any) -> str:
    if raw is None:
        return ""
    if isinstance(raw, str):
        return raw
    raise InferenceProtocolError("inference_invalid_response: delta")


def _tool_calls_of(raw: Any) -> tuple[ToolCall, ...]:
    if raw is None:
        return ()
    if not isinstance(raw, list):
        raise InferenceProtocolError("inference_invalid_response: tool_calls")
    calls = [_tool_call_of(item, index) for index, item in enumerate(raw)]
    return tuple(calls)


def _tool_call_of(item: Any, index: int) -> ToolCall:
    if not isinstance(item, Mapping):
        raise InferenceProtocolError("inference_invalid_response: tool_call")
    function = item.get("function")
    if not isinstance(function, Mapping):
        raise InferenceProtocolError("inference_invalid_response: tool_call function")
    name = function.get("name")
    if not isinstance(name, str) or not name.strip():
        raise InferenceProtocolError("inference_invalid_response: tool_call name")
    call_id = item.get("id")
    if not isinstance(call_id, str) or not call_id.strip():
        # Some providers omit ids; tool result messages still need a correlating id.
        call_id = f"call_{index}"
    return ToolCall(
        call_id=call_id.strip(),
        name=name.strip(),
        arguments=_arguments_text(function.get("arguments")),
    )


def _arguments_text(raw: Any) -> str:
    if raw is None:
        return "{}"
    if isinstance(raw, str):
        return raw
    if isinstance(raw, Mapping):
        return json.dumps(dict(raw), ensure_ascii=False, sort_keys=True)
    raise InferenceProtocolError("inference_invalid_response: tool_call arguments")


def _merge_tool_deltas(pending: dict[int, _PendingToolCall], raw: Any) -> None:
    if raw is None:
        return
    if not isinstance(raw, list):
        raise InferenceProtocolError("inference_invalid_response: tool_call delta")
    for position, item in enumerate(raw):
        if not isinstance(item, Mapping):
            raise InferenceProtocolError("inference_invalid_response: tool_call delta")
        index = item.get("index")
        if isinstance(index, bool) or not isinstance(index, int):
            index = position
        call = pending.setdefault(index, _PendingToolCall(call_id=""))
        call_id = item.get("id")
        if isinstance(call_id, str) and call_id.strip():
            call.call_id = call_id.strip()
        function = item.get("function")
        if not isinstance(function, Mapping):
            continue
        name = function.get("name")
        if isinstance(name, str):
            call.name.append(name)
        arguments = function.get("arguments")
        if isinstance(arguments, str):
            call.arguments.append(arguments)


def _finalize_tool_calls(pending: Mapping[int, _PendingToolCall]) -> tuple[ToolCall, ...]:
    calls: list[ToolCall] = []
    for index in sorted(pending):
        call = pending[index]
        name = "".join(call.name).strip()
        if not name:
            raise InferenceProtocolError("inference_invalid_response: tool_call name")
        calls.append(
            ToolCall(
                call_id=call.call_id or f"call_{index}",
                name=name,
                arguments="".join(call.arguments) or "{}",
            )
        )
    return tuple(calls)
