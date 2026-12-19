package cn.tolim.righthand.communal.integration.encrypt.properties;

import cn.tolim.righthand.communal.integration.encrypt.enumd.AlgorithmType;
import cn.tolim.righthand.communal.integration.encrypt.enumd.EncodeType;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "mybatis-encryptor")
public class EncryptorProperties {

    private Boolean enable;

    private AlgorithmType algorithm;

    private String password;

    private String publicKey;

    private String privateKey;

    private EncodeType encode;
}
