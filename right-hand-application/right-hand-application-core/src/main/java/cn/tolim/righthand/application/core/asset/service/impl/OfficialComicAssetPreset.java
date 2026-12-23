package cn.tolim.righthand.application.core.asset.service.impl;

import java.util.Date;
import java.util.List;

record OfficialComicAssetPreset(
        long sourceId,
        String assetType,
        String assetName,
        String personalityDesc,
        String promptText,
        String imageUrl,
        String delFlag,
        Date createTime,
        String updateBy,
        Date updateTime,
        String remark,
        List<String> categoryCodes) {}
