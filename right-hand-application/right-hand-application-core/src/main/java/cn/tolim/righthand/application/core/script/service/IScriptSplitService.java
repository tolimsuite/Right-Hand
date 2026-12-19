package cn.tolim.righthand.application.core.script.service;

import cn.tolim.righthand.application.core.script.dto.ScriptSplitPreviewRequest;
import cn.tolim.righthand.application.core.script.vo.ScriptSplitConfirmVO;
import cn.tolim.righthand.application.core.script.vo.ScriptSplitPreviewVO;

public interface IScriptSplitService {

    ScriptSplitPreviewVO previewSplit(ScriptSplitPreviewRequest request, Long userId);

    ScriptSplitConfirmVO confirmSplit(ScriptSplitPreviewRequest request, Long userId);
}
