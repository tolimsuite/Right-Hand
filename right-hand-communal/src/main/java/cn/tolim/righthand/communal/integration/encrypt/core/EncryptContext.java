package cn.tolim.righthand.communal.integration.encrypt.core;

import cn.tolim.righthand.communal.integration.encrypt.enumd.AlgorithmType;
import cn.tolim.righthand.communal.integration.encrypt.enumd.EncodeType;
import lombok.Data;

@Data
public class EncryptContext {

    private AlgorithmType algorithm;

    private String password;

    private String publicKey;

    private String privateKey;

    private EncodeType encode;
}
