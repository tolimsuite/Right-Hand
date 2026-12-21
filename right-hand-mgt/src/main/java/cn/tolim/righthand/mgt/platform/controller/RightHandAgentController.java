package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.agent.IRightHandAgentService;
import cn.tolim.righthand.application.core.agent.dto.AgentQueryRequest;
import cn.tolim.righthand.application.core.orchestration.IAiOrchestrationService;
import cn.tolim.righthand.application.core.platform.domain.RightHandAgent;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.page.TableDataInfo;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.validation.Valid;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/agent")
public class RightHandAgentController extends BaseController {
    @Autowired
    private IRightHandAgentService rightHandAgentService;

    @Autowired
    private IAiOrchestrationService orchestrationService;

    @PreAuthorize("@ss.hasPermi('right-hand:agent:list')")
    @GetMapping("/list")
    public TableDataInfo list(AgentQueryRequest query) {
        startPage();
        List<RightHandAgent> list = rightHandAgentService.listAgents(query);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:agent:list')")
    @GetMapping("/listByBizCategory")
    public AjaxResult listByBizCategory(String bizCategoryCode) {
        AgentQueryRequest q = new AgentQueryRequest();
        q.setBizCategoryCode(bizCategoryCode);
        q.setStatus(1);
        List<RightHandAgent> list = rightHandAgentService.listAgents(q);
        return success(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:agent:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandAgentService.getById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:agent:add')")
    @Log(title = "智能体配置", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@Valid @RequestBody RightHandAgent agent) {
        try {
            return toAjax(rightHandAgentService.insertAgent(agent));
        } catch (RuntimeException e) {
            log.error(Messages.get("log.mgt.platform.controller.right_hand_agent_controller.1", e.getMessage()), e);
            return error(e.getMessage());
        }
    }

    @PreAuthorize("@ss.hasPermi('right-hand:agent:edit')")
    @Log(title = "智能体配置", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@Valid @RequestBody RightHandAgent agent) {
        try {
            return toAjax(rightHandAgentService.updateAgent(agent));
        } catch (RuntimeException e) {
            log.error(Messages.get("log.mgt.platform.controller.right_hand_agent_controller.2", e.getMessage()), e);
            return error(e.getMessage());
        }
    }

    @PreAuthorize("@ss.hasPermi('right-hand:agent:remove')")
    @Log(title = "智能体配置", businessType = BusinessType.DELETE)
    @DeleteMapping("/{id}")
    public AjaxResult remove(@PathVariable("id") Long id) {
        try {
            return toAjax(orchestrationService.deleteAgentIfUnreferenced(id, SecurityUtils.getUsername()));
        } catch (RuntimeException e) {
            log.error(Messages.get("log.mgt.platform.controller.right_hand_agent_controller.3", e.getMessage()), e);
            return error(e.getMessage());
        }
    }
}
