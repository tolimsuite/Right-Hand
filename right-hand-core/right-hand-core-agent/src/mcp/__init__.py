"""MCP client library for the agent runtime: transports, negotiation, and tool bridging."""

from .bridge import to_registry_tools
from .client import McpClient, McpTool, McpToolResult
from .jsonrpc import McpError
from .manager import McpManager, McpServerConfig, load_configs
from .transport import StreamableHttpTransport, StdioTransport, Transport

__all__ = [
    "McpClient",
    "McpError",
    "McpManager",
    "McpServerConfig",
    "McpTool",
    "McpToolResult",
    "StdioTransport",
    "StreamableHttpTransport",
    "Transport",
    "load_configs",
    "to_registry_tools",
]
