package cn.tolim.righthand.application.core.script.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicScript;
import cn.tolim.righthand.application.core.script.dto.UserScriptAutoSaveRequest;
import cn.tolim.righthand.application.core.script.dto.UserScriptQueryRequest;
import cn.tolim.righthand.application.core.script.dto.UserScriptSaveRequest;
import cn.tolim.righthand.application.core.script.dto.UserScriptUploadRequest;
import java.util.List;

public interface IUserScriptBusinessService {
    List<RightHandComicScript> selectUserScriptList(UserScriptQueryRequest request, Long userId);

    RightHandComicScript selectUserScriptByProject(Long projectId, Long episodeId, Long userId);

    RightHandComicScript saveUserScript(UserScriptSaveRequest request, Long userId);

    RightHandComicScript autoSaveUserScript(UserScriptAutoSaveRequest request, Long userId);

    RightHandComicScript uploadUserScript(UserScriptUploadRequest request, Long userId);

    int softDeleteUserScriptById(Long id, Long userId);
}
