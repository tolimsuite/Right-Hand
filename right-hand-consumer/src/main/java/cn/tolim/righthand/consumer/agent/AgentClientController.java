package cn.tolim.righthand.consumer.agent;

import cn.tolim.righthand.application.core.agent.IRightHandAgentService;
import cn.tolim.righthand.application.core.agent.dto.AgentInfoRequest;
import cn.tolim.righthand.application.core.agent.dto.AgentListRequest;
import cn.tolim.righthand.application.core.agent.vo.AgentListGroupVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAgent;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/right-hand/agent")
public class AgentClientController extends BaseController {
    @Resource
    private IRightHandAgentService rightHandAgentService;

    @PostMapping("/info")
    public AjaxResult info(@Valid @RequestBody AgentInfoRequest request) {
        try {
            RightHandAgent agent = rightHandAgentService.getByAgentCode(request.getAgentCode());
            if (agent == null) {
                log.error("智能体查询: 未找到, agentCode={}", request.getAgentCode());
                return error("智能体不存在");
            }
            return success(rightHandAgentService.toClientVO(agent));
        } catch (RuntimeException e) {
            log.error("智能体查询失败: {}", e.getMessage(), e);
            return error(e.getMessage());
        }
    }

    @PostMapping("/list")
    public AjaxResult list(@RequestBody(required = false) AgentListRequest request) {
        try {
            List<String> bizCategoryCodes = request == null ? null : request.getBizCategoryCodes();
            Long projectId = request == null ? null : request.getProjectId();
            Long episodeId = request == null ? null : request.getEpisodeId();
            Long userId = SecurityUtils.getUserId();
            List<AgentListGroupVO> data = rightHandAgentService.listEnabledAgentsGroupedForClient(
                    bizCategoryCodes, projectId, episodeId, userId);
            return success(data);
        } catch (RuntimeException e) {
            log.error("智能体列表查询失败: {}", e.getMessage(), e);
            return error(e.getMessage());
        }
    }
}
