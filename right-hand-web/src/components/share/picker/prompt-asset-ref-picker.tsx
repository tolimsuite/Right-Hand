'use client'

import {useTranslation} from '@/locales'
import {CheckCircleFilled} from '@ant-design/icons'
import type {CSSProperties} from 'react'
import {createPortal} from 'react-dom'
import type {PromptAssetItem} from '@/utils/storyboard-prompt-asset-ref'
import './prompt-asset-ref-picker-styles'

export interface PromptAssetRefPickerProps {
    open: boolean
    assets: PromptAssetItem[]
    selectedAssetId?: string
    anchorRect?: DOMRect | null
    onClose: () => void
    onSelect: (item: PromptAssetItem) => void
}

export function PromptAssetRefPicker({
                                         open,
                                         assets,
                                         selectedAssetId,
                                         anchorRect = null,
                                         onClose,
                                         onSelect
                                     }: PromptAssetRefPickerProps) {
    const translate = useTranslation()
    if (!open || typeof document === 'undefined') return null

    const panelStyle: CSSProperties = (() => {
        const r = anchorRect
        if (!r) return {top: '50%', left: '50%', transform: 'translate(-50%, -50%)'}
        const top = Math.min(r.bottom + 6, window.innerHeight - 280)
        const left = Math.min(Math.max(8, r.left), window.innerWidth - 280)
        return {top: `${top}px`, left: `${left}px`}
    })()

    const assetsAreAudio = assets.some((a) => a.assetType === 'audio')
    const assetsAreVideo = assets.some((a) => a.assetType === 'video')

    return createPortal(
        <>
            <div className="prompt-asset-ref-picker-mask" onClick={onClose}/>
            <div
                className="prompt-asset-ref-picker"
                style={panelStyle}
                role="listbox"
                onClick={(e) => e.stopPropagation()}
            >
                {assets.map((item) => (
                    <button
                        key={`${item.assetType}:${item.assetId}:${item.imageIndex}`}
                        type="button"
                        className={`prompt-asset-ref-picker__item${
                            item.assetId === selectedAssetId ? ' is-selected' : ''
                        }`}
                        onClick={() => onSelect(item)}
                    >
                        {item.assetType === 'audio' ? (
                            <span
                                className="prompt-asset-ref-picker__thumb prompt-asset-ref-picker__thumb--audio"
                                aria-hidden="true"
                            />
                        ) : item.assetType === 'video' && item.url ? (
                            <video
                                className="prompt-asset-ref-picker__thumb"
                                src={item.url}
                                muted
                                playsInline
                                preload="metadata"
                            />
                        ) : item.url ? (
                            <img className="prompt-asset-ref-picker__thumb" src={item.url} alt={item.name}/>
                        ) : (
                            <span className="prompt-asset-ref-picker__thumb prompt-asset-ref-picker__thumb--empty"/>
                        )}
                        <span className="prompt-asset-ref-picker__name">{item.label}</span>
                        {item.assetId === selectedAssetId ? (
                            <CheckCircleFilled className="prompt-asset-ref-picker__check"/>
                        ) : null}
                    </button>
                ))}
                {!assets.length ? (
                    <div className="prompt-asset-ref-picker__empty">
                        {assetsAreAudio ? translate('components.share.picker.prompt.asset.ref.picker.207f3b6d') : assetsAreVideo ? translate('components.share.picker.prompt.asset.ref.picker.0e8cd309') : translate('components.share.picker.prompt.asset.ref.picker.6cffa7d7')}
                    </div>
                ) : null}
            </div>
        </>,
        document.body
    )
}

export default PromptAssetRefPicker
