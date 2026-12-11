package cn.tolim.righthand.ops.pricing;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;

public final class PricingRulesLoader {

    private static final String DEFAULT_RULES = "/pricing/default-pricing.json";

    private final ObjectMapper mapper;

    public PricingRulesLoader() {
        this(new ObjectMapper());
    }

    public PricingRulesLoader(ObjectMapper mapper) {
        this.mapper = Validate.notNull(mapper, "mapper");
    }

    public PricingRules load(Path path) {
        Validate.notNull(path, "path");
        try {
            return mapper.readValue(path.toFile(), PricingRules.class);
        } catch (IOException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, path);
        }
    }

    public PricingRules loadDefault() {
        try (InputStream stream = PricingRulesLoader.class.getResourceAsStream(DEFAULT_RULES)) {
            // The packaged rule set is part of the artifact, so a missing one is a broken build, not client input.
            if (stream == null) {
                throw new BizException(CommunalErrorCode.INTERNAL_ERROR, DEFAULT_RULES);
            }
            return mapper.readValue(stream, PricingRules.class);
        } catch (IOException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception, DEFAULT_RULES);
        }
    }
}
