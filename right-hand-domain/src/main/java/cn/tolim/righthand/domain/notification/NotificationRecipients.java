package cn.tolim.righthand.domain.notification;

import java.util.List;

public interface NotificationRecipients {

    List<String> subjectsWithPermission(String permissionCode);
}
