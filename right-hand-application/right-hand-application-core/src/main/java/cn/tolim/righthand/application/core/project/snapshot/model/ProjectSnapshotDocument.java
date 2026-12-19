package cn.tolim.righthand.application.core.project.snapshot.model;

import cn.tolim.righthand.application.core.platform.domain.RightHandAudioAsset;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicScript;
import cn.tolim.righthand.application.core.platform.domain.RightHandEpisodeEditor;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandProjectGenConfig;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneForm;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage;
import cn.tolim.righthand.application.core.platform.domain.RightHandRoleVoiceBinding;
import cn.tolim.righthand.application.core.platform.domain.RightHandScenePlot;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.rps.voice.vo.RoleVoiceBindingVO;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.Data;

@Data
public class ProjectSnapshotDocument {
    private Integer schemaVersion;
    private RightHandComicProject project;
    private List<RightHandComicEpisode> episodes = new ArrayList<>();
    private List<RightHandComicScript> scripts = new ArrayList<>();
    private List<RightHandRolePropScene> assets = new ArrayList<>();
    private List<RightHandRolePropSceneForm> forms = new ArrayList<>();
    private List<RightHandRolePropSceneFormImage> formImages = new ArrayList<>();
    private List<RightHandScenePlot> scenePlots = new ArrayList<>();
    private List<RightHandStoryboard> storyboards = new ArrayList<>();
    private List<RightHandGenRecord> generationRecords = new ArrayList<>();
    private List<RightHandAudioRecord> audioRecords = new ArrayList<>();
    private Map<Long, String> audioLipSyncStatuses = new LinkedHashMap<>();
    private List<RightHandAudioAsset> audioAssets = new ArrayList<>();
    private List<RightHandRoleVoiceBinding> voiceBindings = new ArrayList<>();
    private List<RoleVoiceBindingVO> voiceBindingViews = new ArrayList<>();
    private List<RightHandProjectGenConfig> generationConfigs = new ArrayList<>();
    private List<RightHandEpisodeEditor> editors = new ArrayList<>();
}
