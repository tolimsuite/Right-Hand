package cn.tolim.righthand.application.core.platform.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import lombok.Data;

@Data
@TableName("right_hand_comic_asset_category")
public class RightHandComicAssetCategory implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long assetId;

    private String categoryCode;
}
