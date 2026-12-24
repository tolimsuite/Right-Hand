package cn.tolim.righthand.application.core.previz.mapper;

import cn.tolim.righthand.application.core.previz.domain.PrevizProject;
import java.util.List;
import lombok.Data;
import org.apache.ibatis.annotations.*;

public interface PrevizProjectLifecycleMapper {
    @Data
    class Receipt {
        private String projectId;
        private String requestId;
        private Long actorId;
        private String operation;
        private String requestDigest;
        private Long appliedRevision;
        private Integer deleted;
    }

    @Select(
            "SELECT id,owner_user_id,title,revision,del_flag FROM right_hand_previz_project WHERE id=#{project} FOR UPDATE")
    PrevizProject lock(String project);

    @Select(
            "SELECT project_id,request_id,actor_id,operation,request_digest,applied_revision,deleted FROM right_hand_previz_project_lifecycle_operation WHERE project_id=#{project} AND request_id=#{request}")
    Receipt receipt(@Param("project") String project, @Param("request") String request);

    @Insert(
            "INSERT INTO right_hand_previz_project_lifecycle_operation(project_id,request_id,actor_id,operation,request_digest,applied_revision,deleted) VALUES(#{projectId},#{requestId},#{actorId},#{operation},#{requestDigest},#{appliedRevision},#{deleted})")
    int insert(Receipt receipt);

    @Update(
            "UPDATE right_hand_previz_project SET del_flag=#{deleted},revision=revision+1,update_by=#{actor},update_time=NOW() WHERE id=#{project} AND revision=#{revision}")
    int transition(
            @Param("project") String project,
            @Param("actor") Long actor,
            @Param("revision") long revision,
            @Param("deleted") String deleted);

    @Select(
            "SELECT CASE WHEN EXISTS(SELECT 1 FROM right_hand_runtime_run r JOIN right_hand_chat_session s ON s.id=r.session_id WHERE s.module_code='PREVIZ_3DBOX' AND (s.base_input_json::jsonb ->> 'previzProjectId')=#{project} AND (r.status NOT IN ('SUCCEEDED','COMPLETED','FAILED','STOPPED','CANCELLED') OR EXISTS(SELECT 1 FROM right_hand_runtime_run_step t WHERE t.run_id=r.id AND t.status IN ('SUBMITTING','RUNNING','RECONCILING','UNKNOWN')) OR EXISTS(SELECT 1 FROM right_hand_runtime_run_step t JOIN right_hand_media_task m ON m.id=t.media_task_id WHERE t.run_id=r.id AND m.status NOT IN ('SUCCEEDED','SUCCESS','FAILED','CANCELLED')))) THEN 1 ELSE 0 END")
    int activeRuntime(String project);

    @Select(
            "SELECT CASE WHEN EXISTS(SELECT 1 FROM right_hand_compute_reservation WHERE project_key=#{project} AND state NOT IN ('BUILT','FAILED','CANCELLED')) THEN 1 ELSE 0 END")
    int activeCompute(String project);

    @Select("<script>"
            + "SELECT id,title,owner_user_id,revision,del_flag,update_time "
            + "FROM right_hand_previz_project "
            + "WHERE owner_user_id=#{actor} AND del_flag='2' "
            + "<if test='before != null'>AND id &lt; #{before} </if>"
            + "ORDER BY id DESC LIMIT #{limit}"
            + "</script>")
    List<PrevizProject> trash(@Param("actor") Long actor, @Param("before") String before, @Param("limit") int limit);
}
