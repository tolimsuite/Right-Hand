"""Policy gate deciding whether a configured tool call needs a human decision."""

from __future__ import annotations

import hashlib
import json
from collections.abc import Mapping, Sequence
from typing import Any

from checkpoint.approvals import ApprovalStatus, ToolApprovalRequired, ToolApprovalStore


def tool_approval_required(name: str, prefixes: Sequence[str]) -> bool:
    return any(name.startswith(prefix) for prefix in prefixes)


def arguments_digest(arguments: Mapping[str, Any]) -> str:
    canonical = json.dumps(
        dict(arguments), ensure_ascii=False, sort_keys=True, separators=(",", ":")
    )
    return hashlib.sha256(canonical.encode("utf-8")).hexdigest()


def approval_gate(
    store: ToolApprovalStore,
    task_id: str,
    tool_name: str,
    arguments: Mapping[str, Any],
    prefixes: Sequence[str],
) -> ApprovalStatus | None:
    """Returns the recorded decision when approval is configured, None when the call may run."""
    if not tool_approval_required(tool_name, prefixes):
        return None
    approval = store.request(task_id, tool_name, arguments_digest(arguments))
    if approval.status is ApprovalStatus.PENDING:
        raise ToolApprovalRequired(task_id, approval.token, tool_name)
    return approval.status
