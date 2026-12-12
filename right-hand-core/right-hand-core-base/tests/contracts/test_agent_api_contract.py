"""Consistency checks between the committed OpenAPI contract and the Python AI plane."""

import re
import unittest
from pathlib import Path
from typing import Any

from pydantic import ValidationError

from config.api import API_PREFIX
from contracts import agent_api
from entry import knowledge_routes, main as entry_main

try:
    import yaml
except ModuleNotFoundError:
    yaml = None

CONTRACT_PATH = Path(__file__).resolve().parents[4] / "contracts/openapi/apis_api_agent_v1.yaml"
_PLACEHOLDER = re.compile(r"\{[^}]+\}")

_SCHEMAS: dict[str, Any] = {
    "HealthResponse": agent_api.HealthResponse,
    "Operation": agent_api.Operation,
    "OperationTarget": agent_api.OperationTarget,
    "OperationPreconditions": agent_api.OperationPreconditions,
    "FieldPrecondition": agent_api.FieldPrecondition,
    "TaskCheckpoint": agent_api.TaskCheckpoint,
    "CheckpointArtifact": agent_api.CheckpointArtifact,
    "RunRequest": agent_api.RunRequest,
    "RunResponse": agent_api.RunResponse,
    "ErrorResponse": agent_api.ErrorResponse,
    "RunDeltaEvent": agent_api.RunDeltaEvent,
    "ToolApprovalView": agent_api.ToolApprovalView,
    "AutomationCreateRequest": agent_api.AutomationCreateRequest,
    "AutomationView": agent_api.AutomationView,
    "AutomationListResponse": agent_api.AutomationListResponse,
    "AutomationRunResponse": agent_api.AutomationRunResponse,
    "SessionView": agent_api.SessionView,
    "SteeringRequest": agent_api.SteeringRequest,
    "SteeringNoteView": agent_api.SteeringNoteView,
    "KernelChatRequest": agent_api.KernelChatRequest,
    "KernelChatResponse": agent_api.KernelChatResponse,
    "KernelRecallRequest": agent_api.KernelRecallRequest,
    "KernelRecallResponse": agent_api.KernelRecallResponse,
    "KernelRememberRequest": agent_api.KernelRememberRequest,
    "SseTaskStatusData": agent_api.SseTaskStatusData,
    "SseTaskProgressData": agent_api.SseTaskProgressData,
    "SseTaskDeltaData": agent_api.SseTaskDeltaData,
    "SseTaskResultData": agent_api.SseTaskResultData,
    "SseTaskErrorData": agent_api.SseTaskErrorData,
    "SseTaskSnapshotData": agent_api.SseTaskSnapshotData,
    "SkillDescriptor": entry_main.SkillDescriptor,
    "SkillsResponse": entry_main.SkillsResponse,
    "MemoryAtomView": entry_main.MemoryAtomView,
    "MemoryAtomVersionView": entry_main.MemoryAtomVersionView,
    "MemoryAtomsData": entry_main.MemoryAtomsData,
    "MemoryAtomsResponse": entry_main.MemoryEnvelope,
    "MemorySceneView": entry_main.MemorySceneView,
    "MemoryScenesData": entry_main.MemoryScenesData,
    "MemoryScenesResponse": entry_main.MemoryEnvelope,
    "MemoryPersonaView": entry_main.MemoryPersonaView,
    "MemoryPersonaData": entry_main.MemoryPersonaData,
    "MemoryPersonaResponse": entry_main.MemoryEnvelope,
    "MemoryDocData": entry_main.MemoryDocData,
    "MemoryDocWrite": entry_main.MemoryDocWrite,
    "MemoryDocResponse": entry_main.MemoryEnvelope,
    "MemoryRecallHitView": entry_main.MemoryRecallHitView,
    "MemoryRecallData": entry_main.MemoryRecallData,
    "MemoryRecallResponse": entry_main.MemoryEnvelope,
    "MemoryCitationView": entry_main.MemoryCitationView,
    "MemoryCitationsData": entry_main.MemoryCitationsData,
    "MemoryCitationsResponse": entry_main.MemoryEnvelope,
    "MemoryPurgeData": entry_main.MemoryPurgeData,
    "MemoryPurgeResponse": entry_main.MemoryEnvelope,
    "MemoryMetricsData": entry_main.MemoryMetricsData,
    "MemoryMetricsResponse": entry_main.MemoryEnvelope,
    "KnowledgePageWrite": knowledge_routes.KnowledgePageWrite,
    "KnowledgePageSummaryView": knowledge_routes.KnowledgePageSummaryView,
    "KnowledgePageView": knowledge_routes.KnowledgePageView,
    "KnowledgePageListView": knowledge_routes.KnowledgePageListView,
    "KnowledgeIngestRequest": knowledge_routes.KnowledgeIngestRequest,
    "KnowledgeIngestView": knowledge_routes.KnowledgeIngestView,
    "KnowledgeSourceView": knowledge_routes.KnowledgeSourceView,
    "KnowledgeSourceListView": knowledge_routes.KnowledgeSourceListView,
    "KnowledgeSearchRequest": knowledge_routes.KnowledgeSearchRequest,
    "KnowledgeSearchHitView": knowledge_routes.KnowledgeSearchHitView,
    "KnowledgeChunkHitView": knowledge_routes.KnowledgeChunkHitView,
    "KnowledgeSearchResponse": knowledge_routes.KnowledgeSearchResponse,
    "KnowledgeLinksView": knowledge_routes.KnowledgeLinksView,
}

