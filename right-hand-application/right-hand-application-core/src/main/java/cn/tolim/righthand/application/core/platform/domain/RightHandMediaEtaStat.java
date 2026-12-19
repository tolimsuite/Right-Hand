package cn.tolim.righthand.application.core.platform.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.util.Date;
import lombok.Data;

@Data
@TableName("right_hand_media_eta_stat")
public class RightHandMediaEtaStat implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Date bucketDate;
    private String phase;
    private String profileKey;
    private String providerKey;
    private String modelCode;
    private String mediaType;
    private String workloadKey;
    private Long sampleCount;
    private Long totalDurationMs;
    private Long maxDurationMs;
    private Long bucket1s;
    private Long bucket5s;
    private Long bucket15s;
    private Long bucket30s;
    private Long bucket60s;
    private Long bucket120s;
    private Long bucket300s;
    private Long bucket600s;
    private Long bucket1200s;
    private Long bucket2400s;
    private Long bucket4800s;
    private Long bucketInf;
    private Date createTime;
    private Date updateTime;
}
