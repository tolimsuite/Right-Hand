"""In-memory automation registry keyed by unique name."""

from __future__ import annotations

import re
from dataclasses import dataclass, replace

from automations.cron import CronExpression

_NAME = re.compile(r"^[a-z][a-z0-9_.-]*$")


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
    def __init__(self) -> None:
        self._automations: dict[str, Automation] = {}

    def add(self, automation: Automation) -> Automation:
        if automation.name in self._automations:
            raise ValueError(f"automation_exists: {automation.name}")
        self._automations[automation.name] = automation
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
            return self._automations.pop(name)
        except KeyError as error:
            raise LookupError(f"automation_not_found: {name}") from error

    def enable(self, name: str) -> Automation:
        return self._set_enabled(name, enabled=True)

    def disable(self, name: str) -> Automation:
        return self._set_enabled(name, enabled=False)

    def _set_enabled(self, name: str, *, enabled: bool) -> Automation:
        updated = replace(self.get(name), enabled=enabled)
        self._automations[name] = updated
        return updated
