package cn.tolim.righthand.application.core.compose.domain;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;

@Data
public class ComposeTracks {

    private List<ComposeFileInfo> fileInfos = new ArrayList<>();

    private List<ComposeTrackItem> videoItems = new ArrayList<>();

    private List<ComposeTrackItem> audioItems = new ArrayList<>();

    private List<ComposeTrackItem> subtitleItems = new ArrayList<>();

    private List<ComposeTrackItem> bgmItems = new ArrayList<>();

    private double totalDuration;
}
