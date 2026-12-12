"""Automation registry keyed by unique name, kept in memory or in a JSON file."""

from __future__ import annotations

import json
import os
import re
from dataclasses import dataclass, replace
from pathlib import Path
from typing import Any

from automations.cron import CronExpression

_NAME = re.compile(r"^[a-z][a-z0-9_.-]*$")
STORE_FILE = "automations.json"


@dataclass(frozen=True, slots=True)
class Automation:
    name: str
    cron: CronExpression
    prompt: str
    enabled: bool = True

    def __post_init__(self) -> None:
        if not isinstance(self.name, str) or not _NAME.match(self.name):
            raise ValueError(f"automation_invalid_definition: name {self.name!r}")
        if not isinstance(self.cron, CronExpression):
            raise ValueError(f"automation_invalid_definition: cron {self.cron!r}")
        if not isinstance(self.prompt, str) or not self.prompt.strip():
            raise ValueError(f"automation_invalid_definition: prompt {self.prompt!r}")


class AutomationStore:
    def __init__(self, directory: Path | str | None = None) -> None:
        self._automations: dict[str, Automation] = {}
        self._path = None if directory is None else Path(directory) / STORE_FILE
        if self._path is not None:
            self._load()

    def add(self, automation: Automation) -> Automation:
        if automation.name in self._automations:
            raise ValueError(f"automation_exists: {automation.name}")
        self._automations[automation.name] = automation
        self._persist()
        return automation

    def get(self, name: str) -> Automation:
        automation = self._automations.get(name)
        if automation is None:
            raise LookupError(f"automation_not_found: {name}")
        return automation

    def list(self) -> tuple[Automation, ...]:
        return tuple(sorted(self._automations.values(), key=lambda automation: automation.name))

    def remove(self, name: str) -> Automation:
        try:
            removed = self._automations.pop(name)
        except KeyError as error:
            raise LookupError(f"automation_not_found: {name}") from error
        self._persist()
        return removed

    def enable(self, name: str) -> Automation:
        return self._set_enabled(name, enabled=True)

    def disable(self, name: str) -> Automation:
        return self._set_enabled(name, enabled=False)

    def _set_enabled(self, name: str, *, enabled: bool) -> Automation:
        updated = replace(self.get(name), enabled=enabled)
        self._automations[name] = updated
        self._persist()
        return updated

    def _load(self) -> None:
        path = self._path
        if path is None or not path.exists():
            return
        try:
            document = json.loads(path.read_text(encoding="utf-8"))
        except json.JSONDecodeError as error:
            raise ValueError(f"automation_store_corrupt: {path}") from error
        if not isinstance(document, dict) or not isinstance(document.get("automations"), list):
            raise ValueError(f"automation_store_corrupt: {path}")
        for item in document["automations"]:
            automation = _automation_from(item, path)
            if automation.name in self._automations:
                raise ValueError(f"automation_store_corrupt: {path}")
            self._automations[automation.name] = automation

    def _persist(self) -> None:
        if self._path is None:
            return
        document = {
            "automations": [
                {
                    "name": automation.name,
                    "cron": automation.cron.source,
                    "prompt": automation.prompt,
                    "enabled": automation.enabled,
                }
                for automation in self._automations.values()
            ]
        }
        self._path.parent.mkdir(parents=True, exist_ok=True)
        temporary = self._path.with_name(f"{self._path.name}.tmp")
        temporary.write_text(json.dumps(document, ensure_ascii=False), encoding="utf-8")
        os.replace(temporary, self._path)


def _automation_from(item: Any, path: Path) -> Automation:
    if not isinstance(item, dict):
        raise ValueError(f"automation_store_corrupt: {path}")
    name = item.get("name")
    cron = item.get("cron")
    prompt = item.get("prompt")
    enabled = item.get("enabled", True)
    if not isinstance(name, str) or not isinstance(cron, str) or not isinstance(prompt, str):
        raise ValueError(f"automation_store_corrupt: {path}")
    if not isinstance(enabled, bool):
        raise ValueError(f"automation_store_corrupt: {path}")
    try:
        return Automation(
            name=name,
            cron=CronExpression.parse(cron),
            prompt=prompt,
            enabled=enabled,
        )
    except ValueError as error:
        raise ValueError(f"automation_store_corrupt: {path}") from error
