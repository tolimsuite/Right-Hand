package cn.tolim.righthand.application.core.compute.mapper;

import cn.tolim.righthand.application.core.compute.domain.RightHandComputeReservation;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import org.apache.ibatis.annotations.*;

public interface RightHandComputeReservationMapper extends BaseMapper<RightHandComputeReservation> {
    @Insert(
            "INSERT INTO right_hand_compute_reservation(request_key,request_digest,task_key,project_key,engine,task_kind,state,create_time,update_time) VALUES(#{requestKey},#{requestDigest},#{taskKey},#{projectKey},#{engine},#{taskKind},'PENDING',NOW(),NOW()) ON CONFLICT DO NOTHING")
    int insertPending(RightHandComputeReservation row);

    @Select("SELECT * FROM right_hand_compute_reservation WHERE request_key=#{key} FOR UPDATE")
    RightHandComputeReservation lock(@Param("key") String key);

    @Select(
            "SELECT * FROM right_hand_compute_reservation WHERE node_key=#{nodeKey} AND state IN ('RESERVED','SUBMITTED','UNKNOWN')")
    List<RightHandComputeReservation> occupied(@Param("nodeKey") String nodeKey);

    @Insert(
            "INSERT INTO right_hand_compute_queue(request_key,queue_key) VALUES(#{key},#{queue}) ON CONFLICT DO NOTHING")
    int insertQueue(@Param("key") String key, @Param("queue") String queue);

    @Select("SELECT queue_key FROM right_hand_compute_queue WHERE request_key=#{key}")
    String queueKey(@Param("key") String key);

    @Select(
            "SELECT COUNT(*) FROM right_hand_compute_queue q JOIN right_hand_compute_reservation r ON r.request_key=q.request_key "
                    + "WHERE q.queue_key=#{queue} AND r.state='PENDING' AND q.queue_seq <= "
                    + "(SELECT queue_seq FROM right_hand_compute_queue WHERE request_key=#{key})")
    long queuePosition(@Param("key") String key, @Param("queue") String queue);
}
