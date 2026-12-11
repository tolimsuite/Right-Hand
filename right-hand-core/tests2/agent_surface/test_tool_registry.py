"""Behavior checks for the tool registry and the built-in agent tools."""

import unittest
import uuid

from tools.builtin import (
    canvas_apply_ops_plan_tool,
    default_tools,
    finish_tool,
    memory_doc_merge_save_tool,
    memory_doc_read_tool,
)
from tools.registry import Tool, ToolCall, ToolRegistry

TASK_ID = "33333333-3333-3333-3333-333333333333"
CANVAS_ID = "44444444-4444-4444-4444-444444444444"
ELEMENT_ID = "55555555-5555-5555-5555-555555555555"


def echo_tool(name: str = "echo", description: str = "Echo the given text.") -> Tool:
    def handler(args: dict[str, object]) -> dict[str, object]:
        return {"echo": args.get("text", "")}

    return Tool(name=name, description=description, handler=handler)


class ToolRegistryTest(unittest.TestCase):
    def test_register_and_call_dispatch_to_the_handler(self):
        registry = ToolRegistry()
        registry.register(echo_tool())
        registry.register(echo_tool("echo_alt", "Echo again."))

        result = registry.call(ToolCall(name="echo", args={"text": "harbour"}))

        self.assertEqual(result, {"echo": "harbour"})
        self.assertEqual(registry.names(), ("echo", "echo_alt"))
        self.assertEqual([tool.name for tool in registry.all()], ["echo", "echo_alt"])

    def test_calls_without_args_pass_an_empty_mapping(self):
        seen: list[dict[str, object]] = []

        def handler(args: dict[str, object]) -> str:
            seen.append(dict(args))
            return "done"

        registry = ToolRegistry()
        registry.register(Tool(name="noop", description="Do nothing.", handler=handler))

        self.assertEqual(registry.call(ToolCall(name="noop")), "done")
        self.assertEqual(seen, [{}])

    def test_unknown_tools_and_duplicates_are_rejected(self):
        registry = ToolRegistry()
        registry.register(echo_tool())

        with self.assertRaises(LookupError) as lookup_error:
            registry.call(ToolCall(name="missing"))
        with self.assertRaises(ValueError) as duplicate_error:
            registry.register(echo_tool())

        self.assertEqual(str(lookup_error.exception), "tool_not_found: missing")
        self.assertEqual(str(duplicate_error.exception), "tool_exists: echo")

    def test_invalid_tool_definitions_are_rejected(self):
        with self.assertRaises(ValueError) as name_error:
            Tool(name="Bad Name", description="Invalid name.", handler=lambda args: None)
        with self.assertRaises(ValueError) as description_error:
            Tool(name="blank", description="  ", handler=lambda args: None)

        self.assertIn("tool_invalid_name", str(name_error.exception))
        self.assertIn("tool_invalid_description", str(description_error.exception))


class FakeMemoryDocument:
    def __init__(self, text: str = "# Memory\n") -> None:
        self.text = text
        self.saved: list[str] = []

    def read(self) -> str:
        return self.text

    def merge_save(self, content: str) -> str:
        self.saved.append(content)
        self.text = f"{self.text}{content}"
        return self.text


class MemoryDocToolTest(unittest.TestCase):
    def test_memory_doc_read_delegates_to_the_session_document(self):
        document = FakeMemoryDocument("# Memory\n- Likes harbours.\n")
        sessions: list[str] = []

        def doc_tool(session_id: str) -> FakeMemoryDocument:
            sessions.append(session_id)
            return document

        result = memory_doc_read_tool(doc_tool).handler({"session_id": "session-1"})

        self.assertEqual(result, {"document": "# Memory\n- Likes harbours.\n"})
        self.assertEqual(sessions, ["session-1"])

    def test_memory_doc_merge_save_preserves_content_and_returns_the_document(self):
        document = FakeMemoryDocument()
        tool = memory_doc_merge_save_tool(lambda session_id: document)

        result = tool.handler({"session_id": "session-1", "content": "## Scene\n\nHarbour.\n"})

        self.assertEqual(document.saved, ["## Scene\n\nHarbour.\n"])
        self.assertEqual(result, {"document": "# Memory\n## Scene\n\nHarbour.\n"})

    def test_missing_arguments_are_rejected_with_the_tool_name(self):
        tool = memory_doc_read_tool(lambda session_id: FakeMemoryDocument())

        with self.assertRaises(ValueError) as raised:
            tool.handler({"session_id": "  "})

        self.assertEqual(str(raised.exception), "tool_invalid_args: memory_doc_read.session_id")


