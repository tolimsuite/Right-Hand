package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.billing.service.IAccountUpdateService;
import cn.tolim.righthand.application.core.platform.domain.RightHandUserProfile;
import cn.tolim.righthand.application.core.platform.domain.dto.BalanceAdjustDto;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandUserProfileVo;
import cn.tolim.righthand.application.core.platform.service.IRightHandUserProfileService;
import cn.tolim.righthand.application.core.user.dto.AdminUserCreateRequest;
import cn.tolim.righthand.application.core.user.service.IAdminUserCreateService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.constant.CacheConstants;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.core.domain.entity.SysUser;
import cn.tolim.righthand.communal.core.domain.model.LoginUser;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.utils.poi.ExcelUtil;
import cn.tolim.righthand.core.service.ISysUserService;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.page.TableDataInfo;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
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
@RequestMapping(API_PATH + "/extenduserprofile")
public class RightHandUserProfileController extends BaseController {
    @Autowired
    private IRightHandUserProfileService rightHandUserProfileService;

    @Autowired
    private IAccountUpdateService accountUpdateService;

    @Autowired
    private ISysUserService userService;

    @Autowired
    private IAdminUserCreateService adminUserCreateService;

    @Autowired
    private RedisCache redisCache;

    @PreAuthorize("@ss.hasPermi('right-hand:extenduserprofile:list')")
    @GetMapping("/list")
    public TableDataInfo list(RightHandUserProfileVo query) {
        startPage();
        List<RightHandUserProfileVo> list = rightHandUserProfileService.selectUserProfileVoList(query);
        return getDataTable(list);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:extenduserprofile:edit')")
    @Log(title = "用户余额调整", businessType = BusinessType.UPDATE)
    @PostMapping("/adjustBalance")
    public AjaxResult adjustBalance(@RequestBody BalanceAdjustDto dto) {
        if (Objects.isNull(dto) || Objects.isNull(dto.getUserId())) {
            log.info(Messages.get("log.mgt.platform.controller.right_hand_user_profile_controller.1"));
            return AjaxResult.error(Messages.get("message.consumer.rps.rps_controller.1"));
        }
        if (Objects.isNull(dto.getAmount()) || dto.getAmount().signum() <= 0) {
            log.info(Messages.get(
                    "log.mgt.platform.controller.right_hand_user_profile_controller.2",
                    dto.getUserId(),
                    dto.getAmount()));
            return AjaxResult.error(
                    Messages.get("message.mgt.platform.controller.right_hand_user_profile_controller.2"));
        }
        if (StrUtil.isBlank(dto.getAdjustType())) {
            log.info(Messages.get("log.mgt.platform.controller.right_hand_user_profile_controller.3", dto.getUserId()));
            return AjaxResult.error(
                    Messages.get("message.mgt.platform.controller.right_hand_user_profile_controller.3"));
        }
        boolean isAdd = Objects.equals("add", dto.getAdjustType());
        boolean isDeduct = Objects.equals("deduct", dto.getAdjustType());
        if (!isAdd && !isDeduct) {
            log.info(Messages.get(
                    "log.mgt.platform.controller.right_hand_user_profile_controller.4",
                    dto.getUserId(),
                    dto.getAdjustType()));
            return AjaxResult.error(
                    Messages.get("message.mgt.platform.controller.right_hand_user_profile_controller.4"));
        }
        BigDecimal delta = isAdd ? dto.getAmount() : dto.getAmount().negate();
        String traceId = "admin_adjust_" + UUID.randomUUID().toString().replace("-", "");
        String bizName = "管理员调整" + (StrUtil.isBlank(dto.getReason()) ? "" : "：" + dto.getReason());
        accountUpdateService.adminAdjust(dto.getUserId(), delta, traceId, bizName);
        return AjaxResult.success(Messages.get("message.mgt.platform.controller.right_hand_user_profile_controller.1"));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:extenduserprofile:edit')")
    @Log(title = "用户封禁状态", businessType = BusinessType.UPDATE)
    @PutMapping("/changeStatus")
    public AjaxResult changeStatus(@RequestBody SysUser body) {
        if (Objects.isNull(body) || Objects.isNull(body.getUserId())) {
            return AjaxResult.error(Messages.get("message.consumer.rps.rps_controller.1"));
        }
        if (!Objects.equals("0", body.getStatus()) && !Objects.equals("1", body.getStatus())) {
            return AjaxResult.error(
                    Messages.get("message.mgt.platform.controller.right_hand_user_profile_controller.5"));
        }
        SysUser update = new SysUser();
        update.setUserId(body.getUserId());
        update.setStatus(body.getStatus());
        int rows = userService.updateUserStatus(update);
        if (rows > 0 && Objects.equals("1", body.getStatus())) {
            int kicked = kickOfflineByUserId(body.getUserId());
            log.info(Messages.get(
                    "log.mgt.platform.controller.right_hand_user_profile_controller.5", body.getUserId(), kicked));
        }
        return toAjax(rows);
    }

    @PreAuthorize("@ss.hasPermi('right-hand:extenduserprofile:remove')")
    @Log(title = "删除用户", businessType = BusinessType.DELETE)
    @DeleteMapping("/user/{userId}")
    public AjaxResult deleteUser(@PathVariable("userId") Long userId) {
        if (Objects.isNull(userId)) {
            return AjaxResult.error(Messages.get("message.consumer.rps.rps_controller.1"));
        }
        int kicked = kickOfflineByUserId(userId);
        RightHandUserProfile profile = rightHandUserProfileService.getByUserId(userId);
        if (Objects.nonNull(profile)) {
            RightHandUserProfile upd = new RightHandUserProfile();
            upd.setId(profile.getId());
            upd.setDelFlag("2");
            rightHandUserProfileService.updateRightHandUserProfile(upd);
        }
        int rows = userService.deleteUserById(userId);
        log.info(Messages.get("log.mgt.platform.controller.right_hand_user_profile_controller.6", userId, kicked));
        return toAjax(rows);
    }

    private int kickOfflineByUserId(Long userId) {
        if (Objects.isNull(userId)) {
            return 0;
        }
        int count = 0;
        try {
            Collection<String> keys = redisCache.keys(CacheConstants.LOGIN_TOKEN_KEY + "*");
            if (Objects.isNull(keys) || keys.isEmpty()) {
                return 0;
            }
            for (String key : keys) {
                LoginUser loginUser = redisCache.getCacheObject(key);
                if (Objects.nonNull(loginUser)
                        && Objects.nonNull(loginUser.getUserId())
                        && Objects.equals(userId, loginUser.getUserId())) {
                    redisCache.deleteObject(key);
                    count++;
                }
            }
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.mgt.platform.controller.right_hand_user_profile_controller.7", userId, e.getMessage()));
        }
        return count;
    }

    @PreAuthorize("@ss.hasPermi('right-hand:extenduserprofile:export')")
    @Log(title = "用户扩展信息", businessType = BusinessType.EXPORT)
    @PostMapping("/export")
    public void export(HttpServletResponse response, RightHandUserProfile rightHandUserProfile) {
        List<RightHandUserProfile> list =
                rightHandUserProfileService.selectRightHandUserProfileList(rightHandUserProfile);
        ExcelUtil<RightHandUserProfile> util = new ExcelUtil<RightHandUserProfile>(RightHandUserProfile.class);
        util.exportExcel(response, list, "用户扩展信息数据");
    }

    @PreAuthorize("@ss.hasPermi('right-hand:extenduserprofile:query')")
    @GetMapping(value = "/{id}")
    public AjaxResult getInfo(@PathVariable("id") Long id) {
        return success(rightHandUserProfileService.selectRightHandUserProfileById(id));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:extenduserprofile:add')")
    @Log(title = "新增 C 端用户", businessType = BusinessType.INSERT, isSaveResponseData = false)
    @PostMapping
    public AjaxResult add(@Valid @RequestBody AdminUserCreateRequest request) {
        return success(adminUserCreateService.createUser(request, getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:extenduserprofile:edit')")
    @Log(title = "用户扩展信息", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RightHandUserProfile rightHandUserProfile) {
        rightHandUserProfile.setBalance(null);
        rightHandUserProfile.setFrozenBalance(null);
        rightHandUserProfile.setMemberLevel(null);
        rightHandUserProfile.setMemberExpireTime(null);
        rightHandUserProfile.setTotalConsumption(null);
        rightHandUserProfile.setUserId(null);
        return toAjax(rightHandUserProfileService.updateRightHandUserProfile(rightHandUserProfile));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:extenduserprofile:remove')")
    @Log(title = "用户扩展信息", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return AjaxResult.error(
                403, Messages.get("message.mgt.platform.controller.right_hand_user_profile_controller.6"));
    }
}
