package cn.tolim.righthand.application.core.platform.domain;

import cn.tolim.righthand.communal.annotation.Excel;
import cn.tolim.righthand.communal.core.domain.BaseEntity;
import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@TableName(value = "right_hand_episode_editor")
public class RightHandEpisodeEditor extends BaseEntity implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @Excel(name = "所属项目ID (关联 right_hand_comic_project.id)")
    private Long projectId;

    @Excel(name = "所属剧集ID (关联 right_hand_comic_episode.id)")
    private Long episodeId;

    @Excel(name = "最后修改该记录的用户ID")
    private Long userId;

    @Excel(name = "核心！前端剪辑器的轨道、素材排版、特效等工程配置报文 (覆盖更新)")
    private String timelineJson;

    @Excel(name = "最新导出的成片OSS持久化地址。方案一：后端合成后回填；方案二：前端合成并上传OSS后，调用接口回填")
    @MediaUrl
    private String finalVideoUrl;

    @TableField(value = "final_video_fingerprint")
    private String finalVideoFingerprint;

    @TableField(value = "pending_video_url")
    @MediaUrl
    private String pendingVideoUrl;

    @TableField(value = "pending_video_fingerprint")
    private String pendingVideoFingerprint;

    @Excel(name = "最新成片的预览封面图OSS地址")
    @MediaUrl
    private String coverUrl;

    @Excel(name = "导出状态: 0=未导出/JSON已修改待重新导出, 1=正在合成中, 2=导出成功, 3=导出失败")
    private Integer exportStatus;

    @Excel(name = "导出进度百分比(0-100)。方案一：供前端轮询后端获取进度；方案二：前端本地渲染时同步调用接口上报进度，防页面刷新丢失状态")
    private Integer exportProgress;

    @Excel(name = "并发控制标识。方案一：存放后端/云端队列任务ID；方案二：可存放前端生成的防重UUID，防止用户多开浏览器窗口同时合成同一个剧集")
    private String exportTaskId;

    @Excel(name = "导出失败时的错误原因记录，方便排查问题")
    private String errorMsg;

    @TableField(value = "export_fingerprint")
    private String exportFingerprint;

    private String delFlag;
}
