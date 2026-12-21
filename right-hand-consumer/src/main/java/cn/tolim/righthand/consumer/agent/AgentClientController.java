package cn.tolim.righthand.consumer.agent;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.agent.IRightHandAgentService;
import cn.tolim.righthand.application.core.agent.dto.AgentInfoRequest;
import cn.tolim.righthand.application.core.agent.dto.AgentListRequest;
import cn.tolim.righthand.application.core.agent.vo.AgentListGroupVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAgent;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.i18n.Messages;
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
@RequestMapping(API_PATH + "/agent")
public class AgentClientController extends BaseController {
    @Resource
    private IRightHandAgentService rightHandAgentService;

    @PostMapping("/info")
    public AjaxResult info(@Valid @RequestBody AgentInfoRequest request) {
        try {
            RightHandAgent agent = rightHandAgentService.getByAgentCode(request.getAgentCode());
            if (agent == null) {
                log.error(Messages.get("log.consumer.agent.agent_client_controller.1", request.getAgentCode()));
                return error(Messages.get("message.consumer.agent.agent_client_controller.1"));
            }
            return success(rightHandAgentService.toClientVO(agent));
        } catch (RuntimeException e) {
            log.error(Messages.get("log.consumer.agent.agent_client_controller.2", e.getMessage()), e);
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
            log.error(Messages.get("log.consumer.agent.agent_client_controller.3", e.getMessage()), e);
            return error(e.getMessage());
        }
    }
}
