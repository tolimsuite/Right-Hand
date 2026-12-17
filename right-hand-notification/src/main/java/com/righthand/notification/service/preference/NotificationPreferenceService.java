package com.righthand.notification.service.preference;

import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.notification.entity.NotificationPreferenceEntity;
import com.righthand.notification.repository.NotificationPreferenceRepository;
import com.righthand.notification.service.notification.NotificationChannel;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationPreferenceService {
    private final NotificationPreferenceRepository preferenceRepository;
    private final Clock clock;

    public NotificationPreferenceService(
            NotificationPreferenceRepository preferenceRepository, Clock clock) {
        this.preferenceRepository = preferenceRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<NotificationPreferenceView> getPreferences(LocalPrincipal actor) {
        Map<String, NotificationPreferenceEntity> stored = new HashMap<>();
        for (NotificationPreferenceEntity preference
                : preferenceRepository.findByUserIdOrderByChannelAsc(actor.id())) {
            stored.put(preference.getChannel(), preference);
        }
        List<NotificationPreferenceView> views = new ArrayList<>();
        for (NotificationChannel channel : NotificationChannel.values()) {
            NotificationPreferenceEntity preference = stored.get(channel.name());
            views.add(preference == null
                    ? new NotificationPreferenceView(channel.name(), channel.defaultEnabled(), null)
                    : new NotificationPreferenceView(
                            channel.name(), preference.isEnabled(), preference.getUpdatedAt()));
        }
        return views;
    }

    @Transactional
    public List<NotificationPreferenceView> updatePreferences(
            LocalPrincipal actor, List<ChannelPreferenceUpdate> updates) {
        if (updates == null || updates.isEmpty()) {
            throw new ValidationException(
                    "INVALID_NOTIFICATION_PREFERENCES",
                    "At least one notification channel preference is required.");
        }
        Set<NotificationChannel> seen = EnumSet.noneOf(NotificationChannel.class);
        Instant now = clock.instant();
        for (ChannelPreferenceUpdate update : updates) {
            NotificationChannel channel = NotificationChannel.parse(update.channel());
            if (!seen.add(channel)) {
                throw new ValidationException(
                        "DUPLICATE_NOTIFICATION_CHANNEL",
                        "Each notification channel may appear only once.");
            }
            if (channel == NotificationChannel.IN_APP && !update.enabled()) {
                throw new ValidationException(
                        "IN_APP_CHANNEL_REQUIRED",
                        "The IN_APP notification channel cannot be disabled.");
            }
            NotificationPreferenceEntity entity = preferenceRepository
                    .findByUserIdAndChannel(actor.id(), channel.name())
                    .orElseGet(() -> new NotificationPreferenceEntity(
                            actor.id(), channel.name(), update.enabled(), now));
            if (entity.getId() != null) {
                entity.update(update.enabled(), now);
            }
            preferenceRepository.save(entity);
        }
        return getPreferences(actor);
    }

    @Transactional(readOnly = true)
    public boolean isEnabled(long userId, NotificationChannel channel) {
        return preferenceRepository
                .findByUserIdAndChannel(userId, channel.name())
                .map(NotificationPreferenceEntity::isEnabled)
                .orElse(channel.defaultEnabled());
    }
}
