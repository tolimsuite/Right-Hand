package cn.tolim.righthand.application.core.tokendance.mapper;

import cn.tolim.righthand.application.core.tokendance.domain.TokenDanceCredential;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.Date;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface TokenDanceCredentialMapper extends BaseMapper<TokenDanceCredential> {
    @Select("SELECT id FROM right_hand_ai_provider WHERE id = #{providerId} FOR UPDATE")
    Long lockProvider(@Param("providerId") Long providerId);

    @Select(
            "SELECT COALESCE(MAX(credential_version), 0) FROM right_hand_tokendance_credential WHERE provider_id = #{providerId}")
    Integer selectMaxVersion(@Param("providerId") Long providerId);

    @Update(
            "UPDATE right_hand_ai_provider SET api_key = #{apiKey}, update_by = #{username}, update_time = #{updateTime} "
                    + "WHERE id = #{providerId} AND LOWER(TRIM(provider_code)) = 'tokendance'")
    int syncProviderApiKey(
            @Param("providerId") Long providerId,
            @Param("apiKey") String apiKey,
            @Param("username") String username,
            @Param("updateTime") Date updateTime);

    @Update("UPDATE right_hand_ai_provider SET api_key = '', update_by = #{username}, update_time = #{updateTime} "
            + "WHERE id = #{providerId} AND LOWER(TRIM(provider_code)) = 'tokendance'")
    int clearProviderApiKey(
            @Param("providerId") Long providerId,
            @Param("username") String username,
            @Param("updateTime") Date updateTime);
}
