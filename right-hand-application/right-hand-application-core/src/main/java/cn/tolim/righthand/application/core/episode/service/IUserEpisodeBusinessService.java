package cn.tolim.righthand.application.core.episode.service;

import cn.tolim.righthand.application.core.episode.dto.UserEpisodeCreateRequest;
import cn.tolim.righthand.application.core.episode.dto.UserEpisodeQueryRequest;
import cn.tolim.righthand.application.core.episode.dto.UserEpisodeUpdateRequest;
import cn.tolim.righthand.application.core.episode.vo.UserEpisodeVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import java.util.List;

public interface IUserEpisodeBusinessService {
    List<RightHandComicEpisode> selectUserEpisodeList(UserEpisodeQueryRequest request, Long userId);

    RightHandComicEpisode selectUserEpisodeById(Long id, Long userId);

    RightHandComicEpisode insertUserEpisode(UserEpisodeCreateRequest request, Long userId);

    RightHandComicEpisode updateUserEpisode(UserEpisodeUpdateRequest request, Long userId);

    int softDeleteUserEpisodeById(Long id, Long userId);

    RightHandComicEpisode submitAudit(Long id, Long userId);

    List<UserEpisodeVO> convertToVOList(List<RightHandComicEpisode> episodes);

    UserEpisodeVO convertToVO(RightHandComicEpisode episode);
}
