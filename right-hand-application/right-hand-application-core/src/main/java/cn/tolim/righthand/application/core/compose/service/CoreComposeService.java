package cn.tolim.righthand.application.core.compose.service;

import cn.tolim.righthand.application.core.compose.domain.ComposeCommand;
import cn.tolim.righthand.application.core.compose.domain.ComposeSubmitResult;
import cn.tolim.righthand.application.core.compose.domain.ComposeTracks;

public interface CoreComposeService {

    cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask prepare(
            ComposeCommand command, Long taskId);

    ComposeSubmitResult compose(ComposeCommand command);

    ComposeTracks buildTracks(ComposeCommand command);
}
