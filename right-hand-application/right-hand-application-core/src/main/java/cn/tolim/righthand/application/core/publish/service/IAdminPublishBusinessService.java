package cn.tolim.righthand.application.core.publish.service;

import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublishItemVo;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublishUserVo;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublishWhitelistVo;
import cn.tolim.righthand.application.core.publish.dto.AdminPublishActionRequest;
import cn.tolim.righthand.application.core.publish.dto.AdminPublishListRequest;
import cn.tolim.righthand.application.core.publish.dto.AdminPublishPermissionRequest;
import cn.tolim.righthand.application.core.publish.dto.AdminPublishUserSearchRequest;
import cn.tolim.righthand.application.core.publish.dto.AdminWhitelistAddRequest;
import cn.tolim.righthand.application.core.publish.dto.AdminWhitelistQueryRequest;
import cn.tolim.righthand.application.core.publish.dto.AdminWhitelistRemoveRequest;
import java.util.List;

public interface IAdminPublishBusinessService {
    List<RightHandPublishItemVo> selectPublishList(AdminPublishListRequest request);

    void forceOnline(AdminPublishActionRequest request, String operator);

    void forceOffline(AdminPublishActionRequest request, String operator);

    void revokeAudit(AdminPublishActionRequest request, String operator);

    List<RightHandPublishWhitelistVo> selectWhitelist(AdminWhitelistQueryRequest request);

    void addWhitelist(AdminWhitelistAddRequest request, String operator);

    void removeWhitelist(AdminWhitelistRemoveRequest request, String operator);

    List<RightHandPublishUserVo> searchUsers(AdminPublishUserSearchRequest request);

    void setUserPublishPermission(AdminPublishPermissionRequest request, String operator);
}
