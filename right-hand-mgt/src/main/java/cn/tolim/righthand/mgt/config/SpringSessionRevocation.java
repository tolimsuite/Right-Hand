package cn.tolim.righthand.mgt.config;

import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.identity.SessionRevocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;

final class SpringSessionRevocation implements SessionRevocation {

    private static final Logger log = LoggerFactory.getLogger(SpringSessionRevocation.class);

    private final FindByIndexNameSessionRepository<? extends Session> sessions;

    SpringSessionRevocation(FindByIndexNameSessionRepository<? extends Session> sessions) {
        this.sessions = Validate.notNull(sessions, "sessions");
    }

    @Override
    public void revokeAll(String brainIdSubject) {
        try {
            for (Session session : sessions.findByPrincipalName(brainIdSubject).values()) {
                sessions.deleteById(session.getId());
            }
        } catch (DataAccessException exception) {
            log.warn("session revocation skipped subject={}", brainIdSubject, exception);
        }
    }
}
