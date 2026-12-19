package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandComicEpisodeService extends IService<RightHandComicEpisode> {
    public RightHandComicEpisode selectRightHandComicEpisodeById(Long id);

    public List<RightHandComicEpisode> selectRightHandComicEpisodeList(RightHandComicEpisode rightHandComicEpisode);

    public int insertRightHandComicEpisode(RightHandComicEpisode rightHandComicEpisode);

    public int updateRightHandComicEpisode(RightHandComicEpisode rightHandComicEpisode);

    public int deleteRightHandComicEpisodeByIds(Long[] ids);

    public int deleteRightHandComicEpisodeById(Long id);
}
