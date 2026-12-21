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
import java.sql.Statement;
import java.util.*;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.executor.resultset.ResultSetHandler;
import org.apache.ibatis.plugin.*;

@Slf4j
@Intercepts({
    @Signature(
            type = ResultSetHandler.class,
            method = "handleResultSets",
            args = {Statement.class})
})
@AllArgsConstructor
public class MybatisDecryptInterceptor implements Interceptor {

    private final EncryptorManager encryptorManager;
    private final EncryptorProperties defaultProperties;

    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        Object result = invocation.proceed();
        if (result == null) {
            return null;
        }
        decryptHandler(result);
        return result;
    }

    private void decryptHandler(Object sourceObject) {
        if (ObjectUtil.isNull(sourceObject)) {
            return;
        }
        if (sourceObject instanceof Map<?, ?> map) {
            new HashSet<>(map.values()).forEach(this::decryptHandler);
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
            list.forEach(this::decryptHandler);
            return;
        }
        Set<Field> fields = encryptorManager.getFieldCache(sourceObject.getClass());
        try {
            for (Field field : fields) {
                field.set(sourceObject, this.decryptField(String.valueOf(field.get(sourceObject)), field));
            }
        } catch (Exception e) {
            log.error(Messages.get("log.communal.integration.encrypt.interceptor.mybatis_decrypt_interceptor.1"), e);
        }
    }

    private String decryptField(String value, Field field) {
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
        return this.encryptorManager.decrypt(value, encryptContext);
    }

    @Override
    public Object plugin(Object target) {
        return Plugin.wrap(target, this);
    }

    @Override
    public void setProperties(Properties properties) {}
}
