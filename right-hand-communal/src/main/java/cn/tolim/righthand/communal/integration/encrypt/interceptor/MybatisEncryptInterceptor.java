package cn.tolim.righthand.communal.integration.encrypt.interceptor;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.tolim.righthand.communal.integration.core.utils.StringUtils;
import cn.tolim.righthand.communal.integration.encrypt.annotation.EncryptField;
import cn.tolim.righthand.communal.integration.encrypt.core.EncryptContext;
import cn.tolim.righthand.communal.integration.encrypt.core.EncryptorManager;
import cn.tolim.righthand.communal.integration.encrypt.enumd.AlgorithmType;
import cn.tolim.righthand.communal.integration.encrypt.enumd.EncodeType;
import cn.tolim.righthand.communal.integration.encrypt.properties.EncryptorProperties;
import cn.tolim.righthand.support.i18n.Messages;
import java.lang.reflect.Field;
import java.sql.PreparedStatement;
import java.util.*;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.executor.parameter.ParameterHandler;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Signature;

@Slf4j
@Intercepts({
    @Signature(
            type = ParameterHandler.class,
            method = "setParameters",
            args = {PreparedStatement.class})
})
@AllArgsConstructor
public class MybatisEncryptInterceptor implements Interceptor {

    private final EncryptorManager encryptorManager;
    private final EncryptorProperties defaultProperties;

    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        return invocation;
    }

    @Override
    public Object plugin(Object target) {
        if (target instanceof ParameterHandler parameterHandler) {
            Object parameterObject = parameterHandler.getParameterObject();
            if (ObjectUtil.isNotNull(parameterObject) && !(parameterObject instanceof String)) {
                this.encryptHandler(parameterObject);
            }
        }
        return target;
    }

    private void encryptHandler(Object sourceObject) {
        if (ObjectUtil.isNull(sourceObject)) {
            return;
        }
        if (sourceObject instanceof Map<?, ?> map) {
            new HashSet<>(map.values()).forEach(this::encryptHandler);
            return;
        }
        if (sourceObject instanceof List<?> list) {
            if (CollUtil.isEmpty(list)) {
                return;
            }
            Object firstItem = list.get(0);
            if (ObjectUtil.isNull(firstItem)
                    || CollUtil.isEmpty(encryptorManager.getFieldCache(firstItem.getClass()))) {
                return;
            }
            list.forEach(this::encryptHandler);
            return;
        }
        Set<Field> fields = encryptorManager.getFieldCache(sourceObject.getClass());
        try {
            for (Field field : fields) {
                field.set(sourceObject, this.encryptField(String.valueOf(field.get(sourceObject)), field));
            }
        } catch (Exception e) {
            log.error(Messages.get("log.communal.integration.encrypt.interceptor.mybatis_encrypt_interceptor.1"), e);
        }
    }

    private String encryptField(String value, Field field) {
        if (ObjectUtil.isNull(value)) {
            return null;
        }
        EncryptField encryptField = field.getAnnotation(EncryptField.class);
        EncryptContext encryptContext = new EncryptContext();
        encryptContext.setAlgorithm(
                encryptField.algorithm() == AlgorithmType.DEFAULT
                        ? defaultProperties.getAlgorithm()
                        : encryptField.algorithm());
        encryptContext.setEncode(
                encryptField.encode() == EncodeType.DEFAULT ? defaultProperties.getEncode() : encryptField.encode());
        encryptContext.setPassword(
                StringUtils.isBlank(encryptField.password())
                        ? defaultProperties.getPassword()
                        : encryptField.password());
        encryptContext.setPrivateKey(
                StringUtils.isBlank(encryptField.privateKey())
                        ? defaultProperties.getPrivateKey()
                        : encryptField.privateKey());
        encryptContext.setPublicKey(
                StringUtils.isBlank(encryptField.publicKey())
                        ? defaultProperties.getPublicKey()
                        : encryptField.publicKey());
        return this.encryptorManager.encrypt(value, encryptContext);
    }

    @Override
    public void setProperties(Properties properties) {}
}
