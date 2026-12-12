"""Behavior checks for the file-backed run progress store."""

import json
import tempfile
import unittest
import uuid
from datetime import UTC, datetime, timedelta
from pathlib import Path

from checkpoint.store import (
    RunCheckpointStore,
    RunProgressDraft,
    ToolStep,
    checkpoint_of,
)


def fixed_clock() -> datetime:
    return datetime(2026, 5, 1, 12, 0, tzinfo=UTC)


class StoreFixture(unittest.TestCase):
    def setUp(self) -> None:
        self._temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self._temporary.cleanup)
        self.directory = Path(self._temporary.name)
        self.store = RunCheckpointStore(self.directory, clock=fixed_clock)
        self.task_id = str(uuid.uuid4())


class RoundTripTest(StoreFixture):
    def test_progress_round_trips_plan_steps_and_operations(self):
        draft = RunProgressDraft(self.store, self.task_id, None)
        draft.add_step(
            ToolStep(
                name="probe",
                arguments='{"value":1}',
                payload={"echo": {"value": 1}},
                failed=False,
            )
        )

        loaded = self.store.load(self.task_id)

        self.assertEqual(loaded.plan, "")
        self.assertEqual(loaded.steps[0].name, "probe")
        self.assertEqual(loaded.steps[0].arguments, '{"value":1}')
        self.assertEqual(loaded.steps[0].payload, {"echo": {"value": 1}})
        self.assertFalse(loaded.steps[0].failed)
        self.assertEqual(loaded.updated_at, fixed_clock())

    def test_draft_persists_plan_steps_and_operations_after_each_change(self):
        draft = RunProgressDraft(self.store, self.task_id, None)

        draft.add_plan("Plan the beats.")
        draft.add_step(ToolStep(name="probe", arguments="{}", payload={"ok": True}, failed=False))
        draft.record_operations([{"type": "element.add", "params": {}}])

        stored = self.store.load(self.task_id)
        self.assertEqual(stored.plan, "Plan the beats.")
        self.assertEqual([step.name for step in stored.steps], ["probe"])
        self.assertEqual(stored.operations, ({"type": "element.add", "params": {}},))

    def test_truncate_steps_keeps_only_the_replayed_prefix(self):
        draft = RunProgressDraft(self.store, self.task_id, None)
        for name in ("first", "second", "third"):
            draft.add_step(ToolStep(name=name, arguments="{}", payload={}, failed=False))

        draft.truncate_steps(1)

        self.assertEqual([step.name for step in self.store.load(self.task_id).steps], ["first"])

    def test_saves_leave_no_temporary_files_behind(self):
        self.store.save(self.store.start(self.task_id))

        self.assertEqual([path.name for path in self.directory.iterdir()], [f"{self.task_id}.json"])


class ResumeTest(StoreFixture):
    def test_resume_returns_progress_only_for_the_issued_token(self):
        progress = self.store.save(self.store.start(self.task_id))

        self.assertEqual(self.store.resume(self.task_id, progress.resume_token), progress)
        self.assertIsNone(self.store.resume(self.task_id, "other-token"))
        self.assertIsNone(self.store.resume(str(uuid.uuid4()), progress.resume_token))

    def test_resume_requires_a_token(self):
        with self.assertRaises(ValueError):
            self.store.resume(self.task_id, "")

    def test_checkpoint_uses_an_opaque_token_and_empty_provider_lists(self):
        progress = self.store.save(self.store.start(self.task_id))

        checkpoint = checkpoint_of(self.store.load(self.task_id))

        self.assertEqual(checkpoint.resumeToken, progress.resume_token)
        self.assertEqual(checkpoint.providerTaskIds, [])
        self.assertEqual(checkpoint.artifacts, [])
        self.assertEqual(checkpoint.updatedAt, fixed_clock())
        self.assertIsNone(self.store.load(str(uuid.uuid4())))


class BoundaryTest(StoreFixture):
    def test_unknown_task_folder_is_created_on_the_first_save(self):
        nested = RunCheckpointStore(self.directory / "nested" / "runs", clock=fixed_clock)

        nested.save(nested.start(self.task_id))

        self.assertTrue((self.directory / "nested" / "runs" / f"{self.task_id}.json").is_file())

    def test_corrupt_documents_fail_loudly(self):
        path = self.directory / f"{self.task_id}.json"
        path.write_text("{not-json", encoding="utf-8")

        with self.assertRaises(RuntimeError) as caught:
            self.store.load(self.task_id)
        self.assertEqual(str(caught.exception), f"checkpoint_corrupt: {self.task_id}")

    def test_documents_missing_required_fields_fail_loudly(self):
        path = self.directory / f"{self.task_id}.json"
        path.write_text(json.dumps({"plan": "only a plan"}), encoding="utf-8")

        with self.assertRaises(RuntimeError) as caught:
            self.store.load(self.task_id)
        self.assertEqual(str(caught.exception), f"checkpoint_corrupt: {self.task_id}")

    def test_non_uuid_task_ids_are_rejected(self):
        with self.assertRaises(ValueError):
            self.store.load("../escape")

    def test_naive_clocks_are_rejected(self):
        store = RunCheckpointStore(self.directory, clock=lambda: datetime(2026, 5, 1, 12, 0))

        with self.assertRaises(ValueError):
            store.save(store.start(self.task_id))

    def test_updated_at_advances_with_the_clock(self):
        base = datetime(2026, 5, 1, 12, 0, tzinfo=UTC)
        store = RunCheckpointStore(self.directory, clock=lambda: base + timedelta(minutes=1))

        saved = store.save(store.start(self.task_id))

        self.assertEqual(saved.updated_at, base + timedelta(minutes=1))
