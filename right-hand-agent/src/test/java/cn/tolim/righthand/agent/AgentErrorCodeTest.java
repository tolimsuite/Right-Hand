package cn.tolim.righthand.agent;

import cn.tolim.righthand.communal.error.ErrorCode;
import cn.tolim.righthand.communal.error.ErrorCodeDomain;
import cn.tolim.righthand.communal.error.ErrorMessageResolver;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentErrorCodeTest {

    private static final List<Locale> SUPPORTED_LOCALES =
            List.of(Locale.SIMPLIFIED_CHINESE, Locale.ENGLISH);

    @Test
    void codesAreValidAndUniqueWithinTheAgentDomain() {
        Set<String> codes = new HashSet<>();
        Set<Integer> numbers = new HashSet<>();
        for (AgentErrorCode errorCode : AgentErrorCode.values()) {
            ErrorCode.validate(errorCode);
            assertEquals(ErrorCodeDomain.AGENT, errorCode.domain());
            assertTrue(codes.add(errorCode.code()), "duplicate code: " + errorCode.code());
            assertTrue(numbers.add(errorCode.number()), "duplicate number: " + errorCode.number());
            assertTrue(errorCode.code().matches("AGENT_5\\d{3}"));
        }
    }

    @Test
    void mapsCodesToTheRecordedHttpStatuses() {
        assertEquals(502, AgentErrorCode.INVALID_RESPONSE.httpStatus().code());
        assertEquals(409, AgentErrorCode.RUN_IN_PROGRESS.httpStatus().code());
        assertEquals(503, AgentErrorCode.AGENT_UNAVAILABLE.httpStatus().code());
        assertEquals(502, AgentErrorCode.REQUEST_FAILED.httpStatus().code());
        assertEquals(409, AgentErrorCode.CANCELLATION_REJECTED.httpStatus().code());
        assertEquals(409, AgentErrorCode.AGENT_TOOL_APPROVAL_REQUIRED.httpStatus().code());
        assertEquals(404, AgentErrorCode.TOOL_APPROVAL_NOT_FOUND.httpStatus().code());
        assertEquals(409, AgentErrorCode.TOOL_APPROVAL_DECIDED.httpStatus().code());
    }

    @Test
    void toolApprovalCodesResolveFromTheAgentBundle() {
        assertEquals("AGENT_5005", AgentErrorCode.AGENT_TOOL_APPROVAL_REQUIRED.code());
        assertEquals("AGENT_5006", AgentErrorCode.TOOL_APPROVAL_NOT_FOUND.code());
        assertEquals("AGENT_5007", AgentErrorCode.TOOL_APPROVAL_DECIDED.code());
        assertEquals("任务 11111111-1111-4111-8111-111111111111 需要人工批准工具调用后才能继续",
                ErrorMessageResolver.DEFAULT.resolve(Locale.SIMPLIFIED_CHINESE,
                        AgentErrorCode.AGENT_TOOL_APPROVAL_REQUIRED, "11111111-1111-4111-8111-111111111111"));
        assertEquals("Tool approval abc of task 11111111-1111-4111-8111-111111111111 was already decided",
                ErrorMessageResolver.DEFAULT.resolve(Locale.ENGLISH,
                        AgentErrorCode.TOOL_APPROVAL_DECIDED, "11111111-1111-4111-8111-111111111111", "abc"));
        assertEquals("AGENT_TOOL_APPROVAL_REQUIRED", ToolApprovalCodes.APPROVAL_REQUIRED);
    }

    @Test
    void messagesResolveFromTheAgentBundlePerLocale() {
        for (Locale locale : SUPPORTED_LOCALES) {
            ResourceBundle bundle = ResourceBundle.getBundle("i18n.agent.messages", locale);
            for (AgentErrorCode errorCode : AgentErrorCode.values()) {
                assertTrue(bundle.containsKey(errorCode.messageKey()),
                        "missing " + errorCode.messageKey() + " for " + locale);
            }
        }
        assertEquals("Agent 返回的响应不合法：operations",
                ErrorMessageResolver.DEFAULT.resolve(Locale.SIMPLIFIED_CHINESE,
                        AgentErrorCode.INVALID_RESPONSE, "operations"));
        assertEquals("Agent response is invalid: operations",
                ErrorMessageResolver.DEFAULT.resolve(Locale.ENGLISH,
                        AgentErrorCode.INVALID_RESPONSE, "operations"));
        assertEquals("任务 11111111-1111-4111-8111-111111111111 的 Agent 运行正在进行中",
                ErrorMessageResolver.DEFAULT.resolve(Locale.SIMPLIFIED_CHINESE,
                        AgentErrorCode.RUN_IN_PROGRESS, "11111111-1111-4111-8111-111111111111"));
        assertEquals("任务 11111111-1111-4111-8111-111111111111 已结束，Agent 拒绝取消",
                ErrorMessageResolver.DEFAULT.resolve(Locale.SIMPLIFIED_CHINESE,
                        AgentErrorCode.CANCELLATION_REJECTED, "11111111-1111-4111-8111-111111111111"));
        assertEquals("Agent rejected cancellation for task 11111111-1111-4111-8111-111111111111",
                ErrorMessageResolver.DEFAULT.resolve(Locale.ENGLISH,
                        AgentErrorCode.CANCELLATION_REJECTED, "11111111-1111-4111-8111-111111111111"));
    }
}
