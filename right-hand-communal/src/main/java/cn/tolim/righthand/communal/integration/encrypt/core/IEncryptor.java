package cn.tolim.righthand.communal.integration.encrypt.core;

import cn.tolim.righthand.communal.integration.encrypt.enumd.AlgorithmType;
import cn.tolim.righthand.communal.integration.encrypt.enumd.EncodeType;

public interface IEncryptor {

    AlgorithmType algorithm();

    String encrypt(String value, EncodeType encodeType);

    String decrypt(String value);
}
