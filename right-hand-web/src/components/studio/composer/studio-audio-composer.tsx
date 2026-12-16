'use client'

import {useTranslation} from '@/locales'
import {useRef, useState} from 'react'
import type {CanvasNode as StudioCanvasNode} from '@/types'
import type {UserModelListItem} from '@/types/business-api'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {useCanvasComposerModel} from '@/hooks/studio/use-canvas-composer-model'
import {useCanvasModelsByFunc as useStudioCanvasModelsByFunc} from '@/hooks/studio/use-catalog'
import {useCanvasQuote} from '@/hooks/studio/use-canvas-quote'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {canvasPrepareAudioAttachment, canvasQuoteAudio} from '@/utils/business/canvas'
import {
    audioFieldContract,
    audioInitialParameters,
    audioParameterErrors,
    audioParametersWithFiles,
    audioParametersWithPrompt,
    audioPersistParameters,
    audioSet
} from '@/utils/audio-model-contract'
import {StudioComposerFrame} from './studio-composer-frame'
import {StudioComposerChip} from './studio-composer-chip'
import {StudioModelPicker} from './studio-model-picker'
import {StudioAudioParamsPopover} from './studio-audio-params-popover'
import {StudioAudioAttachmentButton} from './studio-audio-attachment-button'
import {studioAudioUploadTargets, validateStudioAudioAttachment} from '@/utils/studio/audio-input'
import {CloseOutlined} from '@ant-design/icons'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {firstCanvasMusicModel, seedAudioDraftUpgrade} from '@/utils/studio/canvas-official-audio'

