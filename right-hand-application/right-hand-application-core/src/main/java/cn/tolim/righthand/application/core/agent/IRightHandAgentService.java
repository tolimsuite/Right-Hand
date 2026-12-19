package cn.tolim.righthand.application.core.agent;

import cn.tolim.righthand.application.core.agent.dto.AgentQueryRequest;
import cn.tolim.righthand.application.core.agent.vo.AgentInfoVO;
import cn.tolim.righthand.application.core.agent.vo.AgentListGroupVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAgent;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandAgentService extends IService<RightHandAgent> {
    RightHandAgent getByAgentCode(String agentCode);

    RightHandAgent getPromptMetaByAgentCode(String agentCode);

    RightHandAgent getByAgentCodeAndAssertBizCategory(String agentCode, String expectedBizCategoryCode);

    List<RightHandAgent> listAgents(AgentQueryRequest query);

    List<AgentListGroupVO> listEnabledAgentsGroupedForClient(List<String> bizCategoryCodes);

    List<AgentListGroupVO> listEnabledAgentsGroupedForClient(
            List<String> bizCategoryCodes, Long projectId, Long episodeId, Long userId);

    int insertAgent(RightHandAgent agent);

    int updateAgent(RightHandAgent agent);

    int deleteAgentById(Long id);

    AgentInfoVO toClientVO(RightHandAgent agent);
}
