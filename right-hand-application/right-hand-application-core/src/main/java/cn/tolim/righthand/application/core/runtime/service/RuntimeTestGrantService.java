package cn.tolim.righthand.application.core.runtime.service;

import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeTestGrant;
import cn.tolim.righthand.application.core.runtime.dto.RuntimeTestGrantRequests;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeTestGrantMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Date;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RuntimeTestGrantService {
    private final RightHandRuntimeTestGrantMapper grants;

    public RightHandRuntimeTestGrant peek(Long grantId) {
        RightHandRuntimeTestGrant grant = grants.selectById(grantId);
        if (grant == null)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_test_grant_service.1"), 404);
        return grant;
    }

    public RightHandRuntimeTestGrant create(RuntimeTestGrantRequests.Create request, Long userId) {
        RightHandRuntimeTestGrant grant = new RightHandRuntimeTestGrant();
        grant.setUserId(userId);
        grant.setAdminUserId(request.getAdminUserId());
        grant.setMemberType(request.getMemberType());
        grant.setMemberId(request.getMemberId());
        grant.setDraftDigest(request.getDraftDigest());
        grant.setExpiresAt(new Date(System.currentTimeMillis() + 10 * 60_000L));
        grant.setStatus("ISSUED");
        grant.setCreateTime(new Date());
        grant.setUpdateTime(new Date());
        grants.insert(grant);
        return grant;
    }

    public RightHandRuntimeTestGrant require(
            Long grantId, Long adminUserId, String type, Long memberId, String digest, String clientRequestId) {
        RightHandRuntimeTestGrant grant = grants
                .selectList(Wrappers.<RightHandRuntimeTestGrant>lambdaQuery()
                        .eq(RightHandRuntimeTestGrant::getId, grantId)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (grant == null
                || !Objects.equals(grant.getAdminUserId(), adminUserId)
                || !Objects.equals(grant.getMemberType(), type)
                || !Objects.equals(grant.getMemberId(), memberId)
                || !Objects.equals(grant.getDraftDigest(), digest))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.generic_runtime_service.7"), 403);
        if ("CONSUMED".equals(grant.getStatus())) {
            if (Objects.equals(grant.getClientRequestId(), clientRequestId)) return grant;
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_test_grant_service.2"), 409);
        }
        if (!"ISSUED".equals(grant.getStatus()) || grant.getExpiresAt().before(new Date()))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_test_grant_service.3"), 409);
        return grant;
    }

    public void consume(RightHandRuntimeTestGrant grant, String clientRequestId, Long runId) {
        if ("CONSUMED".equals(grant.getStatus())) {
            if (!Objects.equals(grant.getRunId(), runId))
                throw new ServiceException(
                        Messages.get("error.application_core.runtime.service.runtime_test_grant_service.4"), 409);
            return;
        }
        grant.setStatus("CONSUMED");
        grant.setClientRequestId(clientRequestId);
        grant.setRunId(runId);
        grant.setUpdateTime(new Date());
        grants.updateById(grant);
    }

    @Transactional(rollbackFor = Exception.class)
    public void reserveDelegated(
            Long grantId, Long adminUserId, Long agentId, String draftDigest, String clientRequestId) {
        RightHandRuntimeTestGrant grant = require(grantId, adminUserId, "AGENT", agentId, draftDigest, clientRequestId);
        if ("CONSUMED".equals(grant.getStatus())) return;
        grant.setStatus("CONSUMED");
        grant.setClientRequestId(clientRequestId);
        grant.setUpdateTime(new Date());
        grants.updateById(grant);
    }

    @Transactional(rollbackFor = Exception.class)
    public void bindDelegated(Long grantId, String clientRequestId, Long legacyRunId) {
        RightHandRuntimeTestGrant grant = grants
                .selectList(Wrappers.<RightHandRuntimeTestGrant>lambdaQuery()
                        .eq(RightHandRuntimeTestGrant::getId, grantId)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (grant == null
                || !"CONSUMED".equals(grant.getStatus())
                || !Objects.equals(grant.getClientRequestId(), clientRequestId))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_test_grant_service.5"), 409);
        if (grant.getRunId() != null && !Objects.equals(grant.getRunId(), legacyRunId))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_test_grant_service.6"), 409);
        grant.setRunId(legacyRunId);
        grant.setUpdateTime(new Date());
        grants.updateById(grant);
    }
}