export function StudioAudioComposer({node: original}: {node: StudioCanvasNode}) {
    const translate = useTranslation()
    const runtime = useCanvasProjectRuntime()
    const workspaceId = String(runtime?.project?.workspace.workspaceId ?? '')
    const funcCode = original.data.generationOptions?.audioFunction ?? 'canvas.audio.generate'
    const models = useStudioCanvasModelsByFunc(funcCode, String(runtime?.project?.projectId ?? ''), !!runtime)
    const video = funcCode === 'canvas.video.soundtrack'
    const musicModel =
        funcCode === 'canvas.audio.generate' ? firstCanvasMusicModel(models.data, models.defaultModelCode) : undefined
    const musicDraft =
        musicModel && !original.data.model && original.data.generationOptions?.audioPurpose === 'music'
            ? {
                  model: musicModel.model.modelCode,
                  modelName: musicModel.model.modelName,
                  modelCostCredits: musicModel.model.costCredits,
                  modelIsFree: musicModel.model.isFree,
                  generationOptions: {...original.data.generationOptions, audioCapability: musicModel.capability.code}
              }
            : undefined
    const migration =
        funcCode === 'canvas.audio.generate' && !models.loading
            ? seedAudioDraftUpgrade(original.data, models.data)
            : undefined
    const needsMigrationInput =
        !models.loading &&
        !migration &&
        original.data.model === 'seed-audio-1.0' &&
        !models.data.some((model) => model.modelCode === original.data.model) &&
        models.data.some((model) => model.modelCode === 'doubao-seed-audio-1-5-261128')
    const {node, commit} = useCanvasComposerModel(original, models.data, {
        enabled: !!runtime,
        loading: models.loading,
        preferredModelCode: models.defaultModelCode,
        draftPatch: migration ?? musicDraft
    })
    const selected = models.data.find((model) => model.modelCode === node.data.model)
    const options = node.data.generationOptions ?? {}
    const capabilities = selected?.availableCapabilities?.filter((cap) => cap.audio) ?? []
    const selectedCode = options.audioCapability || selected?.capabilityCode || ''
    const capability = capabilities.find((cap) => cap.code === selectedCode)
    const contract = capability?.audio
    const resourceAddress = (id: string) =>
        runtime?.nodeResources(node.id).find((item) => String(item.resourceId) === id)?.resourceUrl
    const parameters = audioParametersWithFiles(
        options.audioParameters ?? (contract ? audioInitialParameters(contract) : {}),
        options.audioFiles,
        resourceAddress
    )
    const [draft, setDraft] = useState({nodeId: node.id, source: node.data.prompt, prompt: node.data.prompt})
    const uploadInFlight = useRef(false)
    const [uploading, setUploading] = useState(false)
    const [uploadError, setUploadError] = useState('')
    const prompt = draft.nodeId === node.id && draft.source === node.data.prompt ? draft.prompt : node.data.prompt
    const values = contract ? audioParametersWithPrompt(contract, parameters, prompt) : parameters
    const errors = contract ? audioParameterErrors(contract, values) : {}
    for (const file of options.audioFiles ?? [])
        if (!file.referenceId && !resourceAddress(file.resourceId))
            errors[file.field] = translate('components.studio.composer.studio.audio.composer.e48333a6')
    const invalid = Object.keys(errors).length > 0
    const pricingModel: UserModelListItem | undefined =
        selected && capability
            ? {
                  ...selected,
                  capabilityCode: capability.code,
                  audio: contract,
                  billing: capability.billing
              }
            : selected
    const quote = useCanvasQuote(
        'audio-node',
        workspaceId && contract && !invalid
            ? {
                  workspaceId,
                  funcCode,
                  resourceIds: options.audioResourceIds ?? [],
                  request: {modelCode: selected!.modelCode, capabilityCode: capability!.code, parameters: values}
              }
            : null,
        canvasQuoteAudio
    )
    const disabledReason = !runtime
        ? translate('components.studio.composer.studio.audio.composer.bd77e4d4')
        : uploading
          ? translate('components.studio.composer.studio.audio.composer.e2331178')
          : !runtime.canEdit
            ? translate('components.studio.composer.studio.audio.composer.1ec4b019')
            : !runtime.canUseFeature('canvas.generate')
              ? translate('components.studio.composer.studio.audio.composer.ee5e93f1')
              : runtime.isNodeBusy(node.id)
                ? translate('components.studio.composer.studio.audio.composer.0111368f')
                : models.loading
                  ? translate('components.studio.composer.studio.audio.composer.35bfe164')
                  : !models.data.length
                    ? translate('components.studio.composer.studio.audio.composer.547f4081')
                    : needsMigrationInput
                      ? translate('components.studio.composer.studio.audio.composer.3724f46d')
                      : !contract
                        ? translate('components.studio.composer.studio.audio.composer.06a9f3d0')
                        : invalid
                          ? translate('components.studio.composer.studio.audio.composer.e295456f')
                          : ''
    const save = (next: Record<string, unknown>) => {
        if (uploadInFlight.current || !runtime?.canMutate || runtime.isNodeBusy(node.id)) return
        const current = useStudioUiStore.getState().nodes.find((item) => item.id === node.id)
        if (!current) return
        const currentOptions = migration?.generationOptions ?? current.data.generationOptions
        const persisted = contract
            ? audioPersistParameters(contract, next, currentOptions?.audioFiles ?? [], resourceAddress)
            : {
                  parameters: next,
                  files: []
              }
        const nextIds = [...new Set(persisted.files.map((file) => file.resourceId))]
        const priorIds = new Set(current.data.generationOptions?.audioResourceIds ?? [])
        commit({
            canvasResourceIds: [
                ...new Set([...(current.data.canvasResourceIds ?? []).filter((id) => !priorIds.has(id)), ...nextIds])
            ],
            generationOptions: {
                ...currentOptions,
                audioCapability: capability?.code,
                audioParameters: persisted.parameters,
                audioFiles: persisted.files,
                audioResourceIds: nextIds
            }
        })
    }
    const selectModel = (model: UserModelListItem, requestedCapability?: string) => {
        if (uploadInFlight.current || !runtime?.canMutate || runtime.isNodeBusy(node.id)) return
        const current = useStudioUiStore.getState().nodes.find((item) => item.id === node.id)
        if (!current) return
        const currentOptions = current.data.generationOptions ?? {}
        const currentModel = models.data.find((item) => item.modelCode === current.data.model)
        const currentCapability = currentOptions.audioCapability || currentModel?.capabilityCode || ''
        const currentCapabilityValid = model.availableCapabilities?.some(
            (item) => item.code === currentCapability && item.audio
        )
        if (
            current.data.model === model.modelCode &&
            currentCapabilityValid &&
            (requestedCapability === undefined || requestedCapability === currentCapability)
        )
            return
        const code = requestedCapability ?? model.capabilityCode ?? ''
        const cap = model.availableCapabilities?.find((item) => item.code === code)
        commit({
            model: model.modelCode,
            modelName: model.modelName,
            modelCostCredits: model.costCredits,
            modelIsFree: model.isFree,
            composerRefs: [],
            canvasResourceIds: current.data.canvasResourceIds?.filter(
                (id) => !(currentOptions.audioResourceIds ?? []).includes(id)
            ),
            generationOptions: {
                ...currentOptions,
                audioCapability: code,
                audioPurpose: cap?.generateMode === 'text_to_music' ? 'music' : undefined,
                audioParameters: cap?.audio ? audioInitialParameters(cap.audio) : {},
                audioFiles: [],
                audioResourceIds: []
            }
        })
    }
    const upload = async (path: string, file: File): Promise<void> => {
        if (uploadInFlight.current)
            throw new Error(translate('components.studio.composer.studio.audio.composer.dd3030a7'))
        if (!runtime || !contract || !selected || !capability)
            throw new Error(translate('components.studio.composer.studio.audio.composer.9a78e0ba'))
        const rule = audioFieldContract(contract, path)
        if (!rule) throw new Error(translate('components.studio.composer.studio.audio.composer.074b8960'))
        if (runtime.attachmentUploadDisabledReason) throw new Error(runtime.attachmentUploadDisabledReason)
        if (!runtime.canUseFeature('canvas.generate') || runtime.isNodeBusy(node.id))
            throw new Error(translate('components.studio.composer.studio.audio.composer.1672f12f'))
        validateStudioAudioAttachment(file, rule)
        if (migration) commit()
        uploadInFlight.current = true
        setUploading(true)
        try {
            const scope = useStudioUiStore.getState().scopeKey
            const resource = await runtime.uploadResource(file, rule.mediaType === 'FILE' ? 'DOCUMENT' : rule.mediaType)
            const receipt = rule.prepareUpload
                ? await canvasPrepareAudioAttachment({
                      workspaceId,
                      modelCode: selected.modelCode,
                      capabilityCode: capability.code,
                      field: path,
                      resourceId: String(resource.resourceId)
                  })
                : null
            const store = useStudioUiStore.getState()
            const latest = store.nodes.find((item) => item.id === node.id)
            if (
                store.scopeKey !== scope ||
                !latest ||
                (latest.data.model && latest.data.model !== selected.modelCode) ||
                (latest.data.generationOptions?.audioCapability &&
                    latest.data.generationOptions.audioCapability !== capability.code)
            ) {
                throw new Error(translate('components.studio.composer.studio.audio.composer.d51f3445'))
            }
            const files = [
                ...(latest.data.generationOptions?.audioFiles ?? []).filter((item) => item.field !== path),
                {
                    field: path,
                    resourceId: String(resource.resourceId),
                    ...(receipt?.referenceId ? {referenceId: receipt.referenceId} : {})
                }
            ]
            store.updateNodeData(node.id, {
                model: selected.modelCode,
                modelName: selected.modelName,
                canvasResourceIds: [
                    ...new Set([
                        ...(latest.data.canvasResourceIds ?? []).filter(
                            (id) => !(latest.data.generationOptions?.audioResourceIds ?? []).includes(id)
                        ),
                        ...files.map((item) => item.resourceId)
                    ])
                ],
                generationOptions: {
                    ...latest.data.generationOptions,
                    audioCapability: capability.code,
                    audioFiles: files,
                    audioResourceIds: [...new Set(files.map((item) => item.resourceId))]
                }
            })
            try {
                await runtime.saveNow()
            } catch (error) {
                throw new Error(
                    translate('components.studio.composer.studio.audio.composer.41ad9ec4', {
                        p0:
                            (error instanceof Error
                                ? error.message
                                : translate('components.studio.composer.studio.audio.composer.d92b4e90')) ?? ''
                    })
                )
            }
        } finally {
            uploadInFlight.current = false
            setUploading(false)
        }
    }
    const controlsReason = !runtime?.canMutate
        ? translate('components.studio.composer.studio.audio.composer.1672f12f')
        : runtime.isNodeBusy(node.id)
          ? translate('components.studio.composer.studio.audio.composer.0111368f')
          : ''
    const attachmentReason = !runtime
        ? translate('components.studio.composer.studio.audio.composer.bd77e4d4')
        : runtime.attachmentUploadDisabledReason ||
          (runtime.isNodeBusy(node.id) ? translate('components.studio.composer.studio.audio.composer.0111368f') : '')
    const targets = contract ? studioAudioUploadTargets(contract, parameters) : []
    return (
        <StudioComposerFrame
            node={node}
            pricingModel={pricingModel}
            pricingLoading={models.loading}
            headerTools={
                <StudioAudioAttachmentButton
                    key={`${node.id}:${node.data.model}:${selectedCode}`}
                    contract={contract}
                    value={parameters}
                    uploading={uploading}
                    disabledReason={attachmentReason}
                    onUpload={upload}
                    onError={setUploadError}
                />
            }
            showCredits
            attachmentControl={null}
            allowEmptySubmit={!!contract && !contract.promptPath}
            placeholder={
                contract?.promptPath.includes('text')
                    ? translate('components.studio.composer.studio.audio.composer.999f0ab9')
                    : contract?.promptPath
                      ? translate('components.studio.composer.studio.audio.composer.42ce59e4')
                      : translate('components.studio.composer.studio.audio.composer.8446e0ce')
            }
            promptTrailing={
                <>
                    {!!options.audioFiles?.length && (
                        <div
                            className="studio-audio-attachments"
                            aria-label={translate('components.studio.composer.studio.audio.composer.1632bda7')}
                        >
                            {options.audioFiles.map((file) => {
                                const label =
                                    targets.find((target) => target.path === file.field)?.label ??
                                    translate('components.studio.composer.studio.audio.composer.b7a3ff19')
                                return (
                                    <span key={file.field}>
                                        <span>
                                            {translate('components.studio.composer.studio.audio.composer.7be11c4b', {
                                                p0: label ?? ''
                                            })}
                                        </span>
                                        <StudioCanvasTooltip
                                            title={translate(
                                                'components.studio.composer.studio.audio.composer.307d4e59',
                                                {p0: label ?? ''}
                                            )}
                                        >
                                            <button
                                                type="button"
                                                aria-label={translate(
                                                    'components.studio.composer.studio.audio.composer.307d4e59',
                                                    {p0: label ?? ''}
                                                )}
                                                disabled={uploading || !!controlsReason}
                                                onClick={() => save(audioSet(parameters, file.field, undefined))}
                                            >
                                                <CloseOutlined />
                                            </button>
                                        </StudioCanvasTooltip>
                                    </span>
                                )
                            })}
                        </div>
                    )}
                    {uploadError ? (
                        <p role="alert" className="studio-audio-capability__error">
                            {uploadError}
                        </p>
                    ) : null}
                    {needsMigrationInput ? (
                        <p role="alert" className="studio-audio-capability__error">
                            {translate('components.studio.composer.studio.audio.composer.93e99d14')}
                        </p>
                    ) : null}
                    {contract?.promptPath && errors[contract.promptPath] ? (
                        <p role="alert" className="studio-audio-capability__error">
                            {errors[contract.promptPath]}
                        </p>
                    ) : null}
                </>
            }
            quoteOverride={quote}
            onPromptDraftChange={(prompt) =>
                setDraft({
                    nodeId: node.id,
                    source: node.data.prompt,
                    prompt
                })
            }
            submitDisabledReason={disabledReason}
            onSubmit={async (submitted) => {
                if (!runtime || !contract || uploadInFlight.current) return false
                save(audioParametersWithPrompt(contract, parameters, submitted))
                return runtime.generateNode('audio', node.id, submitted)
            }}
            bottomLeft={
                <fieldset
                    disabled={uploading || !!controlsReason}
                    style={{display: 'contents', border: 0, padding: 0, margin: 0}}
                >
                    {(video || funcCode === 'canvas.audio.separation') && (
                        <StudioComposerChip
                            arrow={false}
                            label={
                                video
                                    ? translate('components.studio.composer.studio.audio.composer.0fb1362a')
                                    : translate('components.studio.composer.studio.audio.composer.6cf13b42')
                            }
                            onClick={() =>
                                commit({
                                    model: undefined,
                                    modelName: undefined,
                                    generationOptions: {
                                        ...options,
                                        audioFunction: undefined,
                                        audioCapability: undefined
                                    }
                                })
                            }
                        />
                    )}
                    {funcCode === 'canvas.audio.generate' && runtime?.canMutate && (
                        <StudioComposerChip
                            arrow={false}
                            label={translate('components.studio.composer.studio.audio.composer.47d3da73')}
                            onClick={() =>
                                commit({
                                    model: undefined,
                                    modelName: undefined,
                                    generationOptions: {
                                        ...options,
                                        audioFunction: 'canvas.audio.separation',
                                        audioCapability: undefined,
                                        audioParameters: undefined,
                                        audioFiles: undefined,
                                        audioResourceIds: undefined
                                    }
                                })
                            }
                        />
                    )}
                    <StudioModelPicker
                        value={node.data.model}
                        mediaKind="audio"
                        options={models.data}
                        optionsLoading={models.loading}
                        optionsError={models.error}
                        syncDefaults={false}
                        preserveInvalidSelection
                        selectedModelMeta={{
                            modelName: node.data.modelName,
                            isFree: node.data.modelIsFree,
                            costCredits: node.data.modelCostCredits
                        }}
                        onChange={(_, item) => selectModel(item)}
                    />
                    {musicModel &&
                        capability &&
                        capability.generateMode !== 'text_to_music' &&
                        capability.generateMode !== 'video_to_music' && (
                            <StudioComposerChip
                                arrow={false}
                                label={translate('components.studio.composer.studio.audio.composer.dc749c91')}
                                onClick={() => selectModel(musicModel.model, musicModel.capability.code)}
                            />
                        )}
                    {selected && capabilities.length > 0 && (
                        <StudioCanvasDropdownPopover
                            nodePlacement
                            ariaLabel={translate('components.studio.composer.studio.audio.composer.19a1343f')}
                            activeKey={selectedCode}
                            items={capabilities.map((cap) => ({
                                key: cap.code,
                                label: cap.label || cap.code
                            }))}
                            onSelect={(code) => selectModel(selected, code)}
                            trigger={
                                <StudioComposerChip
                                    label={
                                        capability?.label ||
                                        translate('components.studio.composer.studio.audio.composer.e966cbf6')
                                    }
                                    title={translate('components.studio.composer.studio.audio.composer.19a1343f')}
                                />
                            }
                        />
                    )}
                    {contract && (
                        <StudioAudioParamsPopover
                            contract={contract}
                            value={parameters}
                            errors={errors}
                            onChange={save}
                            onUpload={upload}
                            disabled={uploading || !!controlsReason}
                        />
                    )}
                </fieldset>
            }
        />
    )
}
