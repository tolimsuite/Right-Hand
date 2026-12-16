'use client'

import {useTranslation} from '@/locales'
import {CloseOutlined} from '@ant-design/icons'
import {Button, Modal} from 'antd'
import {useEffect, useState} from 'react'
import {assetUrl} from '@/utils/asset-url'
import {emptyImageIconUrl as characterPlaceholderRaw} from '@/utils/empty-image-icon'
import './speaker-role-picker-modal-styles'

const characterPlaceholderUrl = assetUrl(characterPlaceholderRaw)

export interface SpeakerRolePickerModalProps {
    open: boolean
    characters?: string[]
    initialName?: string
    characterAvatars?: Record<string, string>
    onOpenChange: (open: boolean) => void
    onConfirm: (name: string) => void
}

export function SpeakerRolePickerModal({
    open,
    characters = [],
    initialName = '',
    characterAvatars = {},
    onOpenChange,
    onConfirm
}: SpeakerRolePickerModalProps) {
    const translate = useTranslation()
    const list =
        characters && characters.length
            ? characters
            : [
                  translate('components.steps.speaker.role.picker.modal.3bb1c2c0'),
                  translate('components.steps.speaker.role.picker.modal.9f7d06ee')
              ]
    const displayCharacters = [...new Set(list.map((s) => (s || '').trim()).filter(Boolean))]

    const [selectedName, setSelectedName] = useState<string | null>(null)

    useEffect(() => {
        if (open) {
            const initial = (initialName || '').trim()
            const current =
                characters && characters.length
                    ? characters
                    : [
                          translate('components.steps.speaker.role.picker.modal.3bb1c2c0'),
                          translate('components.steps.speaker.role.picker.modal.9f7d06ee')
                      ]
            const display = [...new Set(current.map((s) => (s || '').trim()).filter(Boolean))]
            setSelectedName(display.includes(initial) ? initial : (display[0] ?? null))
        }
    }, [open, initialName])

    function hasAvatar(name: string) {
        return !!characterAvatars?.[name]?.trim()
    }

    function getAvatarUrl(name: string) {
        return characterAvatars?.[name]?.trim() || ''
    }

    function selectName(name: string) {
        setSelectedName(name)
    }

    function handleCancel() {
        onOpenChange(false)
    }

    function handleConfirm() {
        if (selectedName !== null) {
            onConfirm(selectedName)
            onOpenChange(false)
        }
    }

    return (
        <Modal
            open={open}
            width={472}
            footer={null}
            destroyOnHidden
            className="speaker-role-picker-modal"
            wrapClassName="create-flow-modal speaker-role-picker-wrap"
            centered
            zIndex={11000}
            onCancel={handleCancel}
            closeIcon={<CloseOutlined className="speaker-picker-close" />}
        >
            <div className="speaker-picker-shell">
                <h2 className="speaker-picker-title">
                    {translate('components.steps.speaker.role.picker.modal.85af0d7e')}
                </h2>

                <div className="speaker-picker-list">
                    {displayCharacters.map((name, idx) => (
                        <button
                            key={`${name}-${idx}`}
                            type="button"
                            className={`speaker-picker-item${selectedName === name ? ' is-selected' : ''}`}
                            onClick={() => selectName(name)}
                        >
                            {hasAvatar(name) ? (
                                <img className="speaker-picker-cover" src={getAvatarUrl(name)} alt={name} />
                            ) : (
                                <div className="speaker-picker-cover speaker-picker-cover--placeholder">
                                    <img src={characterPlaceholderUrl} alt="" />
                                </div>
                            )}
                            <span className="speaker-picker-name">
                                {name || translate('components.steps.speaker.role.picker.modal.e62776b1')}
                            </span>
                        </button>
                    ))}
                    {displayCharacters.length === 0 ? (
                        <div className="speaker-picker-empty">
                            <p>{translate('components.steps.speaker.role.picker.modal.d01d7679')}</p>
                        </div>
                    ) : null}
                </div>

                <div className="speaker-picker-footer">
                    <Button className="speaker-picker-btn-cancel" onClick={handleCancel}>
                        <div className="text-gradient">
                            {translate('components.steps.speaker.role.picker.modal.000894d0')}
                        </div>
                    </Button>
                    <Button
                        type="primary"
                        className="speaker-picker-btn-ok"
                        disabled={selectedName === null}
                        onClick={handleConfirm}
                    >
                        {translate('components.steps.speaker.role.picker.modal.276b46df')}
                    </Button>
                </div>
            </div>
        </Modal>
    )
}

export default SpeakerRolePickerModal
