'use client'

import {useTranslation} from '@/locales'
import {message} from 'antd'
import {useRouter} from 'next/navigation'
import {useCallback, useRef, useState} from 'react'
import {getRouteLikeSnapshot} from '@/hooks/use-route-like'
import {useCreationStore} from '@/stores/canvas/creation'
import type {GlobalSettingData} from '@/types/creation'
import type {UserProjectUpdateRequest} from '@/types/business-api'
import {buildProjectVideoStyleFields} from '@/utils/build-project-video-style-fields'
import {userProjectUpdate} from '@/utils/business-api'
import {creationStepToRoutePath} from '@/utils/create-flow-routes'
import {resetProjectDetailHydrateCache} from '@/utils/hydrate-creation-store-from-project-detail'
import {isProjectPublicLockError, projectPublicLockUserHint} from '@/utils/project-audit'

export function useCreateFlowGlobalSettingModal() {
    const translate = useTranslation()
    const router = useRouter()

    const [showGlobalSettingModal, setShowGlobalSettingModalState] = useState(false)
    const [globalSettingConfirmLoading, setGlobalSettingConfirmLoading] = useState(false)
    const [creationTitleDraft, setCreationTitleDraftState] = useState(
        translate('components.supporting.hooks.use.create.flow.global.setting.modal.9a5f9082')
    )
    const [globalSettingProjectTypeDraft, setGlobalSettingProjectTypeDraftState] = useState<'movie' | 'series'>('movie')
    const [creationGlobalSettingDraft, setCreationGlobalSettingDraftState] = useState<GlobalSettingData>(() =>
        JSON.parse(JSON.stringify(useCreationStore.getState().formData.globalSetting))
    )

    const titleDraftRef = useRef(creationTitleDraft)
    const projectTypeDraftRef = useRef(globalSettingProjectTypeDraft)
    const draftRef = useRef(creationGlobalSettingDraft)
    const confirmLoadingRef = useRef(false)

    const setCreationTitleDraft = useCallback((v: string) => {
        titleDraftRef.current = v
        setCreationTitleDraftState(v)
    }, [])

    const setGlobalSettingProjectTypeDraft = useCallback((v: 'movie' | 'series') => {
        projectTypeDraftRef.current = v
        setGlobalSettingProjectTypeDraftState(v)
    }, [])

    const setDraft = useCallback((v: GlobalSettingData) => {
        draftRef.current = v
        setCreationGlobalSettingDraftState(v)
    }, [])

    const setShowGlobalSettingModal = useCallback((open: boolean) => {
        setShowGlobalSettingModalState(open)
    }, [])

    const syncGlobalSettingDraftFromStore = useCallback(() => {
        const store = useCreationStore.getState()
        setCreationTitleDraft(
            store.workTitle || translate('components.supporting.hooks.use.create.flow.global.setting.modal.9a5f9082')
        )
        const nextDraft = JSON.parse(JSON.stringify(store.formData.globalSetting)) as GlobalSettingData
        setDraft(nextDraft)
        const pt = store.currentProjectType
        if (pt === 'movie' || pt === 'series') {
            setGlobalSettingProjectTypeDraft(pt)
        } else {
            setGlobalSettingProjectTypeDraft(nextDraft.scriptType === 'monologue' ? 'series' : 'movie')
        }
    }, [setCreationTitleDraft, setDraft, setGlobalSettingProjectTypeDraft, translate])

    const openGlobalSettingModal = useCallback(() => {
        syncGlobalSettingDraftFromStore()
        setShowGlobalSettingModalState(true)
    }, [syncGlobalSettingDraftFromStore])

    const updateGlobalSettingDraft = useCallback(
        (value: GlobalSettingData) => {
            setDraft(value)
        },
        [setDraft]
    )

    const patchGlobalSettingDraftStyle = useCallback(
        (
            patch: Pick<
                GlobalSettingData,
                'selectedStyle' | 'myStyles' | 'style' | 'styleSelectionTouched' | 'styleLocked'
            >
        ) => {
            setDraft({
                ...draftRef.current,
                selectedStyle: patch.selectedStyle,
                myStyles: patch.myStyles,
                style: patch.style,
                styleSelectionTouched: patch.styleSelectionTouched,
                styleLocked: patch.styleLocked
            })
        },
        [setDraft]
    )

    const updateGlobalSettingDraftField = useCallback(
        <K extends keyof GlobalSettingData>(key: K, value: GlobalSettingData[K]) => {
            setDraft({
                ...draftRef.current,
                [key]: value
            })
        },
        [setDraft]
    )

    const handleGlobalSettingConfirm = useCallback(
        async (options?: {navigateAfterSave?: boolean; contentConfigLocked?: boolean}) => {
            if (confirmLoadingRef.current) return false
            confirmLoadingRef.current = true
            setGlobalSettingConfirmLoading(true)
            const creationStore = useCreationStore.getState()
            try {
                const finalTitle =
                    (titleDraftRef.current || '').trim() ||
                    translate('components.supporting.hooks.use.create.flow.global.setting.modal.9a5f9082')
                const finalGlobalSetting: GlobalSettingData = {
                    ...draftRef.current,
                    title: finalTitle,
                    style: draftRef.current.selectedStyle?.name || draftRef.current.style || ''
                }
                const contentConfigLocked = options?.contentConfigLocked === true
                const videoStylePayload = contentConfigLocked
                    ? null
                    : buildProjectVideoStyleFields(finalGlobalSetting.selectedStyle, finalGlobalSetting.style)
                if (!contentConfigLocked) {
                    if (!videoStylePayload) {
                        message.warning(
                            translate('components.supporting.hooks.use.create.flow.global.setting.modal.01f4e241')
                        )
                        return false
                    }
                    if (
                        finalGlobalSetting.styleSelectionTouched === true &&
                        (!videoStylePayload.styleSource || !videoStylePayload.styleAssetId)
                    ) {
                        message.warning(
                            translate('components.supporting.hooks.use.create.flow.global.setting.modal.1aae1710')
                        )
                        return false
                    }
                }
                const pid = creationStore.currentProjectId
                if (!pid) {
                    message.error(
                        translate('components.supporting.hooks.use.create.flow.global.setting.modal.818ab621')
                    )
                    return false
                }

                const updatePayload: UserProjectUpdateRequest = {
                    id: pid,
                    projectName: finalTitle
                }
                if (!contentConfigLocked) {
                    Object.assign(updatePayload, {
                        projectDesc: finalGlobalSetting.description || '',
                        aspectRatio: finalGlobalSetting.aspectRatio,
                        scriptType: finalGlobalSetting.scriptType,
                        defaultGenMode: finalGlobalSetting.modelStrategy,
                        defaultCreationMode: finalGlobalSetting.creationMode
                    })
                }
                if (
                    !contentConfigLocked &&
                    finalGlobalSetting.styleSelectionTouched === true &&
                    finalGlobalSetting.styleLocked !== true &&
                    videoStylePayload
                ) {
                    Object.assign(updatePayload, videoStylePayload)
                }

                const updatedProject = await userProjectUpdate(updatePayload)
                if (useCreationStore.getState().currentProjectId !== pid) return false
                const savedGlobalSetting: GlobalSettingData = contentConfigLocked
                    ? {
                          ...useCreationStore.getState().formData.globalSetting,
                          title: finalTitle,
                          styleSelectionTouched: false
                      }
                    : {
                          ...finalGlobalSetting,
                          styleSelectionTouched: false,
                          styleLocked:
                              updatedProject.styleLocked == null
                                  ? finalGlobalSetting.styleLocked === true
                                  : updatedProject.styleLocked === true
                      }

                const storeNow = useCreationStore.getState()
                storeNow.setWorkTitle(finalTitle)
                storeNow.updateFormData({globalSetting: savedGlobalSetting})
                resetProjectDetailHydrateCache()
                setShowGlobalSettingModalState(false)
                message.success(translate('components.supporting.hooks.use.create.flow.global.setting.modal.3301b8f9'))
                if (options?.navigateAfterSave) {
                    storeNow.setCurrentStepIndex(1)
                    const route = getRouteLikeSnapshot()
                    const qs = new URLSearchParams()
                    for (const [k, v] of Object.entries(route.query)) {
                        if (v == null) continue
                        qs.set(k, Array.isArray(v) ? String(v[0] ?? '') : String(v))
                    }
                    const path = creationStepToRoutePath('story-script')
                    router.push(qs.toString() ? `${path}?${qs.toString()}` : path)
                }
                return true
            } catch (e: unknown) {
                if (isProjectPublicLockError(e)) {
                    message.error(projectPublicLockUserHint())
                    return false
                }
                const err = e as {msg?: string; message?: string}
                message.error(
                    err?.msg ||
                        err?.message ||
                        translate('components.supporting.hooks.use.create.flow.global.setting.modal.c7344e55')
                )
                return false
            } finally {
                confirmLoadingRef.current = false
                setGlobalSettingConfirmLoading(false)
            }
        },
        [router, translate]
    )

    return {
        showGlobalSettingModal,
        setShowGlobalSettingModal,
        globalSettingConfirmLoading,
        creationTitleDraft,
        setCreationTitleDraft,
        globalSettingProjectTypeDraft,
        setGlobalSettingProjectTypeDraft,
        creationGlobalSettingDraft,
        syncGlobalSettingDraftFromStore,
        openGlobalSettingModal,
        updateGlobalSettingDraft,
        patchGlobalSettingDraftStyle,
        updateGlobalSettingDraftField,
        handleGlobalSettingConfirm
    }
}