_ENVELOPE_DATA = {
    "MemoryAtomsResponse": "MemoryAtomsData",
    "MemoryScenesResponse": "MemoryScenesData",
    "MemoryPersonaResponse": "MemoryPersonaData",
    "MemoryDocResponse": "MemoryDocData",
    "MemoryRecallResponse": "MemoryRecallData",
    "MemoryCitationsResponse": "MemoryCitationsData",
    "MemoryPurgeResponse": "MemoryPurgeData",
    "MemoryMetricsResponse": "MemoryMetricsData",
}


def _normalized(path: str) -> str:
    return _PLACEHOLDER.sub("{}", path)


def _operations(paths: dict[str, dict[str, Any]]) -> set[tuple[str, str]]:
    return {
        (method.upper(), _normalized(path))
        for path, item in paths.items()
        for method in item
        if method != "parameters"
    }


@unittest.skipUnless(yaml is not None, "pyyaml is not installed")
class ContractConsistencyTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.document = yaml.safe_load(CONTRACT_PATH.read_text(encoding="utf-8"))
        cls.schemas = cls.document["components"]["schemas"]

    def test_contract_is_version_1_9_0(self):
        self.assertEqual(self.document["info"]["version"], "1.9.0")

    def test_session_and_steering_operations_are_documented(self):
        for action in ("enable", "disable"):
            with self.subTest(action=action):
                path = self.document["paths"][
                    API_PREFIX + f"/sessions/{{sessionId}}/{action}"
                ]["post"]["responses"]
                self.assertEqual(
                    path["200"]["content"]["application/json"]["schema"]["$ref"],
                    "#/components/schemas/SessionView",
                )
                self.assertIn("404", path)

        steering = self.document["paths"][API_PREFIX + "/sessions/{sessionId}/steering"]["post"]
        self.assertEqual(
            steering["requestBody"]["content"]["application/json"]["schema"]["$ref"],
            "#/components/schemas/SteeringRequest",
        )
        self.assertEqual(
            steering["responses"]["202"]["content"]["application/json"]["schema"]["$ref"],
            "#/components/schemas/SteeringNoteView",
        )

    def test_recall_budget_parameters_are_documented(self):
        parameters = {
            parameter["name"]: parameter
            for parameter in self.document["paths"][API_PREFIX + "/memory/recall"]["get"]["parameters"]
            if "name" in parameter
        }

        self.assertEqual(parameters["budget"]["schema"]["default"], 3)
        self.assertEqual(parameters["budget"]["schema"]["minimum"], 1)
        self.assertEqual(parameters["charBudget"]["schema"]["default"], 0)

    def test_error_examples_cover_the_tool_approval_and_automation_codes(self):
        examples = set(self.schemas["ErrorResponse"]["properties"]["code"]["examples"])

        self.assertTrue(
            {
                "AGENT_TOOL_APPROVAL_REQUIRED",
                "TOOL_APPROVAL_NOT_FOUND",
                "TOOL_APPROVAL_DECIDED",
                "AUTOMATION_EXISTS",
                "AUTOMATION_INVALID",
                "AUTOMATION_NOT_FOUND",
                "SESSION_NOT_FOUND",
            }.issubset(examples)
        )

    def test_automation_and_tool_approval_operations_are_documented(self):
        automations = self.document["paths"][API_PREFIX + "/automations"]
        self.assertEqual(
            automations["get"]["responses"]["200"]["content"]["application/json"]["schema"]["$ref"],
            "#/components/schemas/AutomationListResponse",
        )
        create = automations["post"]["responses"]
        self.assertEqual(
            create["201"]["content"]["application/json"]["schema"]["$ref"],
            "#/components/schemas/AutomationView",
        )
        self.assertIn("Location", create["201"]["headers"])
        self.assertIn("409", create)

        deleted = self.document["paths"][API_PREFIX + "/automations/{name}"]["delete"]["responses"]
        self.assertIn("204", deleted)
        self.assertIn("404", deleted)

        run = self.document["paths"][API_PREFIX + "/automations/{name}/run"]["post"]["responses"]
        self.assertEqual(
            run["200"]["content"]["application/json"]["schema"]["$ref"],
            "#/components/schemas/AutomationRunResponse",
        )

        for decision in ("approve", "reject"):
            path = self.document["paths"][
                API_PREFIX + "/runs/{taskId}/tool-approvals/{token}/" + decision
            ]["post"]["responses"]
            self.assertEqual(
                path["200"]["content"]["application/json"]["schema"]["$ref"],
                "#/components/schemas/ToolApprovalView",
            )
            self.assertIn("404", path)
            self.assertIn("409", path)

        run_description = self.document["paths"][API_PREFIX + "/runs"]["post"]["description"]
        self.assertIn("AGENT_TOOL_APPROVAL_REQUIRED", run_description)
        self.assertEqual(
            set(self.schemas["ToolApprovalStatus"]["enum"]),
            {status.value for status in agent_api.ToolApprovalStatus},
        )

    def test_knowledge_rag_operations_are_documented(self):
        ingest = self.document["paths"][API_PREFIX + "/knowledge/ingest"]["post"]["responses"]
        self.assertEqual(
            ingest["201"]["content"]["application/json"]["schema"]["$ref"],
            "#/components/schemas/KnowledgeIngestView",
        )
        self.assertIn("Location", ingest["201"]["headers"])
        self.assertIn("415", ingest)

        sources = self.document["paths"][API_PREFIX + "/knowledge/sources"]["get"]["responses"]
        self.assertEqual(
            sources["200"]["content"]["application/json"]["schema"]["$ref"],
            "#/components/schemas/KnowledgeSourceListView",
        )

        delete = self.document["paths"][API_PREFIX + "/knowledge/sources/{path}"]["delete"]["responses"]
        self.assertIn("204", delete)
        self.assertIn("404", delete)

        search = self.schemas["KnowledgeSearchResponse"]
        self.assertEqual(set(search["required"]), {"hits", "chunks"})
        self.assertEqual(
            search["properties"]["chunks"]["items"]["$ref"],
            "#/components/schemas/KnowledgeChunkHitView",
        )

    def test_contract_paths_stay_under_the_api_prefix(self):
        for path in self.document["paths"]:
            with self.subTest(path=path):
                self.assertTrue(path == "/health" or path.startswith(API_PREFIX + "/"))

    def test_python_routes_match_the_contract_operations(self):
        served = _operations(entry_main.app.openapi()["paths"])
        documented = _operations(self.document["paths"])

        self.assertEqual(sorted(served - documented), [], "routes missing from the contract")
        self.assertEqual(sorted(documented - served), [], "contract operations not served")

    def test_schema_properties_and_required_fields_match_the_models(self):
        for name, model in _SCHEMAS.items():
            with self.subTest(schema=name):
                declared = self.schemas[name]
                self.assertEqual(set(declared.get("properties", {})), set(model.model_fields))
                required = {field for field, info in model.model_fields.items() if info.is_required()}
                self.assertEqual(set(declared.get("required", [])), required)

    def test_enum_schemas_match_the_models(self):
        self.assertEqual(
            set(self.schemas["TaskStatus"]["enum"]),
            {status.value for status in agent_api.TaskStatus},
        )
        self.assertEqual(
            set(self.schemas["SseEventType"]["enum"]),
            {event.value for event in agent_api.SseEventType},
        )

    def test_memory_envelopes_wrap_their_data_schema(self):
        for envelope, data in _ENVELOPE_DATA.items():
            with self.subTest(schema=envelope):
                self.assertEqual(
                    self.schemas[envelope]["properties"]["data"]["$ref"],
                    f"#/components/schemas/{data}",
                )

    def test_precondition_fields_require_at_least_one_item(self):
        fields = self.schemas["OperationPreconditions"]["properties"]["fields"]

        self.assertEqual(fields["minItems"], 1)
        with self.assertRaises(ValidationError):
            agent_api.OperationPreconditions(snapshotHash="a" * 64, fields=[])
