package cn.tolim.righthand.mgt.platform.controller;

import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.poi.ExcelUtil;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.page.TableDataInfo;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.servlet.http.HttpServletResponse;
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

@RestController
@RequestMapping("/right-hand/extracttask")
@Slf4j
public class RightHandExtractTaskController extends BaseController {
    @Autowired
    private IRightHandExtractTaskService rightHandExtractTaskService;

    @Autowired
    private IAssetExtractService assetExtractService;

    @Autowired
    private IExtractBillingService extractBillingService;

    @PreAuthorize("@ss.hasPermi('right-hand:extracttask:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandExtractTask rightHandExtractTask) {
        startPage();
        List<RightHandExtractTask> list =
                rightHandExtractTaskService.selectRightHandExtractTaskList(rightHandExtractTask);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:extracttask:export')")
    @Log(title = "资产提取任务", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandExtractTask rightHandExtractTask) {
        List<RightHandExtractTask> list =
                rightHandExtractTaskService.selectRightHandExtractTaskList(rightHandExtractTask);
        ExcelUtil<RightHandExtractTask> util = new ExcelUtil<RightHandExtractTask>(RightHandExtractTask.class);
        util.exportExcel(response, list, "资产提取任务数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:extracttask:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandExtractTaskService.selectRightHandExtractTaskById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:extracttask:add')")
    @Log(title = "资产提取任务", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody RightHandExtractTask rightHandExtractTask) {
        return AjaxResult.error(403, "提取任务由业务流水线写入，禁止手动新增");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:extracttask:edit')")
    @Log(title = "资产提取任务", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandExtractTask rightHandExtractTask) {
        return AjaxResult.error(403, "提取任务关键字段与扣费联动，禁止手动修改");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:extracttask:remove')")
    @Log(title = "资产提取任务", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return AjaxResult.error(403, "提取任务禁止手动删除");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:extracttask:edit')")
    @Log(title = "资产提取任务", businessType = BusinessType.UPDATE)
    @PostMapping("/reclaim/{taskId}")
    public AjaxResult reclaimTask(@PathVariable Long taskId) {
        RightHandExtractTask task = rightHandExtractTaskService.selectRightHandExtractTaskById(taskId);
        if (task == null) {
            return AjaxResult.error("任务不存在");
        }
        String status = task.getStatus();
        if (!"PENDING".equals(status) && !"PROCESSING".equals(status)) {
            return AjaxResult.error("任务已终态（" + status + "），无需清理");
        }
        try {
            forceReclaimSingleTask(task);
            return AjaxResult.success("清理成功，taskId=" + taskId);
        } catch (Exception e) {
            return AjaxResult.error("清理失败: " + e.getMessage());
        }
    }

    private void forceReclaimSingleTask(RightHandExtractTask task) {
        Long taskId = task.getId();
        com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<RightHandExtractTask> update =
                com.baomidou.mybatisplus.core.toolkit.Wrappers.lambdaUpdate();
        update.eq(RightHandExtractTask::getId, taskId);
        update.in(RightHandExtractTask::getStatus, "PENDING", "PROCESSING");
        if (task.getBillingTraceId() == null) {
            update.isNull(RightHandExtractTask::getBillingTraceId);
        } else {
            update.eq(RightHandExtractTask::getBillingTraceId, task.getBillingTraceId());
        }
        update.set(RightHandExtractTask::getStatus, "FAILED");
        update.set(RightHandExtractTask::getErrorMessage, "管理员手动清理");
        update.set(RightHandExtractTask::getUpdateTime, new java.util.Date());
        int rows = rightHandExtractTaskService.getBaseMapper().update(null, update);
        if (rows <= 0) {
            log.warn("管理员清理任务CAS未命中，跳过退款和锁释放: taskId={}, expectedTraceId={}", taskId, task.getBillingTraceId());
            return;
        }
        if (task.getUserId() != null
                && task.getBillingTraceId() != null
                && !task.getBillingTraceId().isBlank()) {
            try {
                boolean refunded =
                        extractBillingService.refundBilling(taskId, task.getUserId(), task.getBillingTraceId());
                if (!refunded) {
                    log.warn("管理员清理任务退款未收口: taskId={}, expectedTraceId={}", taskId, task.getBillingTraceId());
                }
            } catch (Exception ex) {
                log.error("管理员清理任务退款异常: taskId={}, expectedTraceId={}", taskId, task.getBillingTraceId(), ex);
            }
        }
        assetExtractService.releaseExtractLockForTask(taskId, task.getBillingTraceId());
        assetExtractService.releaseBatchFormLocks(taskId, task.getTaskType(), task.getBillingTraceId());
    }
}
