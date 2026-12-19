package cn.tolim.righthand.application.core.discovery.service;

import cn.tolim.righthand.application.core.discovery.dto.AdminDiscoveryPageRequest;
import cn.tolim.righthand.application.core.discovery.dto.AdminDiscoveryReviewRequest;
import cn.tolim.righthand.application.core.discovery.dto.AdminDiscoverySaveRequest;
import cn.tolim.righthand.application.core.discovery.dto.AdminDiscoveryUpdateRequest;
import cn.tolim.righthand.application.core.discovery.dto.DiscoveryPageRequest;
import cn.tolim.righthand.application.core.discovery.dto.UserDiscoveryPageRequest;
import cn.tolim.righthand.application.core.discovery.dto.UserDiscoveryResubmitRequest;
import cn.tolim.righthand.application.core.discovery.dto.UserDiscoverySubmitRequest;
import cn.tolim.righthand.application.core.discovery.vo.DiscoveryManageVO;
import cn.tolim.righthand.application.core.discovery.vo.DiscoveryPageResult;
import cn.tolim.righthand.application.core.discovery.vo.DiscoveryPublicVO;

public interface IDiscoveryMediaBusinessService {
    DiscoveryPageResult<DiscoveryPublicVO> pagePublic(DiscoveryPageRequest request);

    DiscoveryPublicVO getPublic(Long id);

    Long submitUser(UserDiscoverySubmitRequest request, Long userId, String username);

    DiscoveryPageResult<DiscoveryManageVO> pageUser(UserDiscoveryPageRequest request, Long userId);

    DiscoveryManageVO getUser(Long id, Long userId);

    void resubmitUser(UserDiscoveryResubmitRequest request, Long userId, String username);

    void deleteUser(Long id, Long userId, String username);

    DiscoveryPageResult<DiscoveryManageVO> pageAdmin(AdminDiscoveryPageRequest request);

    DiscoveryManageVO getAdmin(Long id);

    Long createAdmin(AdminDiscoverySaveRequest request, Long operatorId, String operatorName);

    void updateAdmin(AdminDiscoveryUpdateRequest request, Long operatorId, String operatorName);

    void reviewAdmin(AdminDiscoveryReviewRequest request, Long operatorId, String operatorName);

    void deleteAdmin(Long id, Long operatorId, String operatorName);
}
