package cn.tolim.righthand.application.core.businessscene;

import cn.tolim.righthand.support.i18n.Messages;
import java.util.List;

public interface BusinessSceneStorageProvider {
    boolean supports(String sceneCode);

    List<Field> fields(String sceneCode);

    record Field(String key, String name, String unit, long defaultValue, long minimum, long maximum) {
        public Field {
            if (key == null
                    || !key.matches("[a-zA-Z0-9_.-]{1,100}")
                    || name == null
                    || name.isBlank()
                    || unit == null
                    || minimum < 0
                    || maximum < minimum
                    || maximum > 9007199254740991L
                    || defaultValue < minimum
                    || defaultValue > maximum)
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.businessscene.business_scene_storage_provider.1"));
        }

        public long validate(long value) {
            if (value < minimum || value > maximum)
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.businessscene.business_scene_storage_provider.2"));
            return value;
        }
    }
}
