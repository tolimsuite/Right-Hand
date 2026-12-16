'use client'

import {useTranslation} from '@/locales'
import {DragOutlined, EditOutlined} from '@ant-design/icons'
import {useUiStore} from '@/stores/canvas/ui'
import {commitDraftToEdits, pushTouchEditHistory} from '@/utils/studio/touch-edit-session-model'
import {regionThumbStyle} from '@/utils/studio/region-thumb-style'

export function TouchEditRegionMenu({nodeId, imageUrl}: {nodeId: string; imageUrl?: string}) {
    const translate = useTranslation()
    const session = useUiStore((state) => state.touchEditSession)
    const patchTouchEditSession = useUiStore((state) => state.patchTouchEditSession)
    const mediaUrl = useUiStore(
        (state) => imageUrl || state.nodes.find((item) => item.id === nodeId)?.data.mediaUrl || ''
    )

    if (!session || session.nodeId !== nodeId || !session.draft) return null

    const draft = session.draft
    const label =
        draft.detectLabel?.trim() || translate('components.canvas.node.touch.edit.touch.edit.region.menu.acc9a9cd')
    const thumbStyle = regionThumbStyle(mediaUrl, draft.rect, 28)

    const applyCommit = (instruction: string, kind: 'modify' | 'move') => {
        const text = instruction.trim()
        if (!text) return
        let next = pushTouchEditHistory(session)
        next = {
            ...next,
            draft: draft ? {...draft, kind} : null
        }
        next = commitDraftToEdits(next, text)
        patchTouchEditSession({
            draft: next.draft,
            edits: next.edits,
            menuPhase: next.menuPhase,
            activeRegionId: next.activeRegionId,
            history: next.history,
            draftInstruction: ''
        })
    }

    if (session.menuPhase === 'modifyInput') {
        return (
            <div
                className="touch-edit-region-menu"
                role="dialog"
                aria-label={translate('components.canvas.node.touch.edit.touch.edit.region.menu.4cca7f8a')}
            >
                <div className="touch-edit-region-menu__thumb" style={thumbStyle} />
                <span className="touch-edit-region-menu__label">{label}</span>
                <input
                    className="touch-edit-region-menu__input"
                    value={session.draftInstruction}
                    placeholder={translate('components.canvas.node.touch.edit.touch.edit.region.menu.115053e6')}
                    onChange={(event) => patchTouchEditSession({draftInstruction: event.target.value})}
                    onKeyDown={(event) => {
                        if (event.key === 'Enter') applyCommit(session.draftInstruction, 'modify')
                    }}
                />
                <button
                    type="button"
                    className="touch-edit-region-menu__add"
                    onClick={() => applyCommit(session.draftInstruction, 'modify')}
                >
                    {translate('components.canvas.node.touch.edit.touch.edit.region.menu.d6596101')}
                </button>
            </div>
        )
    }

    if (session.menuPhase === 'moveConfirm') {
        return (
            <div
                className="touch-edit-region-menu"
                role="dialog"
                aria-label={translate('components.canvas.node.touch.edit.touch.edit.region.menu.8b6c174b')}
            >
                <input
                    className="touch-edit-region-menu__input"
                    style={{width: 180}}
                    value={session.draftInstruction}
                    placeholder={translate('components.canvas.node.touch.edit.touch.edit.region.menu.1e999e00')}
                    onChange={(event) => patchTouchEditSession({draftInstruction: event.target.value})}
                    onKeyDown={(event) => {
                        if (event.key === 'Enter')
                            applyCommit(
                                session.draftInstruction ||
                                    translate('components.canvas.node.touch.edit.touch.edit.region.menu.ff290f96'),
                                'move'
                            )
                    }}
                />
                <button
                    type="button"
                    className="touch-edit-region-menu__add"
                    onClick={() =>
                        applyCommit(
                            session.draftInstruction ||
                                translate('components.canvas.node.touch.edit.touch.edit.region.menu.ff290f96'),
                            'move'
                        )
                    }
                >
                    {translate('components.canvas.node.touch.edit.touch.edit.region.menu.d6596101')}
                </button>
            </div>
        )
    }

    return (
        <div
            className="touch-edit-region-menu"
            role="toolbar"
            aria-label={translate('components.canvas.node.touch.edit.touch.edit.region.menu.39932a46')}
        >
            <div className="touch-edit-region-menu__thumb" style={thumbStyle} />
            <span className="touch-edit-region-menu__label">{label}</span>
            <button
                type="button"
                className="touch-edit-bar__text-btn"
                onClick={() => patchTouchEditSession({menuPhase: 'modifyInput', draftInstruction: ''})}
            >
                <EditOutlined />
                {translate('components.canvas.node.touch.edit.touch.edit.region.menu.bf08d45b')}
            </button>
            <button
                type="button"
                className="touch-edit-bar__text-btn"
                onClick={() => {
                    if (!draft.fromRect) {
                        patchTouchEditSession({
                            draft: {...draft, kind: 'move', fromRect: {...draft.rect}},
                            menuPhase: 'action'
                        })
                    }
                }}
            >
                <DragOutlined />
                {translate('components.canvas.node.touch.edit.touch.edit.region.menu.1d51f6f2')}
            </button>
        </div>
    )
}
