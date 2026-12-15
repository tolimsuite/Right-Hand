'use client'

import {useTranslation} from '@/locales'
import type {KeyboardEvent, MouseEvent} from 'react'
import {LoadingOutlined} from '@ant-design/icons'
import {HistoryRecordWrap} from '@/components/share/feedback/history-record-wrap'
import {VideoPosterThumb} from '@/components/share/media/video-poster-thumb'
import {VIDEO_POSTER_PRIORITY} from '@/utils/ensure-video-poster'
import type {DubbingNavEntry} from './types'

export interface DubbingHistoryPanelProps {
    navEntries: DubbingNavEntry[]
    selectedNavKey: string
    isSettingFinalDubbing: boolean
    deleteIcon: string
    isHistoryDubbingMain: (nav: DubbingNavEntry) => boolean
    canSetMainFromHistory: (nav: DubbingNavEntry) => boolean
    canDeleteHistoryDubbing: (nav: DubbingNavEntry) => boolean
    onNavClick: (key: string) => void
    onSetMainFromHistory: (nav: DubbingNavEntry) => void
    onUnsetMainFromHistory: (nav: DubbingNavEntry) => void
    onDeleteHistoryDubbing: (nav: DubbingNavEntry) => void
}

export function DubbingHistoryPanel({
                                        navEntries,
                                        selectedNavKey,
                                        isSettingFinalDubbing,
                                        deleteIcon,
                                        isHistoryDubbingMain,
                                        canSetMainFromHistory,
                                        canDeleteHistoryDubbing,
                                        onNavClick,
                                        onSetMainFromHistory,
                                        onUnsetMainFromHistory,
                                        onDeleteHistoryDubbing
                                    }: DubbingHistoryPanelProps) {
    const translate = useTranslation()

    function handleDeleteClick(event: MouseEvent<HTMLDivElement>, nav: DubbingNavEntry) {
        event.stopPropagation()
        event.preventDefault()
        onDeleteHistoryDubbing(nav)
    }

    function handleDeleteKeydown(event: KeyboardEvent<HTMLDivElement>, nav: DubbingNavEntry) {
        if (event.key !== 'Enter') return
        event.stopPropagation()
        event.preventDefault()
        onDeleteHistoryDubbing(nav)
    }

    return (
        <aside className="stage-history-panel">
            <h4 className="panel-title">{translate('components.steps.edit.storyboard.dubbing.dubbing.history.panel.170e4628')}</h4>
            <div className="history-list">
                {navEntries.length === 0 ? (
                    <div
                        className="history-empty-msg">{translate('components.steps.edit.storyboard.dubbing.dubbing.history.panel.49d74def')}</div>
                ) : (
                    navEntries.map((nav) => (
                        <HistoryRecordWrap
                            key={nav.key}
                            showSetMain={canSetMainFromHistory(nav)}
                            isMain={isHistoryDubbingMain(nav)}
                            setMainLabel={translate('components.steps.edit.storyboard.dubbing.dubbing.history.panel.7360de74')}
                            selectedMainLabel={translate('components.steps.edit.storyboard.dubbing.dubbing.history.panel.8fecf1ed')}
                            unsetMainLabel={translate('components.steps.edit.storyboard.dubbing.dubbing.history.panel.c1778282')}
                            setMainLoading={isSettingFinalDubbing}
                            onSetMain={() => onSetMainFromHistory(nav)}
                            onUnsetMain={() => onUnsetMainFromHistory(nav)}
                        >
                            <button
                                type="button"
                                className={[
                                    'history-item',
                                    'dubbing-history-item',
                                    selectedNavKey === nav.key ? 'active' : '',
                                    isHistoryDubbingMain(nav) ? 'history-item--main' : '',
                                    nav.type === 'loading' ? 'history-item--generating' : ''
                                ]
                                    .filter(Boolean)
                                    .join(' ')}
                                onClick={() => onNavClick(nav.key)}
                            >
                                {nav.type === 'loading' ? (
                                    <div className="history-generating-mask" role="status" aria-live="polite">
                                        <LoadingOutlined spin className="history-generating-mask__icon"/>
                                    </div>
                                ) : nav.url ? (
                                    <VideoPosterThumb
                                        src={nav.url}
                                        priority={
                                            selectedNavKey === nav.key
                                                ? VIDEO_POSTER_PRIORITY.selectedHistory
                                                : VIDEO_POSTER_PRIORITY.history
                                        }
                                        imgClass="history-thumb-video"
                                        videoClass="history-thumb-video"
                                        objectFit="cover"
                                        allowVideoFallback
                                        fallbackLazy={selectedNavKey !== nav.key}
                                        fallbackGated={selectedNavKey !== nav.key}
                                    />
                                ) : (
                                    <div className="history-empty">—</div>
                                )}
                                {canDeleteHistoryDubbing(nav) ? (
                                    <div
                                        className="history-delete-icon"
                                        role="button"
                                        tabIndex={0}
                                        onClick={(e) => handleDeleteClick(e, nav)}
                                        onKeyDown={(e) => handleDeleteKeydown(e, nav)}
                                    >
                                        <img src={deleteIcon}
                                             alt={translate('components.steps.edit.storyboard.dubbing.dubbing.history.panel.274c0925')}/>
                                    </div>
                                ) : null}
                            </button>
                        </HistoryRecordWrap>
                    ))
                )}
            </div>
        </aside>
    )
}
