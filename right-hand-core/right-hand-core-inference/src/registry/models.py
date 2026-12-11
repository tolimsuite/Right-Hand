"""Model capability registry fed from environment JSON with in-code defaults."""

from __future__ import annotations

import json
from dataclasses import dataclass
from typing import TYPE_CHECKING, Literal, cast

if TYPE_CHECKING:
    from config.settings import Settings

Capability = Literal["llm", "image", "video", "embedding"]
_CAPABILITIES: frozenset[str] = frozenset({"llm", "image", "video", "embedding"})


@dataclass(frozen=True, slots=True)
class ModelEntry:
    id: str
    capability: Capability
    base_url: str | None = None


class ModelRegistry:
    def __init__(self, entries: tuple[ModelEntry, ...] = ()) -> None:
        self._models: dict[str, ModelEntry] = {}
        for entry in entries:
            self.register(entry.id, entry.capability, entry.base_url)

    def register(self, model_id: str, capability: Capability, base_url: str | None = None) -> None:
        self._models[model_id] = ModelEntry(model_id, capability, base_url)

    def get(self, model_id: str) -> Capability | None:
        entry = self._models.get(model_id)
        return None if entry is None else entry.capability

    def resolve(self, model_id: str) -> ModelEntry | None:
        return self._models.get(model_id)

    def all(self) -> dict[str, Capability]:
        return {model_id: entry.capability for model_id, entry in self._models.items()}


def load_models(raw: str) -> tuple[ModelEntry, ...]:
    try:
        decoded = json.loads(raw)
    except json.JSONDecodeError as exception:
        raise ValueError("invalid_model_registry") from exception
    if not isinstance(decoded, list):
        raise ValueError("invalid_model_registry")
    entries: list[ModelEntry] = []
    for item in decoded:
        if not isinstance(item, dict):
            raise ValueError("invalid_model_registry")
        model_id = item.get("id")
        capability = item.get("capability")
        base_url = item.get("base_url")
        if not isinstance(model_id, str) or not model_id:
            raise ValueError("invalid_model_registry")
        if not isinstance(capability, str) or capability not in _CAPABILITIES:
            raise ValueError("invalid_model_registry")
        if base_url is not None and not isinstance(base_url, str):
            raise ValueError("invalid_model_registry")
        entries.append(ModelEntry(model_id, cast(Capability, capability), base_url or None))
    return tuple(entries)


def default_registry(settings: Settings) -> ModelRegistry:
    if settings.models is not None and settings.models.strip():
        return ModelRegistry(load_models(settings.models))
    return ModelRegistry(_builtin_models(settings))


def _builtin_models(settings: Settings) -> tuple[ModelEntry, ...]:
    return (
        ModelEntry(settings.inference_model, "llm", settings.inference_base_url),
        ModelEntry(settings.image_model, "image", settings.image_base_url),
        ModelEntry(settings.embedding_model, "embedding", settings.embedding_base_url),
        ModelEntry(settings.video_model, "video", settings.inference_base_url),
    )
