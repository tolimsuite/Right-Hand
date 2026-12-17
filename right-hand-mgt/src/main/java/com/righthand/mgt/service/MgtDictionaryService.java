package com.righthand.mgt.service;

import com.righthand.mgt.infrastructure.persistence.MgtDictEntryEntity;
import com.righthand.mgt.infrastructure.persistence.MgtDictEntryRepository;
import com.righthand.mgt.infrastructure.persistence.MgtDictTypeEntity;
import com.righthand.mgt.infrastructure.persistence.MgtDictTypeRepository;
import com.righthand.communal.page.PageResult;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class MgtDictionaryService {
    private final MgtDictTypeRepository typeRepository;
    private final MgtDictEntryRepository entryRepository;
    private final Clock clock;

    public MgtDictionaryService(
            MgtDictTypeRepository typeRepository, MgtDictEntryRepository entryRepository, Clock clock) {
        this.typeRepository = typeRepository;
        this.entryRepository = entryRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<DictTypeView> listTypes(String keyword, int page, int size) {
        Pageable pageable = MgtPaging.validate(page, size);
        Page<MgtDictTypeEntity> result = StringUtils.hasText(keyword)
                ? typeRepository.findByNameContainingIgnoreCaseOrCodeContainingIgnoreCase(
                        keyword.trim(), keyword.trim(), pageable)
                : typeRepository.findAll(pageable);
        return new PageResult<>(result.getContent().stream().map(MgtDictionaryService::toTypeView).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public DictTypeDetailView getType(long typeId) {
        MgtDictTypeEntity type = requireType(typeId);
        List<DictEntryView> entries = entryRepository.findByTypeIdOrderBySortOrderAscIdAsc(typeId).stream()
                .map(MgtDictionaryService::toEntryView).toList();
        return new DictTypeDetailView(toTypeView(type), entries);
    }

    @Transactional
    public DictTypeView createType(String code, String name, String description) {
        String normalizedCode = validateCode(code);
        if (typeRepository.existsByCode(normalizedCode)) {
            throw new ConflictException("MGT_DICT_TYPE_EXISTS", "Dictionary type code already exists.");
        }
        validateName(name);
        return toTypeView(typeRepository.save(new MgtDictTypeEntity(
                normalizedCode, name.trim(), trimToNull(description), clock.instant())));
    }

    @Transactional
    public DictTypeView updateType(long typeId, String name, String description) {
        MgtDictTypeEntity type = requireType(typeId);
        validateName(name);
        type.update(name.trim(), trimToNull(description), clock.instant());
        return toTypeView(typeRepository.save(type));
    }

    @Transactional
    public void deleteType(long typeId) {
        MgtDictTypeEntity type = requireType(typeId);
        entryRepository.deleteByTypeId(typeId);
        typeRepository.delete(type);
    }

    @Transactional(readOnly = true)
    public PageResult<DictEntryView> listEntries(long typeId, int page, int size) {
        requireType(typeId);
        Page<MgtDictEntryEntity> result = entryRepository.findByTypeId(typeId, MgtPaging.validate(page, size));
        return new PageResult<>(result.getContent().stream().map(MgtDictionaryService::toEntryView).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional
    public DictEntryView createEntry(long typeId, String label, String value, int sortOrder, boolean enabled) {
        requireType(typeId);
        String normalizedValue = validateEntryValue(value);
        if (entryRepository.existsByTypeIdAndEntryValue(typeId, normalizedValue)) {
            throw new ConflictException("MGT_DICT_ENTRY_EXISTS", "Dictionary entry value already exists in this type.");
        }
        validateLabel(label);
        return toEntryView(entryRepository.save(new MgtDictEntryEntity(
                typeId, label.trim(), normalizedValue, sortOrder, enabled, clock.instant())));
    }

    @Transactional
    public DictEntryView updateEntry(long entryId, String label, String value, int sortOrder, boolean enabled) {
        MgtDictEntryEntity entry = entryRepository.findById(entryId)
                .orElseThrow(() -> new NotFoundException("MGT_DICT_ENTRY_NOT_FOUND", "Dictionary entry was not found."));
        String normalizedValue = validateEntryValue(value);
        if (!entry.getEntryValue().equals(normalizedValue)
                && entryRepository.existsByTypeIdAndEntryValue(entry.getTypeId(), normalizedValue)) {
            throw new ConflictException("MGT_DICT_ENTRY_EXISTS", "Dictionary entry value already exists in this type.");
        }
        validateLabel(label);
        entry.update(label.trim(), normalizedValue, sortOrder, enabled, clock.instant());
        return toEntryView(entryRepository.save(entry));
    }

    @Transactional
    public void deleteEntry(long entryId) {
        MgtDictEntryEntity entry = entryRepository.findById(entryId)
                .orElseThrow(() -> new NotFoundException("MGT_DICT_ENTRY_NOT_FOUND", "Dictionary entry was not found."));
        entryRepository.delete(entry);
    }

    private MgtDictTypeEntity requireType(long typeId) {
        return typeRepository.findById(typeId)
                .orElseThrow(() -> new NotFoundException("MGT_DICT_TYPE_NOT_FOUND", "Dictionary type was not found."));
    }

    private static String validateCode(String code) {
        if (!StringUtils.hasText(code) || code.trim().length() > 64) {
            throw new ValidationException("INVALID_DICT_TYPE_CODE", "Dictionary type code must be 1 to 64 characters.");
        }
        return code.trim();
    }

    private static void validateName(String name) {
        if (!StringUtils.hasText(name) || name.trim().length() > 128) {
            throw new ValidationException("INVALID_DICT_TYPE_NAME", "Dictionary type name must be 1 to 128 characters.");
        }
    }

    private static String validateEntryValue(String value) {
        if (!StringUtils.hasText(value) || value.trim().length() > 128) {
            throw new ValidationException("INVALID_DICT_ENTRY_VALUE", "Dictionary entry value must be 1 to 128 characters.");
        }
        return value.trim();
    }

    private static void validateLabel(String label) {
        if (!StringUtils.hasText(label) || label.trim().length() > 128) {
            throw new ValidationException("INVALID_DICT_ENTRY_LABEL", "Dictionary entry label must be 1 to 128 characters.");
        }
    }

    private static String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > 500) {
            throw new ValidationException("INVALID_DICT_DESCRIPTION", "Description must be at most 500 characters.");
        }
        return trimmed;
    }

    private static DictTypeView toTypeView(MgtDictTypeEntity entity) {
        return new DictTypeView(entity.getId(), entity.getCode(), entity.getName(), entity.getDescription(),
                entity.getCreatedAt(), entity.getUpdatedAt());
    }

    private static DictEntryView toEntryView(MgtDictEntryEntity entity) {
        return new DictEntryView(entity.getId(), entity.getTypeId(), entity.getLabel(), entity.getEntryValue(),
                entity.getSortOrder(), entity.isEnabled(), entity.getCreatedAt(), entity.getUpdatedAt());
    }

    public record DictTypeView(Long id, String code, String name, String description, Instant createdAt, Instant updatedAt) {
    }

    public record DictEntryView(
            Long id, long typeId, String label, String value, int sortOrder, boolean enabled,
            Instant createdAt, Instant updatedAt) {
    }

    public record DictTypeDetailView(DictTypeView type, List<DictEntryView> entries) {
    }
}
