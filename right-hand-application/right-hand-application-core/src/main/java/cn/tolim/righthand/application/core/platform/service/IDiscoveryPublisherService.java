package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.communal.core.domain.entity.SysUser;
import java.util.Collection;
import java.util.List;

public interface IDiscoveryPublisherService {
    List<SysUser> listPublicProfiles(Collection<Long> userIds);
}
