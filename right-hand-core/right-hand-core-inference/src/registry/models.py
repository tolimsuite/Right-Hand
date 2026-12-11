"""Model capability registry fed from settings."""

from __future__ import annotations

from typing import TYPE_CHECKING, Literal

if TYPE_CHECKING:
    from config.settings import Settings

Capability = Literal["llm", "image", "video", "embedding"]


class ModelRegistry:
    def __init__(self) -> None:
        self._models: dict[str, Capability] = {}

    def register(self, model_id: str, capability: Capability) -> None:
        self._models[model_id] = capability

    def get(self, model_id: str) -> Capability | None:
        return self._models.get(model_id)

    def all(self) -> dict[str, Capability]:
        return dict(self._models)


def default_registry(settings: Settings) -> ModelRegistry:
    registry = ModelRegistry()
    if settings.inference_base_url is not None:
        registry.register(settings.inference_model, "llm")
    return registry
