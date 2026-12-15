'use client'

import {useEffect, useMemo, useRef} from 'react'
import type {UserModelListItem} from '@/types/business-api'
import {findModelByReference} from '@/utils/model-reference'
import {
    buildAspectRatioSelectOptions,
    buildAudioSelectOptions,
    buildDurationSelectOptions,
    buildVideoCountSelectOptions,
    buildVideoQualitySelectOptions,
    coerceVideoGenerationSettings,
    mergeAspectRatioLabels,
    type ModelCapabilitySnapshot,
    parseModelCapability,
    type VideoGenerationSettingsState
} from '@/utils/model-capability'

interface UseVideoModelGenerateSettingsOptions {
    selectedModelCode: string
    rawModelList: UserModelListItem[]
    generationSettings: VideoGenerationSettingsState
    onGenerationSettingsChange: (value: VideoGenerationSettingsState) => void
    aspectRatioEnumLabels?: { value: string; label: string }[]
}

function findRawModelByCode(
    code: string,
    rawModelList: UserModelListItem[]
): UserModelListItem | null {
    const trimmed = String(code || '').trim()
    if (!trimmed) return null
    const exact = findModelByReference(rawModelList, trimmed)
    if (exact) return exact
    const normalized = trimmed.toLowerCase()
    return (
        rawModelList.find((m) => {
            const mc = String(m.modelCode || '').trim()
            if (mc && (mc === trimmed || mc.toLowerCase() === normalized)) return true
            const sid = Number(m.id)
            if (Number.isFinite(sid) && sid > 0 && String(sid) === trimmed) return true
            const rawId = String(m.id ?? '').trim()
            if (rawId && (rawId === trimmed || rawId.toLowerCase() === normalized)) return true
            return false
        }) ?? null
    )
}

function parameterValues(settings: VideoGenerationSettingsState): Record<string, unknown> {
    return {
        aspectRatio: settings.aspectRatio,
        durationSeconds: Number(settings.duration),
        audio: settings.audio === 'with_audio',
        options: {resolution: settings.quality.toUpperCase()}
    }
}

export function useVideoModelGenerateSettings(options: UseVideoModelGenerateSettingsOptions) {
    const {
        selectedModelCode,
        rawModelList,
        generationSettings,
        onGenerationSettingsChange,
        aspectRatioEnumLabels
    } = options

    const selectedRawModel = useMemo(
        () => findRawModelByCode(selectedModelCode, rawModelList),
        [selectedModelCode, rawModelList]
    )

    const capabilitySnapshot = useMemo<ModelCapabilitySnapshot>(
        () => parseModelCapability(selectedRawModel, parameterValues(generationSettings)),
        [selectedRawModel, generationSettings]
    )

    const aspectRatioSelectOptions = useMemo(() => {
        const base = buildAspectRatioSelectOptions(capabilitySnapshot)
        const labels = aspectRatioEnumLabels ?? []
        if (!labels.length) return base
        return mergeAspectRatioLabels(
            base.map((o) => o.value),
            labels
        )
    }, [capabilitySnapshot, aspectRatioEnumLabels])

    const countSelectOptions = useMemo(
        () => buildVideoCountSelectOptions(capabilitySnapshot),
        [capabilitySnapshot]
    )
    const qualitySelectOptions = useMemo(
        () => buildVideoQualitySelectOptions(capabilitySnapshot),
        [capabilitySnapshot]
    )
    const durationSelectOptions = useMemo(
        () => buildDurationSelectOptions(capabilitySnapshot),
        [capabilitySnapshot]
    )
    const supportsDuration = capabilitySnapshot.supportsDuration
    const supportsAudio = capabilitySnapshot.supportsAudio
    const audioSelectOptions = useMemo(
        () => buildAudioSelectOptions(capabilitySnapshot.supportsAudio, capabilitySnapshot.audioOptions),
        [capabilitySnapshot]
    )

    const generationSettingsRef = useRef(generationSettings)
    generationSettingsRef.current = generationSettings
    const capabilitySnapshotRef = useRef(capabilitySnapshot)
    capabilitySnapshotRef.current = capabilitySnapshot
    const rawModelListRef = useRef(rawModelList)
    rawModelListRef.current = rawModelList
    const onGenerationSettingsChangeRef = useRef(onGenerationSettingsChange)
    onGenerationSettingsChangeRef.current = onGenerationSettingsChange

    function syncSettingsToModel(next?: {
        selectedModelCode?: string
        settings?: VideoGenerationSettingsState
        rawModelList?: UserModelListItem[]
    }) {
        const settings = next?.settings ?? generationSettingsRef.current
        const snapshot =
            next?.selectedModelCode !== undefined
                ? parseModelCapability(
                    findRawModelByCode(next.selectedModelCode, next?.rawModelList ?? rawModelListRef.current), parameterValues(settings)
                )
                : capabilitySnapshotRef.current
        onGenerationSettingsChangeRef.current(coerceVideoGenerationSettings(settings, snapshot))
    }

    const firstRunRef = useRef(true)
    const constraintKey = JSON.stringify([selectedRawModel?.id, selectedRawModel?.capabilityCode, capabilitySnapshot])
    useEffect(() => {
        if (firstRunRef.current) {
            firstRunRef.current = false
            return
        }
        syncSettingsToModel()
    }, [constraintKey])

    return {
        capabilitySnapshot,
        aspectRatioSelectOptions,
        countSelectOptions,
        qualitySelectOptions,
        durationSelectOptions,
        audioSelectOptions,
        supportsDuration,
        supportsAudio,
        syncSettingsToModel
    }
}
