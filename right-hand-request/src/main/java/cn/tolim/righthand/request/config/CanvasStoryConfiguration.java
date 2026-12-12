package cn.tolim.righthand.request.config;

import cn.tolim.righthand.canvas.storyboard.StoryboardService;
import cn.tolim.righthand.canvas.timeline.TimelineService;
import cn.tolim.righthand.canvas.world.WorldSceneService;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.storyboard.StoryboardRepository;
import cn.tolim.righthand.domain.timeline.TimelineClipRepository;
import cn.tolim.righthand.domain.timeline.TimelineTrackRepository;
import cn.tolim.righthand.domain.world.WorldSceneRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class CanvasStoryConfiguration {

    @Bean
    public StoryboardService storyboardService(CanvasRepository canvasRepository,
                                               StoryboardRepository storyboardRepository,
                                               ObjectMapper objectMapper) {
        return new StoryboardService(canvasRepository, storyboardRepository, objectMapper, Clock.systemUTC());
    }

    @Bean
    public TimelineService timelineService(CanvasRepository canvasRepository,
                                           TimelineTrackRepository timelineTrackRepository,
                                           TimelineClipRepository timelineClipRepository) {
        return new TimelineService(canvasRepository, timelineTrackRepository, timelineClipRepository,
                Clock.systemUTC());
    }

    @Bean
    public WorldSceneService worldSceneService(CanvasRepository canvasRepository,
                                               StoryboardRepository storyboardRepository,
                                               WorldSceneRepository worldSceneRepository,
                                               ObjectMapper objectMapper) {
        return new WorldSceneService(canvasRepository, storyboardRepository, worldSceneRepository, objectMapper,
                Clock.systemUTC());
    }
}
