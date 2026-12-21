package cn.tolim.righthand.application.core.prompt.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.prompt.constant.EnumDictRegistry;
import cn.tolim.righthand.application.core.prompt.dto.EnumDictListRequest;
import cn.tolim.righthand.application.core.prompt.service.IEnumDictService;
import cn.tolim.righthand.application.core.prompt.vo.EnumDictGroupVO;
import cn.tolim.righthand.application.core.prompt.vo.EnumDictItemVO;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class EnumDictServiceImpl implements IEnumDictService {

    @Override
    public List<EnumDictGroupVO> listEnums(EnumDictListRequest request) {
        if (Objects.isNull(request) || CollectionUtil.isEmpty(request.getEnumTypes())) {
            log.error(Messages.get("log.application_core.prompt.service.impl.enum_dict_service_impl.1"));
            throw new ServiceException(Messages.get(
                    "error.application_core.platform.service.impl.right_hand_role_prop_scene_service_impl.4"));
        }

        Set<String> types = new LinkedHashSet<>();
        for (String t : request.getEnumTypes()) {
            if (StrUtil.isNotBlank(t)) {
                types.add(t);
            }
        }

        for (String type : types) {
            if (!EnumDictRegistry.contains(type)) {
                log.error(Messages.get("log.application_core.prompt.service.impl.enum_dict_service_impl.2", type));
                throw new ServiceException(
                        Messages.get("error.application_core.asset.service.impl.user_asset_business_service_impl.1"));
            }
        }

        List<EnumDictGroupVO> result = new ArrayList<>(types.size());
        for (String type : types) {
            EnumDictRegistry.Entry entry = EnumDictRegistry.get(type);
            result.add(EnumDictGroupVO.builder()
                    .enumType(type)
                    .items(toItems(entry.getClazz()))
                    .build());
        }
        return result;
    }

    private List<EnumDictItemVO> toItems(Class<? extends Enum<?>> clazz) {
        Enum<?>[] values = clazz.getEnumConstants();
        List<EnumDictItemVO> items = new ArrayList<>(values.length);
        for (Enum<?> v : values) {
            try {
                Field valueField = clazz.getDeclaredField("value");
                valueField.setAccessible(true);
                Object valueObj = valueField.get(v);

                Field descField = clazz.getDeclaredField("desc");
                descField.setAccessible(true);
                Object descObj = descField.get(v);

                items.add(EnumDictItemVO.builder()
                        .value(valueObj == null ? null : String.valueOf(valueObj))
                        .desc(descObj == null ? null : String.valueOf(descObj))
                        .build());
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.application_core.prompt.service.impl.enum_dict_service_impl.3",
                                clazz.getSimpleName(),
                                v.name()),
                        e);
                throw new ServiceException(
                        Messages.get("error.application_core.asset.service.impl.user_asset_business_service_impl.1"));
            }
        }
        return items;
    }
}
