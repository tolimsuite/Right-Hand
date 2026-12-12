package cn.tolim.righthand.domain.identity;

@FunctionalInterface
public interface SessionRevocation {

    void revokeAll(String brainIdSubject);

    static SessionRevocation none() {
        return brainIdSubject -> {
        };
    }
}
