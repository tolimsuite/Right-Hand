package cn.tolim.righthand.application.core.assistant.creative.service;

import cn.tolim.righthand.application.core.assistant.creative.dto.CreativeRequests;
import cn.tolim.righthand.application.core.assistant.creative.vo.CreativeViews;

public interface CreativePlanningService {
    CreativeViews.Strategy plan(CreativeRequests.Strategy request);
}
