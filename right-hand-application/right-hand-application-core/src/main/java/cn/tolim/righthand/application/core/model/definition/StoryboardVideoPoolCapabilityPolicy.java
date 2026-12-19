package cn.tolim.righthand.application.core.model.definition;

final class StoryboardVideoPoolCapabilityPolicy {
    private StoryboardVideoPoolCapabilityPolicy() {}

    static boolean rejects(String funcCode, String generateMode) {
        return ("main_storyboard_video".equals(funcCode) || "main_storyboard_video_multi_pro".equals(funcCode))
                && "start_end_to_video".equals(generateMode);
    }
}
