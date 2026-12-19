package cn.tolim.righthand.application.core.platform.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicAssetCategory;
import cn.tolim.righthand.application.core.platform.mapper.RightHandComicAssetCategoryMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicAssetCategoryService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class RightHandComicAssetCategoryServiceImpl
        extends ServiceImpl<RightHandComicAssetCategoryMapper, RightHandComicAssetCategory>
        implements IRightHandComicAssetCategoryService {}
