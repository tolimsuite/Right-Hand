"""MCP library for the agent runtime: client transports and negotiation plus the server handler."""

from .bridge import LoopAffinity, to_registry_tools
from .client import McpClient, McpTool, McpToolResult
from .jsonrpc import McpError
from .manager import McpManager, McpServerConfig, load_configs
from .server import McpReply, McpServer, ServerTool, ToolExecutionError, parse_error_reply
from .transport import StreamableHttpTransport, StdioTransport, Transport

__all__ = [
    "LoopAffinity",
    "McpClient",
    "McpError",
    "McpManager",
    "McpReply",
    "McpServer",
    "McpServerConfig",
    "McpTool",
    "McpToolResult",
    "ServerTool",
    "StdioTransport",
    "StreamableHttpTransport",
    "ToolExecutionError",
    "Transport",
    "load_configs",
    "parse_error_reply",
    "to_registry_tools",
]
