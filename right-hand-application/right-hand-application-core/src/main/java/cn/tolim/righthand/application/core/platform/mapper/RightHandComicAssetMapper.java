package cn.tolim.righthand.application.core.platform.mapper;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicAsset;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Update;

public interface RightHandComicAssetMapper extends BaseMapper<RightHandComicAsset> {
    @Update("UPDATE right_hand_comic_asset SET asset_type=#{assetType}, asset_name=#{assetName}, "
            + "personality_desc=#{personalityDesc,jdbcType=VARCHAR}, prompt_text=#{promptText,jdbcType=VARCHAR}, "
            + "image_url=#{imageUrl,jdbcType=VARCHAR}, del_flag=#{delFlag}, create_by=#{createBy}, "
            + "create_time=#{createTime,jdbcType=TIMESTAMP}, update_by=#{updateBy,jdbcType=VARCHAR}, "
            + "update_time=#{updateTime,jdbcType=TIMESTAMP}, remark=#{remark,jdbcType=VARCHAR} "
            + "WHERE id=#{id}")
    int updateOfficialAsset(RightHandComicAsset asset);
}
