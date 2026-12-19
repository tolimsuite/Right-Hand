package cn.tolim.righthand.application.core.publish.service;

public interface IPublishPermissionService {
    void assertCanPublish(Long userId);
}
