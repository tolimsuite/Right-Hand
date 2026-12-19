package cn.tolim.righthand.application.core.compute.mapper;

import cn.tolim.righthand.application.core.compute.domain.RightHandComputeNode;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface RightHandComputeNodeMapper extends BaseMapper<RightHandComputeNode> {
    @Select(
            "SELECT node_key,revision,config_json AS draft_config_json,worker_id AS draft_worker_id,credential_ciphertext AS draft_credential_ciphertext FROM right_hand_compute_node_revision WHERE node_key=#{key} AND revision=#{revision}")
    RightHandComputeNode readRevision(@Param("key") String key, @Param("revision") long revision);

    @Insert(
            "INSERT INTO right_hand_compute_node(node_key,name,pool_code,draft_config_json,revision,state,draft_worker_id,draft_credential_ciphertext,verification_json,verified_at,create_by,update_by,create_time,update_time) VALUES(#{nodeKey},#{name},#{poolCode},#{draftConfigJson},#{revision},#{state},#{draftWorkerId},#{draftCredentialCiphertext},#{verificationJson},#{verifiedAt},#{createBy},#{updateBy},#{createTime},#{updateTime}) ON CONFLICT DO NOTHING")
    int insertIfAbsent(RightHandComputeNode row);

    @Select(
            "SELECT node_key,name,pool_code,draft_config_json,revision,active_config_json,active_revision,state,health_status,health_generation,health_json,health_checked_at,draft_worker_id,draft_credential_ciphertext,verification_json,verified_at,create_by,update_by,create_time,update_time FROM right_hand_compute_node WHERE node_key=#{key} FOR UPDATE")
    RightHandComputeNode lock(@Param("key") String key);

    @Insert(
            "INSERT INTO right_hand_compute_node_revision(node_key,revision,config_json,worker_id,credential_ciphertext,verification_json,verified_at,create_by,create_time) VALUES(#{nodeKey},#{revision},#{draftConfigJson},#{draftWorkerId},#{draftCredentialCiphertext},#{verificationJson},#{verifiedAt},#{updateBy},#{updateTime}) ON CONFLICT DO NOTHING")
    int archiveRevision(RightHandComputeNode row);
}
