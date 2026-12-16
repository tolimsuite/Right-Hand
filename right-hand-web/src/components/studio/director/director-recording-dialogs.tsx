'use client'

import {useTranslation} from '@/locales'
import {useEffect, useRef, useState} from 'react'
import {Button, Checkbox, Modal, Progress} from 'antd'
import {CanvasDropdownPopover as StudioCanvasDropdownPopover} from '@/components/canvas/chrome/canvas-dropdown-menu'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {StudioPanelSelectTrigger} from '@/components/studio/composer/studio-panel-select-trigger'
import {canvasApiReadPost} from '@/utils/canvas/canvas-api-client'
import {unwrap} from '@/utils/business/shared'
import type {EnumDictGroup} from '@/types/business-api'
import {directorRecordingDimensions} from '@/utils/studio/director-recording-resolution'
import './director-recording-styles'

type RecordingMode = 'active_camera' | 'director'
const MODES = [
    {key: 'active_camera', labelKey: 'components.studio.director.director.recording.dialogs.f9e348b2'},
    {key: 'director', labelKey: 'components.studio.director.director.recording.dialogs.4c68936a'}
] as const
const modalClass = 'create-flow-modal director-recording-modal'

export function DirectorRecordingDialogs({
    open,
    recording,
    duration,
    progress,
    mode,
    resolution,
    burn,
    disabledReason,
    onClose,
    onModeChange,
    onResolutionChange,
    onBurnChange,
    onStart,
    onAbort
}: {
    open: boolean
    recording: boolean
    duration: number
    progress: number
    mode: RecordingMode
    resolution: string
    burn: boolean
    disabledReason: string
    onClose: () => void
    onModeChange: (mode: RecordingMode) => void
    onResolutionChange: (resolution: string) => void
    onBurnChange: (burn: boolean) => void
    onStart: () => void
    onAbort: () => void
}) {
    const translate = useTranslation()
    const modes = MODES.map((item) => ({key: item.key, label: translate(item.labelKey)}))
    const [menu, setMenu] = useState<'mode' | 'resolution' | null>(null)
    const [confirmCancel, setConfirmCancel] = useState(false)
    const [resolutions, setResolutions] = useState<Array<{key: string; label: string}>>([])
    const [resolutionError, setResolutionError] = useState('')
    const [revision, setRevision] = useState(0)
    const resolutionRef = useRef(resolution)
    useEffect(() => {
        resolutionRef.current = resolution
    }, [resolution])
    useEffect(() => {
        if (!open) return
        let active = true
        void canvasApiReadPost<EnumDictGroup[]>('/api/user/dict/enum/list', {
            enumTypes: ['DirectorRecordingResolutionEnum']
        })
            .then(unwrap)
            .then((groups) => {
                const options =
                    groups
                        .find((group) => group.enumType === 'DirectorRecordingResolutionEnum')
                        ?.items.map((item) => {
                            directorRecordingDimensions(item.value)
                            return {key: item.value, label: item.desc}
                        }) ?? []
                if (!options.length)
                    throw new Error(translate('components.studio.director.director.recording.dialogs.b56bc3b2'))
                if (active) {
                    setResolutionError('')
                    setResolutions(options)
                    if (!options.some((item) => item.key === resolutionRef.current)) onResolutionChange(options[0].key)
                }
            })
            .catch((error) => {
                if (active)
                    setResolutionError(
                        error instanceof Error
                            ? error.message
                            : translate('components.studio.director.director.recording.dialogs.e2523c09')
                    )
            })
        return () => {
            active = false
        }
    }, [open, revision, onResolutionChange])
    const blocked =
        disabledReason ||
        resolutionError ||
        (!resolutions.some((item) => item.key === resolution)
            ? translate('components.studio.director.director.recording.dialogs.14e94e54')
            : '')
    const seconds = Math.min(120, Math.max(0, duration))
    return (
        <>
            <Modal
                open={open}
                title={translate('components.studio.director.director.recording.dialogs.09c529fe')}
                className={modalClass}
                centered
                width={480}
                onCancel={() => {
                    setMenu(null)
                    onClose()
                }}
                footer={
                    <>
                        <Button
                            onClick={() => {
                                setMenu(null)
                                onClose()
                            }}
                        >
                            {translate('components.studio.director.director.recording.dialogs.000894d0')}
                        </Button>
                        <StudioCanvasTooltip
                            title={
                                blocked || translate('components.studio.director.director.recording.dialogs.6c2aab73')
                            }
                        >
                            <Button
                                type="primary"
                                disabled={Boolean(blocked)}
                                onClick={() => {
                                    setMenu(null)
                                    setConfirmCancel(false)
                                    onStart()
                                }}
                            >
                                {translate('components.studio.director.director.recording.dialogs.b7e394ad')}
                            </Button>
                        </StudioCanvasTooltip>
                    </>
                }
            >
                <div className="director-recording-form">
                    <p className="director-recording-summary">
                        {translate('components.studio.director.director.recording.dialogs.26f8275b')}
                        <span>
                            {translate('components.studio.director.director.recording.dialogs.cec62c84', {
                                p0: seconds ?? ''
                            })}
                        </span>
                    </p>
                    {duration > 120 ? (
                        <p className="director-recording-hint">
                            {translate('components.studio.director.director.recording.dialogs.fbec28bc')}
                        </p>
                    ) : null}
                    <div className="director-recording-field">
                        <span>{translate('components.studio.director.director.recording.dialogs.ebf14ede')}</span>
                        <StudioCanvasDropdownPopover
                            placement="bottomLeft"
                            autoAdjustOverflow
                            open={open && menu === 'mode'}
                            onOpenChange={(value) => setMenu(value ? 'mode' : null)}
                            ariaLabel={translate('components.studio.director.director.recording.dialogs.ebf14ede')}
                            items={modes}
                            activeKey={mode}
                            onSelect={(key) => onModeChange(key as RecordingMode)}
                            trigger={
                                <StudioPanelSelectTrigger
                                    label={modes.find((item) => item.key === mode)?.label}
                                    ariaLabel={translate(
                                        'components.studio.director.director.recording.dialogs.ebf14ede'
                                    )}
                                    aria-haspopup="menu"
                                    aria-expanded={menu === 'mode'}
                                />
                            }
                        />
                    </div>
                    <div className="director-recording-field">
                        <span>{translate('components.studio.director.director.recording.dialogs.d6f38374')}</span>
                        <StudioCanvasDropdownPopover
                            placement="bottomLeft"
                            autoAdjustOverflow
                            open={open && menu === 'resolution'}
                            onOpenChange={(value) => setMenu(value ? 'resolution' : null)}
                            ariaLabel={translate('components.studio.director.director.recording.dialogs.e48ddca2')}
                            items={resolutions}
                            activeKey={resolution}
                            onSelect={onResolutionChange}
                            trigger={
                                <StudioPanelSelectTrigger
                                    label={
                                        resolutions.find((item) => item.key === resolution)?.label ||
                                        translate('components.studio.director.director.recording.dialogs.8adc457a')
                                    }
                                    ariaLabel={translate(
                                        'components.studio.director.director.recording.dialogs.e48ddca2'
                                    )}
                                    aria-haspopup="menu"
                                    aria-expanded={menu === 'resolution'}
                                />
                            }
                        />
                    </div>
                    {disabledReason ? (
                        <p className="director-recording-hint" role="status">
                            {disabledReason}
                        </p>
                    ) : null}
                    {resolutionError ? (
                        <p role="alert">
                            {resolutionError}
                            <Button size="small" onClick={() => setRevision((value) => value + 1)}>
                                {translate('components.studio.director.director.recording.dialogs.ca03b1cf')}
                            </Button>
                        </p>
                    ) : null}
                    <Checkbox checked={burn} onChange={(event) => onBurnChange(event.target.checked)}>
                        {translate('components.studio.director.director.recording.dialogs.8cfcaa82')}
                    </Checkbox>
                    <p className="director-recording-hint">
                        {translate('components.studio.director.director.recording.dialogs.ae7654e4')}
                    </p>
                </div>
            </Modal>
            <Modal
                open={recording}
                title={translate('components.studio.director.director.recording.dialogs.d8fd5035')}
                className={modalClass}
                centered
                width={480}
                closable={false}
                mask={{closable: false}}
                keyboard={false}
                footer={
                    <Button danger onClick={() => setConfirmCancel(true)}>
                        {translate('components.studio.director.director.recording.dialogs.8246118e')}
                    </Button>
                }
            >
                <p className="director-recording-hint" role="status">
                    {translate('components.studio.director.director.recording.dialogs.0e4abd17')}
                </p>
                <Progress percent={Math.min(100, Math.max(0, Math.round((progress / Math.max(seconds, 1)) * 100)))} />
            </Modal>
            <Modal
                open={recording && confirmCancel}
                title={translate('components.studio.director.director.recording.dialogs.201339b7')}
                className={modalClass}
                centered
                width={420}
                onCancel={() => setConfirmCancel(false)}
                footer={
                    <>
                        <Button onClick={() => setConfirmCancel(false)}>
                            {translate('components.studio.director.director.recording.dialogs.f15459e4')}
                        </Button>
                        <Button
                            danger
                            type="primary"
                            onClick={() => {
                                setConfirmCancel(false)
                                onAbort()
                            }}
                        >
                            {translate('components.studio.director.director.recording.dialogs.8246118e')}
                        </Button>
                    </>
                }
            >
                <p className="director-recording-hint">
                    {translate('components.studio.director.director.recording.dialogs.171c9410')}
                </p>
            </Modal>
        </>
    )
}
