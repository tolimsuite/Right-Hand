package cn.tolim.righthand.application.core.platform.mapper;

import cn.tolim.righthand.application.core.platform.domain.RightHandMediaEtaStat;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.Date;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface RightHandMediaEtaStatMapper extends BaseMapper<RightHandMediaEtaStat> {

    @Insert({
        "INSERT INTO right_hand_media_eta_stat (bucket_date, phase, profile_key, provider_key, model_code, media_type, workload_key,",
        "sample_count, total_duration_ms, max_duration_ms, bucket_1s, bucket_5s, bucket_15s, bucket_30s,",
        "bucket_60s, bucket_120s, bucket_300s, bucket_600s, bucket_1200s, bucket_2400s, bucket_4800s, bucket_inf, create_time, update_time)",
        "VALUES (#{bucketDate}, #{phase}, #{profileKey}, #{providerKey}, #{modelCode}, #{mediaType}, #{workloadKey},",
        "#{sampleCount}, #{totalDurationMs}, #{maxDurationMs}, #{bucket1s}, #{bucket5s}, #{bucket15s}, #{bucket30s},",
        "#{bucket60s}, #{bucket120s}, #{bucket300s}, #{bucket600s}, #{bucket1200s}, #{bucket2400s}, #{bucket4800s}, #{bucketInf}, #{createTime}, #{updateTime})",
        "ON CONFLICT (bucket_date, phase, profile_key, provider_key, model_code, media_type, workload_key) DO UPDATE SET sample_count = sample_count + EXCLUDED.sample_count,",
        "total_duration_ms = total_duration_ms + EXCLUDED.total_duration_ms,",
        "max_duration_ms = GREATEST(max_duration_ms, EXCLUDED.max_duration_ms),",
        "bucket_1s = bucket_1s + EXCLUDED.bucket_1s, bucket_5s = bucket_5s + EXCLUDED.bucket_5s,",
        "bucket_15s = bucket_15s + EXCLUDED.bucket_15s, bucket_30s = bucket_30s + EXCLUDED.bucket_30s,",
        "bucket_60s = bucket_60s + EXCLUDED.bucket_60s, bucket_120s = bucket_120s + EXCLUDED.bucket_120s,",
        "bucket_300s = bucket_300s + EXCLUDED.bucket_300s, bucket_600s = bucket_600s + EXCLUDED.bucket_600s,",
        "bucket_1200s = bucket_1200s + EXCLUDED.bucket_1200s, bucket_2400s = bucket_2400s + EXCLUDED.bucket_2400s,",
        "bucket_4800s = bucket_4800s + EXCLUDED.bucket_4800s, bucket_inf = bucket_inf + EXCLUDED.bucket_inf,",
        "update_time = EXCLUDED.update_time"
    })
    int upsertSample(RightHandMediaEtaStat stat);

    @Select({
        "SELECT COALESCE(SUM(sample_count), 0) AS sampleCount, COALESCE(SUM(total_duration_ms), 0) AS totalDurationMs,",
        "COALESCE(MAX(max_duration_ms), 0) AS maxDurationMs, COALESCE(SUM(bucket_1s), 0) AS bucket1s,",
        "COALESCE(SUM(bucket_5s), 0) AS bucket5s, COALESCE(SUM(bucket_15s), 0) AS bucket15s,",
        "COALESCE(SUM(bucket_30s), 0) AS bucket30s, COALESCE(SUM(bucket_60s), 0) AS bucket60s,",
        "COALESCE(SUM(bucket_120s), 0) AS bucket120s, COALESCE(SUM(bucket_300s), 0) AS bucket300s,",
        "COALESCE(SUM(bucket_600s), 0) AS bucket600s, COALESCE(SUM(bucket_1200s), 0) AS bucket1200s,",
        "COALESCE(SUM(bucket_2400s), 0) AS bucket2400s, COALESCE(SUM(bucket_4800s), 0) AS bucket4800s,",
        "COALESCE(SUM(bucket_inf), 0) AS bucketInf",
        "FROM right_hand_media_eta_stat WHERE bucket_date >= #{since} AND phase = #{phase}",
        "AND profile_key = #{profileKey}"
    })
    RightHandMediaEtaStat selectExactAggregate(
            @Param("since") Date since, @Param("phase") String phase, @Param("profileKey") String profileKey);

    @Select({
        "SELECT COALESCE(SUM(sample_count), 0) AS sampleCount, COALESCE(SUM(total_duration_ms), 0) AS totalDurationMs,",
        "COALESCE(MAX(max_duration_ms), 0) AS maxDurationMs, COALESCE(SUM(bucket_1s), 0) AS bucket1s,",
        "COALESCE(SUM(bucket_5s), 0) AS bucket5s, COALESCE(SUM(bucket_15s), 0) AS bucket15s,",
        "COALESCE(SUM(bucket_30s), 0) AS bucket30s, COALESCE(SUM(bucket_60s), 0) AS bucket60s,",
        "COALESCE(SUM(bucket_120s), 0) AS bucket120s, COALESCE(SUM(bucket_300s), 0) AS bucket300s,",
        "COALESCE(SUM(bucket_600s), 0) AS bucket600s, COALESCE(SUM(bucket_1200s), 0) AS bucket1200s,",
        "COALESCE(SUM(bucket_2400s), 0) AS bucket2400s, COALESCE(SUM(bucket_4800s), 0) AS bucket4800s,",
        "COALESCE(SUM(bucket_inf), 0) AS bucketInf",
        "FROM right_hand_media_eta_stat WHERE bucket_date >= #{since} AND phase = #{phase}",
        "AND provider_key = #{providerKey} AND model_code = #{modelCode} AND media_type = #{mediaType}"
    })
    RightHandMediaEtaStat selectModelAggregate(
            @Param("since") Date since,
            @Param("phase") String phase,
            @Param("providerKey") String providerKey,
            @Param("modelCode") String modelCode,
            @Param("mediaType") String mediaType);

    @Select({
        "SELECT COALESCE(SUM(sample_count), 0) AS sampleCount, COALESCE(SUM(total_duration_ms), 0) AS totalDurationMs,",
        "COALESCE(MAX(max_duration_ms), 0) AS maxDurationMs, COALESCE(SUM(bucket_1s), 0) AS bucket1s,",
        "COALESCE(SUM(bucket_5s), 0) AS bucket5s, COALESCE(SUM(bucket_15s), 0) AS bucket15s,",
        "COALESCE(SUM(bucket_30s), 0) AS bucket30s, COALESCE(SUM(bucket_60s), 0) AS bucket60s,",
        "COALESCE(SUM(bucket_120s), 0) AS bucket120s, COALESCE(SUM(bucket_300s), 0) AS bucket300s,",
        "COALESCE(SUM(bucket_600s), 0) AS bucket600s, COALESCE(SUM(bucket_1200s), 0) AS bucket1200s,",
        "COALESCE(SUM(bucket_2400s), 0) AS bucket2400s, COALESCE(SUM(bucket_4800s), 0) AS bucket4800s,",
        "COALESCE(SUM(bucket_inf), 0) AS bucketInf",
        "FROM right_hand_media_eta_stat WHERE bucket_date >= #{since} AND phase = #{phase} AND media_type = #{mediaType}"
    })
    RightHandMediaEtaStat selectMediaAggregate(
            @Param("since") Date since, @Param("phase") String phase, @Param("mediaType") String mediaType);

    @Delete("DELETE FROM right_hand_media_eta_stat WHERE bucket_date < #{before}")
    int deleteBefore(@Param("before") Date before);
}
