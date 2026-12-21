package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandRoleVoiceBinding;
import cn.tolim.righthand.application.core.platform.service.IRightHandRoleVoiceBindingService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.communal.utils.poi.ExcelUtil;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.page.TableDataInfo;
import cn.tolim.righthand.support.result.AjaxResult;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Objects;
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
@RequestMapping(API_PATH + "/role-voice-binding")
public class RightHandRoleVoiceBindingController extends BaseController {
    private static final String DEL_FLAG_NORMAL = "0";

    private static final String DEL_FLAG_DELETED = "2";

    @Autowired
    private IRightHandRoleVoiceBindingService bindingService;

    @PreAuthorize("@ss.hasPermi('right-hand:role-voice-binding:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandRoleVoiceBinding query) {
        startPage();
        return getDataTable(bindingService.list(buildQueryWrapper(query)));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:role-voice-binding:export')")
    @Log(title = "角色音色绑定", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandRoleVoiceBinding query) {
        List<RightHandRoleVoiceBinding> list = bindingService.list(buildQueryWrapper(query));
        ExcelUtil<RightHandRoleVoiceBinding> util = new ExcelUtil<>(RightHandRoleVoiceBinding.class);
        util.exportExcel(response, list, "角色音色绑定");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:role-voice-binding:query')")
    @GetMapping("/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        if (Objects.isNull(id)) {
            return error(Messages.get("message.mgt.platform.controller.right_hand_role_voice_binding_controller.1"));
        }
        RightHandRoleVoiceBinding entity = bindingService.getById(id);
        if (Objects.isNull(entity)) {
            return error(Messages.get("message.mgt.platform.controller.right_hand_role_voice_binding_controller.2"));
        }
        return success(entity);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:role-voice-binding:edit')")
    @Log(title = "角色音色绑定", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandRoleVoiceBinding request) {
        if (Objects.isNull(request) || Objects.isNull(request.getId())) {
            return error(Messages.get("message.mgt.platform.controller.right_hand_role_voice_binding_controller.1"));
        }
        RightHandRoleVoiceBinding existing = bindingService.getById(request.getId());
        if (Objects.isNull(existing) || !Objects.equals(DEL_FLAG_NORMAL, existing.getDelFlag())) {
            return error(Messages.get("message.mgt.platform.controller.right_hand_role_voice_binding_controller.2"));
        }
        RightHandRoleVoiceBinding update = new RightHandRoleVoiceBinding();
        update.setId(request.getId());
        update.setStatus(StrUtil.isNotBlank(request.getStatus()) ? request.getStatus() : existing.getStatus());
        update.setOverrideSpeed(request.getOverrideSpeed());
        update.setOverridePitch(request.getOverridePitch());
        update.setOverrideEmotion(request.getOverrideEmotion());
        if (Objects.nonNull(request.getRemark())) {
            update.setRemark(request.getRemark());
        }
        update.setUpdateBy(SecurityUtils.getUsername());
        update.setUpdateTime(DateUtils.getNowDate());
        return toAjax(bindingService.updateById(update) ? 1 : 0);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:role-voice-binding:remove')")
    @Log(title = "角色音色绑定", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        if (ids == null || ids.length == 0) {
            return error(Messages.get("message.mgt.platform.controller.right_hand_role_voice_binding_controller.1"));
        }
        int count = 0;
        String operator = SecurityUtils.getUsername();
        for (Long id : ids) {
            if (Objects.isNull(id)) {
                continue;
            }
            RightHandRoleVoiceBinding update = new RightHandRoleVoiceBinding();
            update.setId(id);
            update.setDelFlag(DEL_FLAG_DELETED);
            update.setUpdateBy(operator);
            update.setUpdateTime(DateUtils.getNowDate());
            if (bindingService.updateById(update)) {
                count++;
            }
        }
        return toAjax(count);
    }

    private LambdaQueryWrapper<RightHandRoleVoiceBinding> buildQueryWrapper(RightHandRoleVoiceBinding q) {
        LambdaQueryWrapper<RightHandRoleVoiceBinding> wrapper = Wrappers.lambdaQuery();
        if (Objects.nonNull(q) && StrUtil.isNotBlank(q.getDelFlag())) {
            wrapper.eq(RightHandRoleVoiceBinding::getDelFlag, q.getDelFlag());
        } else {
            wrapper.eq(RightHandRoleVoiceBinding::getDelFlag, DEL_FLAG_NORMAL);
        }
        if (Objects.nonNull(q)) {
            if (Objects.nonNull(q.getUserId())) {
                wrapper.eq(RightHandRoleVoiceBinding::getUserId, q.getUserId());
            }
            if (Objects.nonNull(q.getProjectId())) {
                wrapper.eq(RightHandRoleVoiceBinding::getProjectId, q.getProjectId());
            }
            if (Objects.nonNull(q.getEpisodeId())) {
                wrapper.eq(RightHandRoleVoiceBinding::getEpisodeId, q.getEpisodeId());
            }
            if (Objects.nonNull(q.getAssetId())) {
                wrapper.eq(RightHandRoleVoiceBinding::getAssetId, q.getAssetId());
            }
            if (Objects.nonNull(q.getVoiceLibraryId())) {
                wrapper.eq(RightHandRoleVoiceBinding::getVoiceLibraryId, q.getVoiceLibraryId());
            }
            if (Objects.nonNull(q.getModelId())) {
                wrapper.eq(RightHandRoleVoiceBinding::getModelId, q.getModelId());
            }
            if (Objects.nonNull(q.getProviderId())) {
                wrapper.eq(RightHandRoleVoiceBinding::getProviderId, q.getProviderId());
            }
            if (StrUtil.isNotBlank(q.getStatus())) {
                wrapper.eq(RightHandRoleVoiceBinding::getStatus, q.getStatus());
            }
            if (StrUtil.isNotBlank(q.getGender())) {
                wrapper.eq(RightHandRoleVoiceBinding::getGender, q.getGender());
            }
            if (StrUtil.isNotBlank(q.getLanguage())) {
                wrapper.eq(RightHandRoleVoiceBinding::getLanguage, q.getLanguage());
            }
            if (StrUtil.isNotBlank(q.getVoiceName())) {
                wrapper.like(RightHandRoleVoiceBinding::getVoiceName, q.getVoiceName());
            }
            if (StrUtil.isNotBlank(q.getVoiceCode())) {
                wrapper.like(RightHandRoleVoiceBinding::getVoiceCode, q.getVoiceCode());
            }
        }
        wrapper.orderByDesc(RightHandRoleVoiceBinding::getId);
        return wrapper;
    }
}
