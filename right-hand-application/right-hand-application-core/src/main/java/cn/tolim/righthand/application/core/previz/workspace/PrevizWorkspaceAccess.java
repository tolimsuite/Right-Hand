package cn.tolim.righthand.application.core.previz.workspace;

public interface PrevizWorkspaceAccess {
    void requireRead(Long userId, String projectId);

    void requireWrite(Long userId, String projectId);
}
