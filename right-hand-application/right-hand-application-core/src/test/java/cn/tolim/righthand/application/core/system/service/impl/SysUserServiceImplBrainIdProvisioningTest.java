package cn.tolim.righthand.application.core.system.service.impl;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cn.tolim.righthand.application.core.platform.domain.RightHandUserProfile;
import cn.tolim.righthand.application.core.platform.service.IRightHandUserProfileService;
import cn.tolim.righthand.application.core.system.mapper.SysRoleMapper;
import cn.tolim.righthand.application.core.system.mapper.SysUserMapper;
import cn.tolim.righthand.application.core.system.mapper.SysUserRoleMapper;
import cn.tolim.righthand.communal.core.domain.entity.SysRole;
import cn.tolim.righthand.communal.core.domain.entity.SysUser;
import cn.tolim.righthand.core.domain.SysUserRole;
import cn.tolim.righthand.core.service.ISysConfigService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

class SysUserServiceImplBrainIdProvisioningTest {

    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final SysRoleMapper roleMapper = mock(SysRoleMapper.class);
    private final SysUserRoleMapper userRoleMapper = mock(SysUserRoleMapper.class);
    private final ISysConfigService configService = mock(ISysConfigService.class);
    private final Validator validator = mock(Validator.class);
    private final IRightHandUserProfileService userProfileService = mock(IRightHandUserProfileService.class);
    private SysUserServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new SysUserServiceImpl();
        ReflectionTestUtils.setField(service, "userMapper", userMapper);
        ReflectionTestUtils.setField(service, "roleMapper", roleMapper);
        ReflectionTestUtils.setField(service, "userRoleMapper", userRoleMapper);
        ReflectionTestUtils.setField(service, "configService", configService);
        ReflectionTestUtils.setField(service, "validator", validator);
        ReflectionTestUtils.setField(service, "userProfileService", userProfileService);
    }

    @Test
    void createsUserWithCommonRoleAndRightHandProfileOnFirstLogin() {
        SysUser candidate = candidate("brainid-new-user");
        candidate.setNickName("New User");
        candidate.setEmail("new.user@example.local");
        candidate.setPhonenumber("13800001234");
        candidate.setAvatar("https://avatar.example.local/new.png");
        candidate.setSex("1");
        candidate.setRoleIds(new Long[] {1L});
        when(userMapper.selectUserByUserNameIncludingDeleted("brainid-new-user"))
                .thenReturn(null);
        when(roleMapper.selectRoleByRoleKey("common")).thenReturn(commonRole());
        when(userMapper.insertUser(any(SysUser.class))).thenAnswer(invocation -> {
            SysUser inserted = invocation.getArgument(0);
            inserted.setUserId(101L);
            return 1;
        });
        when(userProfileService.insertRightHandUserProfile(any(RightHandUserProfile.class)))
                .thenReturn(1);
        SysUser loaded = activeUser(101L, "brainid-new-user");
        when(userMapper.selectUserByUserName("brainid-new-user")).thenReturn(loaded);

        SysUser result = service.provisionBrainIdUser(candidate);

        assertSame(loaded, result);
        ArgumentCaptor<SysUser> userCaptor = ArgumentCaptor.forClass(SysUser.class);
        verify(userMapper).insertUser(userCaptor.capture());
        SysUser inserted = userCaptor.getValue();
        assertEquals(101L, inserted.getUserId());
        assertEquals("brainid-new-user", inserted.getUserName());
        assertEquals("New User", inserted.getNickName());
        assertEquals("new.user@example.local", inserted.getEmail());
        assertEquals("13800001234", inserted.getPhonenumber());
        assertEquals("https://avatar.example.local/new.png", inserted.getAvatar());
        assertEquals("1", inserted.getSex());
        assertEquals("0", inserted.getStatus());
        assertEquals("0", inserted.getDelFlag());
        assertEquals("brainid", inserted.getCreateBy());
        assertNotNull(inserted.getCreateTime());
        assertNull(inserted.getUserType());
        assertNull(inserted.getPassword());
        assertArrayEquals(new Long[] {2L}, inserted.getRoleIds());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<SysUserRole>> linksCaptor = ArgumentCaptor.forClass(List.class);
        verify(userRoleMapper).batchUserRole(linksCaptor.capture());
        List<SysUserRole> links = linksCaptor.getValue();
        assertEquals(1, links.size());
        assertEquals(101L, links.get(0).getUserId());
        assertEquals(2L, links.get(0).getRoleId());

        ArgumentCaptor<RightHandUserProfile> profileCaptor = ArgumentCaptor.forClass(RightHandUserProfile.class);
        verify(userProfileService).insertRightHandUserProfile(profileCaptor.capture());
        RightHandUserProfile profile = profileCaptor.getValue();
        assertEquals(101L, profile.getUserId());
        assertEquals(new BigDecimal("0.00"), profile.getBalance());
        assertEquals(new BigDecimal("0.00"), profile.getFrozenBalance());
        assertEquals(new BigDecimal("0.00"), profile.getTotalConsumption());
        assertEquals("normal", profile.getMemberLevel());
        assertEquals(0, profile.getBalanceReminderAvailable());
        assertEquals(1, profile.getPublishEnabled());
        assertEquals("0", profile.getDelFlag());
        assertEquals("brainid", profile.getCreateBy());
        assertNotNull(profile.getCreateTime());

        InOrder order = inOrder(userMapper, roleMapper, userProfileService);
        order.verify(userMapper).lockBrainIdUserProvision("brainid-new-user");
        order.verify(userMapper).selectUserByUserNameIncludingDeleted("brainid-new-user");
        order.verify(roleMapper).selectRoleByRoleKey("common");
        order.verify(userMapper).insertUser(any(SysUser.class));
        order.verify(userProfileService).insertRightHandUserProfile(any(RightHandUserProfile.class));
        order.verify(userMapper).selectUserByUserName("brainid-new-user");
    }

    @Test
    void repeatLoginReturnsExistingUserWithoutOverwritingAdministratorChanges() {
        SysUser existing = activeUser(7L, "existing-user");
        existing.setNickName("Edited By Admin");
        existing.setEmail("admin.edited@example.local");
        existing.setPhonenumber("13900000000");
        existing.setSex("1");
        when(userMapper.selectUserByUserNameIncludingDeleted("existing-user")).thenReturn(existing);
        SysUser candidate = candidate("existing-user");
        candidate.setNickName("BrainID Name");
        candidate.setEmail("brainid@example.local");
        candidate.setPhonenumber("13800000000");
        candidate.setSex("0");

        SysUser result = service.provisionBrainIdUser(candidate);

        assertSame(existing, result);
        assertEquals("Edited By Admin", existing.getNickName());
        assertEquals("admin.edited@example.local", existing.getEmail());
        assertEquals("13900000000", existing.getPhonenumber());
        assertEquals("1", existing.getSex());
        verify(userMapper).lockBrainIdUserProvision("existing-user");
        verify(userMapper, never()).insertUser(any(SysUser.class));
        verify(userMapper, never()).updateUser(any(SysUser.class));
        verifyNoInteractions(roleMapper, userRoleMapper, userProfileService, configService, validator);
    }

    @Test
    void disabledUserIsReturnedWithoutRestoreOrOverwrite() {
        SysUser existing = activeUser(8L, "disabled-user");
        existing.setStatus("1");
        existing.setNickName("Keep Me");
        when(userMapper.selectUserByUserNameIncludingDeleted("disabled-user")).thenReturn(existing);
        SysUser candidate = candidate("disabled-user");
        candidate.setNickName("Replacement");
        candidate.setRoleIds(new Long[] {1L});

        SysUser result = service.provisionBrainIdUser(candidate);

        assertSame(existing, result);
        assertEquals("1", existing.getStatus());
        assertEquals("Keep Me", existing.getNickName());
        assertNull(existing.getRoleIds());
        verify(userMapper, never()).insertUser(any(SysUser.class));
        verifyNoInteractions(roleMapper, userRoleMapper, userProfileService);
    }

    @Test
    void deletedUserIsReturnedWithoutRestoreOrOverwrite() {
        SysUser existing = activeUser(9L, "deleted-user");
        existing.setDelFlag("2");
        existing.setNickName("Keep Me");
        when(userMapper.selectUserByUserNameIncludingDeleted("deleted-user")).thenReturn(existing);

        SysUser result = service.provisionBrainIdUser(candidate("deleted-user"));

        assertSame(existing, result);
        assertEquals("2", existing.getDelFlag());
        assertEquals("Keep Me", existing.getNickName());
        verify(userMapper, never()).insertUser(any(SysUser.class));
        verifyNoInteractions(roleMapper, userRoleMapper, userProfileService);
    }

    @Test
    void missingDefaultOrdinaryRoleFailsWithoutCreatingAnyAccountRows() {
        when(userMapper.selectUserByUserNameIncludingDeleted("new-user")).thenReturn(null);
        when(roleMapper.selectRoleByRoleKey("common")).thenReturn(null);

        ServiceException failure =
                assertThrows(ServiceException.class, () -> service.provisionBrainIdUser(candidate("new-user")));

        assertEquals(
                Messages.get("error.application_core.system.service.impl.sys_user_service_impl.5"),
                failure.getMessage());
        verify(userMapper, never()).insertUser(any(SysUser.class));
        verify(userMapper, never()).selectUserByUserName("new-user");
        verifyNoInteractions(userRoleMapper, userProfileService);
    }

    @Test
    void administratorRoleCannotBeAssignedByDefault() {
        SysRole adminRole = new SysRole();
        adminRole.setRoleId(1L);
        adminRole.setRoleKey("common");
        adminRole.setStatus("0");
        adminRole.setDelFlag("0");
        when(userMapper.selectUserByUserNameIncludingDeleted("new-user")).thenReturn(null);
        when(roleMapper.selectRoleByRoleKey("common")).thenReturn(adminRole);

        ServiceException failure =
                assertThrows(ServiceException.class, () -> service.provisionBrainIdUser(candidate("new-user")));

        assertEquals(
                Messages.get("error.application_core.system.service.impl.sys_user_service_impl.5"),
                failure.getMessage());
        verify(userMapper, never()).insertUser(any(SysUser.class));
    }

    @Test
    void profileFailurePropagatesSoProvisioningRollsBack() {
        when(userMapper.selectUserByUserNameIncludingDeleted("new-user")).thenReturn(null);
        when(roleMapper.selectRoleByRoleKey("common")).thenReturn(commonRole());
        when(userMapper.insertUser(any(SysUser.class))).thenAnswer(invocation -> {
            SysUser inserted = invocation.getArgument(0);
            inserted.setUserId(102L);
            return 1;
        });
        when(userProfileService.insertRightHandUserProfile(any(RightHandUserProfile.class)))
                .thenReturn(0);

        ServiceException failure =
                assertThrows(ServiceException.class, () -> service.provisionBrainIdUser(candidate("new-user")));

        assertEquals(
                Messages.get("error.application_core.system.service.impl.sys_user_service_impl.3"),
                failure.getMessage());
        verify(userRoleMapper).batchUserRole(anyList());
        verify(userMapper, never()).selectUserByUserName("new-user");
    }

    @Test
    void userInsertWithoutRowsFailsWithoutRoleOrProfileWrites() {
        when(userMapper.selectUserByUserNameIncludingDeleted("new-user")).thenReturn(null);
        when(roleMapper.selectRoleByRoleKey("common")).thenReturn(commonRole());
        when(userMapper.insertUser(any(SysUser.class))).thenReturn(0);

        ServiceException failure =
                assertThrows(ServiceException.class, () -> service.provisionBrainIdUser(candidate("new-user")));

        assertEquals(
                Messages.get("error.application_core.system.service.impl.sys_user_service_impl.6"),
                failure.getMessage());
        verifyNoInteractions(userRoleMapper, userProfileService);
    }

    @Test
    void provisioningIsTransactionalAcrossUserRoleAndProfileWrites() throws NoSuchMethodException {
        Transactional annotation = SysUserServiceImpl.class
                .getMethod("provisionBrainIdUser", SysUser.class)
                .getAnnotation(Transactional.class);

        assertNotNull(annotation);
        assertTrue(Arrays.asList(annotation.rollbackFor()).contains(Exception.class));
    }

    private static SysUser candidate(String userName) {
        SysUser candidate = new SysUser();
        candidate.setUserName(userName);
        return candidate;
    }

    private static SysUser activeUser(Long userId, String userName) {
        SysUser user = new SysUser();
        user.setUserId(userId);
        user.setUserName(userName);
        user.setStatus("0");
        user.setDelFlag("0");
        return user;
    }

    private static SysRole commonRole() {
        SysRole role = new SysRole();
        role.setRoleId(2L);
        role.setRoleKey("common");
        role.setStatus("0");
        role.setDelFlag("0");
        return role;
    }
}
