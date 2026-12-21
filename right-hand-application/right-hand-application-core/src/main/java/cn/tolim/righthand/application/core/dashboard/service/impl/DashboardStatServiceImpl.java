package cn.tolim.righthand.application.core.dashboard.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.tolim.righthand.application.core.dashboard.service.IDashboardStatService;
import cn.tolim.righthand.application.core.dashboard.vo.DashboardOverviewVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.communal.constant.CacheConstants;
import cn.tolim.righthand.communal.core.domain.entity.SysUser;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.core.service.ISysUserService;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Collection;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class DashboardStatServiceImpl implements IDashboardStatService {

    private static final String DEL_FLAG_NORMAL = "0";

    private static final String USER_STATUS_ENABLED = "0";

    private static final Integer PROJECT_STATUS_MAKING = 1;

    private static final Integer GEN_STATUS_PROCESSING = 0;
    private static final Integer GEN_STATUS_SUCCESS = 1;
    private static final Integer GEN_STATUS_FAILED = 2;

    @Autowired
    private IRightHandComicProjectService rightHandComicProjectService;

    @Autowired
    private IRightHandComicEpisodeService rightHandComicEpisodeService;

    @Autowired
    private IRightHandStoryboardService rightHandStoryboardService;

    @Autowired
    private IRightHandGenRecordService rightHandGenRecordService;

    @Autowired
    private ISysUserService sysUserService;

    @Autowired
    private RedisCache redisCache;

    @Override
    public DashboardOverviewVO getOverview() {
        long userTotal = 0L;
        long userEnabled = 0L;
        try {
            List<SysUser> users = sysUserService.selectUserList(new SysUser());
            if (CollectionUtil.isNotEmpty(users)) {
                userTotal = users.size();
                userEnabled = users.stream()
                        .filter(u -> USER_STATUS_ENABLED.equals(u.getStatus()))
                        .count();
            }
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.application_core.dashboard.service.impl.dashboard_stat_service_impl.1", e.getMessage()));
        }

        long online = 0L;
        try {
            Collection<String> keys = redisCache.keys(CacheConstants.LOGIN_TOKEN_KEY + "*");
            online = keys == null ? 0L : keys.size();
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.application_core.dashboard.service.impl.dashboard_stat_service_impl.2", e.getMessage()));
        }

        long projectTotal = rightHandComicProjectService.count(
                Wrappers.<RightHandComicProject>lambdaQuery().eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL));
        long projectMaking = rightHandComicProjectService.count(Wrappers.<RightHandComicProject>lambdaQuery()
                .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL)
                .eq(RightHandComicProject::getStatus, PROJECT_STATUS_MAKING));
        long episodeTotal = rightHandComicEpisodeService.count(
                Wrappers.<RightHandComicEpisode>lambdaQuery().eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL));
        long storyboardTotal = rightHandStoryboardService.count(
                Wrappers.<RightHandStoryboard>lambdaQuery().eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL));

        long genTotal = rightHandGenRecordService.count(
                Wrappers.<RightHandGenRecord>lambdaQuery().eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL));
        long genSuccess = rightHandGenRecordService.count(Wrappers.<RightHandGenRecord>lambdaQuery()
                .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                .eq(RightHandGenRecord::getStatus, GEN_STATUS_SUCCESS));
        long genProcessing = rightHandGenRecordService.count(Wrappers.<RightHandGenRecord>lambdaQuery()
                .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                .eq(RightHandGenRecord::getStatus, GEN_STATUS_PROCESSING));
        long genFailed = rightHandGenRecordService.count(Wrappers.<RightHandGenRecord>lambdaQuery()
                .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                .eq(RightHandGenRecord::getStatus, GEN_STATUS_FAILED));

        return DashboardOverviewVO.builder()
                .userTotal(userTotal)
                .userEnabled(userEnabled)
                .online(online)
                .projectTotal(projectTotal)
                .projectMaking(projectMaking)
                .episodeTotal(episodeTotal)
                .storyboardTotal(storyboardTotal)
                .genTotal(genTotal)
                .genSuccess(genSuccess)
                .genProcessing(genProcessing)
                .genFailed(genFailed)
                .build();
    }
}