class CanvasOpsPlanToolTest(unittest.TestCase):
    def test_proposed_operations_are_contract_shaped_and_never_applied(self):
        ids = iter(["op-1", "op-2"])
        tool = canvas_apply_ops_plan_tool(id_factory=lambda: next(ids))

        result = tool.handler(
            {
                "task_id": TASK_ID,
                "canvas_id": CANVAS_ID,
                "canvas_version": 7,
                "operations": [
                    {"type": "element.add", "params": {"node": {"type": "text"}}},
                    {"type": "element.move", "element_id": ELEMENT_ID, "params": {"x": 10.0}},
                ],
            }
        )

        self.assertFalse(result["applied"])
        first, second = result["operations"]
        self.assertEqual(first["operationId"], "op-1")
        self.assertEqual(first["idempotencyKey"], f"{TASK_ID}-plan-1")
        self.assertEqual(first["taskId"], TASK_ID)
        self.assertEqual(first["target"], {"canvasId": CANVAS_ID})
        self.assertEqual(first["canvasVersion"], 7)
        self.assertEqual(first["params"], {"node": {"type": "text"}})
        self.assertEqual(second["operationId"], "op-2")
        self.assertEqual(second["target"], {"canvasId": CANVAS_ID, "elementId": ELEMENT_ID})
        self.assertEqual(second["idempotencyKey"], f"{TASK_ID}-plan-2")

    def test_invalid_operation_types_and_identifiers_are_rejected(self):
        tool = canvas_apply_ops_plan_tool()
        base = {"task_id": TASK_ID, "canvas_id": CANVAS_ID, "canvas_version": 1}

        with self.assertRaises(ValueError) as type_error:
            tool.handler({**base, "operations": [{"type": "elementAdd"}]})
        with self.assertRaises(ValueError) as uuid_error:
            tool.handler({**base, "task_id": "not-a-uuid", "operations": []})
        with self.assertRaises(ValueError) as shape_error:
            tool.handler({**base, "operations": "element.add"})

        self.assertIn("operations[1].type", str(type_error.exception))
        self.assertEqual(str(uuid_error.exception), "tool_invalid_args: canvas_apply_ops_plan.task_id")
        self.assertEqual(str(shape_error.exception), "tool_invalid_args: canvas_apply_ops_plan.operations")


class FinishAndDefaultToolsTest(unittest.TestCase):
    def test_finish_reports_completion_with_the_summary(self):
        result = finish_tool().handler({"summary": "Storyboarded the harbour."})

        self.assertEqual(result, {"finished": True, "summary": "Storyboarded the harbour."})

    def test_finish_requires_a_summary(self):
        with self.assertRaises(ValueError) as raised:
            finish_tool().handler({})

        self.assertEqual(str(raised.exception), "tool_invalid_args: finish.summary")

    def test_default_tools_skip_memory_until_a_document_tool_is_injected(self):
        bare = default_tools()
        document = FakeMemoryDocument()
        wired = default_tools(doc_tool=lambda session_id: document)

        self.assertEqual(bare.names(), ("canvas_apply_ops_plan", "finish"))
        self.assertEqual(
            wired.names(),
            ("canvas_apply_ops_plan", "finish", "memory_doc_merge_save", "memory_doc_read"),
        )
        result = wired.call(ToolCall(name="memory_doc_read", args={"session_id": "session-1"}))
        self.assertEqual(result, {"document": "# Memory\n"})

    def test_a_valid_operation_id_factory_output_is_kept(self):
        operation_id = str(uuid.uuid4())
        tool = canvas_apply_ops_plan_tool(id_factory=lambda: operation_id)

        result = tool.handler(
            {
                "task_id": TASK_ID,
                "canvas_id": CANVAS_ID,
                "canvas_version": 0,
                "operations": [{"type": "element.add"}],
            }
        )

        self.assertEqual(result["operations"][0]["operationId"], operation_id)
