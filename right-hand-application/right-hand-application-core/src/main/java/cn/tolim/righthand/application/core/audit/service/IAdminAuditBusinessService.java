package cn.tolim.righthand.application.core.audit.service;

import cn.tolim.righthand.application.core.audit.dto.AdminAuditActionRequest;
import cn.tolim.righthand.application.core.audit.dto.AdminAuditDetailRequest;
import cn.tolim.righthand.application.core.audit.dto.AdminAuditRecordQueryRequest;
import cn.tolim.righthand.application.core.audit.dto.AdminEpisodeAuditQueryRequest;
import cn.tolim.righthand.application.core.audit.dto.AdminProjectAuditQueryRequest;
import cn.tolim.righthand.application.core.audit.vo.AuditEpisodeDetailVO;
import cn.tolim.righthand.application.core.audit.vo.AuditEpisodeListVO;
import cn.tolim.righthand.application.core.audit.vo.AuditMovieDetailVO;
import cn.tolim.righthand.application.core.audit.vo.AuditProjectDetailVO;
import cn.tolim.righthand.application.core.audit.vo.AuditRecordVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import java.util.List;

public interface IAdminAuditBusinessService {

    List<RightHandComicProject> selectAuditProjectList(AdminProjectAuditQueryRequest request);

    List<RightHandComicProject> selectAuditMovieList(AdminProjectAuditQueryRequest request);

    List<AuditEpisodeListVO> selectAuditEpisodeList(AdminEpisodeAuditQueryRequest request);

    void auditProject(AdminAuditActionRequest request, String operator);

    void auditEpisode(AdminAuditActionRequest request, String operator);

    List<AuditRecordVO> selectAuditRecordList(AdminAuditRecordQueryRequest request);

    AuditProjectDetailVO getProjectAuditDetail(AdminAuditDetailRequest request);

    AuditMovieDetailVO getMovieAuditDetail(AdminAuditDetailRequest request);

    AuditEpisodeDetailVO getEpisodeAuditDetail(AdminAuditDetailRequest request);
}
