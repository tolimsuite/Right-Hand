package cn.tolim.righthand.agent;

public final class ToolApprovalCodes {

    // Contract v1.8 fixes this wire code for a run that stopped because a tool call awaits a human decision.
    public static final String APPROVAL_REQUIRED = "AGENT_TOOL_APPROVAL_REQUIRED";

    private ToolApprovalCodes() {
    }
}
