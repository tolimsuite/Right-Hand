package cn.tolim.righthand.plugin.llm;

@FunctionalInterface
public interface SecretResolver {

    String resolve(String ciphertext);
}
