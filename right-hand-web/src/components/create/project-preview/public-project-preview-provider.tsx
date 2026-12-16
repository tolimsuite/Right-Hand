'use client'

import {useTranslation} from '@/locales'
import {ReloadOutlined} from '@ant-design/icons'
import {Button, Result} from 'antd'
import {usePathname, useRouter, useSearchParams} from 'next/navigation'
import {type ReactNode, useCallback, useEffect, useMemo, useRef, useState} from 'react'
import HomeNewSidebar from '@/components/layout/home-new-sidebar'
import {type CreationStoreState, useCreationStore} from '@/stores/canvas/creation'
import {createInitialCreationState} from '@/stores/canvas/creation/state'
import type {ProjectSnapshotPreviewData} from '@/types/business-api'
import {
    invalidateStoryboardListCache,
    invalidateUserAssetRpsFormListCache,
    invalidateUserTaskDetailCache,
    invalidateUserTaskListCache,
    publicProjectSnapshotPreview
} from '@/utils/business-api'
import {invalidateCreationStepStatusCache} from '@/utils/creation-step-status-once'
import {clearProjectGenConfigCache} from '@/utils/project-gen-config'
import {invalidateUserStoryboardDetailCache} from '@/utils/storyboard-detail-once'
import {clearProjectStoryboardRecordCache} from '@/utils/storyboard-record-batch'
import {invalidateUserProjectDetailCache} from '@/utils/user-project-detail-once'
import {invalidateFlowUserTaskListCache} from '@/utils/user-task-list-flow-once'
import {
    parsePublicProjectPreviewId,
    PUBLIC_PROJECT_PREVIEW_ID_QUERY_KEY
} from '@/utils/public-project-preview-navigation'
import {activatePublicProjectPreviewRuntime} from '@/utils/public-project-preview-runtime'
import {CreateFlowShellSkeleton} from '../create-flow-shell/create-flow-shell-skeleton'
import './public-project-preview-readonly-styles'

interface PreviewLoadState {
    projectId: number
    loading: boolean
    snapshot: ProjectSnapshotPreviewData | null
    error: string
}

function resetProjectReadCaches() {
    invalidateUserProjectDetailCache()
    invalidateFlowUserTaskListCache()
    invalidateUserTaskListCache()
    invalidateUserTaskDetailCache()
    invalidateCreationStepStatusCache()
    clearProjectGenConfigCache()
    invalidateStoryboardListCache()
    invalidateUserStoryboardDetailCache()
    clearProjectStoryboardRecordCache()
    invalidateUserAssetRpsFormListCache()
}

const MUTATION_LABEL_PATTERN =
    /(?:\u751f\u6210|\u91cd\u65b0\u751f\u6210|\u4fdd\u5b58|\u5220\u9664|\u6e05\u7a7a|\u65b0\u589e|\u6dfb\u52a0|\u4e0a\u4f20|\u5bfc\u5165|\u5bfc\u51fa|\u53d1\u5e03|\u63d0\u53d6|\u5408\u6210|\u63d0\u4ea4|\u786e\u8ba4|\u5e94\u7528|\u66ff\u6362|\u8bbe\u7f6e\u4e3a|\u7ed1\u5b9a|\u89e3\u7ed1|\u5f00\u59cb|\u505c\u6b62|\u7ee7\u7eed\u521b\u4f5c|\u91cd\u8bd5\u4efb\u52a1|\u590d\u5236\u5de5\u7a0b|\b(?:generate|regenerate|save|delete|remove|clear|add|create|upload|import|export|publish|extract|compose|submit|confirm|apply|replace|set as|bind|unbind|start|stop|continue creating|retry task|duplicate project)\b)/i
const VIEW_LABEL_PATTERN =
    /(?:\u8fd4\u56de|\u5173\u95ed|\u53d6\u6d88|\u67e5\u770b|\u8be6\u60c5|\u7f16\u8f91|\u64ad\u653e|\u6682\u505c|\u5168\u5c4f|\u653e\u5927|\u7f29\u5c0f|\u4e0a\u4e00|\u4e0b\u4e00|\u5207\u6362|\u5217\u8868|\u5361\u7247|\u5386\u53f2\u7248\u672c|\u52a0\u8f7d\u66f4\u591a|\u5c55\u5f00|\u6536\u8d77|\b(?:back|close|cancel|view|details?|edit|play|pause|fullscreen|zoom in|zoom out|previous|next|switch|list|cards?|version history|load more|expand|collapse)\b)/i
const VIEW_CLASS_PATTERN =
    /(?:back|close|cancel|preview|viewer|lightbox|play|media|detail|edit|history|tab|pagination|view-mode|switch-view|flow-step)/i

function stopEvent(event: Event) {
    if (event.cancelable) event.preventDefault()
    event.stopPropagation()
    event.stopImmediatePropagation()
}

function inPreviewScope(element: Element): boolean {
    return Boolean(
        element.closest(
            '.create-page--public-readonly, .canvas-workspace--public-readonly, .ant-modal-root, .ant-drawer, .ant-dropdown, .ant-popover'
        )
    )
}

function isEditableTarget(element: Element): boolean {
    return Boolean(element.closest('input, textarea, select, [contenteditable="true"], [role="slider"]'))
}

function shouldBlockControl(element: Element): boolean {
    const control = element.closest<HTMLElement>(
        'button, input, select, [role="button"], [role="menuitem"], [role="switch"], [role="slider"]'
    )
    if (!control) return false
    if (control.matches('input[type="file"], input[type="checkbox"], input[type="radio"], select')) {
        return true
    }
    if (control.getAttribute('role') === 'tab') return false
    const previewAction = control.dataset.publicPreviewAction
    if (previewAction === 'mutate') return true
    if (previewAction === 'view') return false
    const className = String(control.className || '')
    const label = [control.textContent, control.getAttribute('title'), control.getAttribute('aria-label')]
        .filter(Boolean)
        .join(' ')
        .trim()
    if (MUTATION_LABEL_PATTERN.test(label)) return true
    if (VIEW_CLASS_PATTERN.test(className) || VIEW_LABEL_PATTERN.test(label)) return false
    return control.matches('button, [role="button"], [role="menuitem"], [role="switch"], [role="slider"]')
}

function useReadonlyDocumentGuard(active: boolean) {
    useEffect(() => {
        if (!active || typeof document === 'undefined') return
        const root = document.documentElement
        root.dataset.publicProjectPreviewReadonly = 'true'

        const markReadonlyControls = (scope: ParentNode) => {
            const controls =
                scope.querySelectorAll?.<HTMLElement>(
                    'button, input, textarea, select, [contenteditable="true"], [role="button"], [role="menuitem"], [role="switch"], [role="slider"]'
                ) ?? []
            controls.forEach((control) => {
                if (!inPreviewScope(control)) return
                if (control.matches('input, textarea, select, [contenteditable="true"]')) {
                    control.setAttribute('aria-readonly', 'true')
                    control.dataset.publicPreviewReadonlyField = 'true'
                }
                if (shouldBlockControl(control)) {
                    control.setAttribute('aria-disabled', 'true')
                    control.dataset.publicPreviewDisabled = 'true'
                }
            })
        }
        markReadonlyControls(document)
        const observer = new MutationObserver((records) => {
            records.forEach((record) => {
                record.addedNodes.forEach((node) => {
                    if (node instanceof Element) {
                        if (node.matches('button, input, textarea, select, [contenteditable="true"], [role]')) {
                            markReadonlyControls(node.parentElement ?? node)
                        } else {
                            markReadonlyControls(node)
                        }
                    }
                })
            })
        })
        observer.observe(document.body, {childList: true, subtree: true})

        const onClick = (event: Event) => {
            const target = event.target
            if (!(target instanceof Element) || !inPreviewScope(target)) return
            if (shouldBlockControl(target)) stopEvent(event)
        }
        const onPointerDown = (event: Event) => {
            const target = event.target
            if (!(target instanceof Element) || !inPreviewScope(target)) return
            if (target.closest('input[type="file"], select, [role="slider"], [role="switch"], [draggable="true"]')) {
                stopEvent(event)
            }
        }
        const onEdit = (event: Event) => {
            const target = event.target
            if (!(target instanceof Element) || !inPreviewScope(target) || !isEditableTarget(target)) return
            stopEvent(event)
        }
        const onSubmit = (event: Event) => {
            const target = event.target
            if (target instanceof Element && inPreviewScope(target)) stopEvent(event)
        }
        const onDragMutation = (event: Event) => {
            const target = event.target
            if (target instanceof Element && inPreviewScope(target)) stopEvent(event)
        }
        const onKeyDown = (event: KeyboardEvent) => {
            const target = event.target
            if (!(target instanceof Element)) return
            const globalPreviewTarget = target === document.body || target === document.documentElement
            if (!globalPreviewTarget && !inPreviewScope(target)) return
            const mutationShortcut =
                /^(?:Delete|Backspace)$/i.test(event.key) ||
                ((event.ctrlKey || event.metaKey) && /^(?:s|x|v|z|y|d)$/i.test(event.key))
            if (mutationShortcut) {
                stopEvent(event)
                return
            }
            if (!isEditableTarget(target)) return
            const navigationKey = /^(?:Tab|Escape|ArrowLeft|ArrowRight|ArrowUp|ArrowDown|Home|End|PageUp|PageDown)$/
            const readonlyShortcut = (event.ctrlKey || event.metaKey) && /^(?:a|c|f)$/i.test(event.key)
            if (!navigationKey.test(event.key) && !readonlyShortcut) stopEvent(event)
        }

        document.addEventListener('click', onClick, true)
        document.addEventListener('pointerdown', onPointerDown, true)
        document.addEventListener('beforeinput', onEdit, true)
        document.addEventListener('input', onEdit, true)
        document.addEventListener('change', onEdit, true)
        document.addEventListener('submit', onSubmit, true)
        document.addEventListener('paste', onEdit, true)
        document.addEventListener('dragstart', onDragMutation, true)
        document.addEventListener('drop', onDragMutation, true)
        document.addEventListener('keydown', onKeyDown, true)
        return () => {
            observer.disconnect()
            delete root.dataset.publicProjectPreviewReadonly
            document.querySelectorAll<HTMLElement>('[data-public-preview-disabled]').forEach((control) => {
                delete control.dataset.publicPreviewDisabled
                if (!control.hasAttribute('disabled')) control.removeAttribute('aria-disabled')
            })
            document.querySelectorAll<HTMLElement>('[data-public-preview-readonly-field]').forEach((control) => {
                delete control.dataset.publicPreviewReadonlyField
                control.removeAttribute('aria-readonly')
            })
            document.removeEventListener('click', onClick, true)
            document.removeEventListener('pointerdown', onPointerDown, true)
            document.removeEventListener('beforeinput', onEdit, true)
            document.removeEventListener('input', onEdit, true)
            document.removeEventListener('change', onEdit, true)
            document.removeEventListener('submit', onSubmit, true)
            document.removeEventListener('paste', onEdit, true)
            document.removeEventListener('dragstart', onDragMutation, true)
            document.removeEventListener('drop', onDragMutation, true)
            document.removeEventListener('keydown', onKeyDown, true)
        }
    }, [active])
}

function PreviewLoading() {
    useTranslation()
    return (
        <div className="create-page create-page--public-readonly">
            <CreateFlowShellSkeleton
                seriesChrome={false}
                seriesScriptUpload={false}
                seriesEpisodeList={false}
                stepCount={7}
            />
        </div>
    )
}

function PreviewError({message, onRetry}: {message: string; onRetry: () => void}) {
    const translate = useTranslation()
    return (
        <div className="create-page create-page--public-readonly">
            <div className="main-layout">
                <HomeNewSidebar useRouterLinks galleryActive />
                <main className="create-main public-project-preview-error">
                    <Result
                        status="warning"
                        title={translate('components.create.project.preview.public.project.preview.provider.30e8b110')}
                        subTitle={message}
                        extra={
                            <Button type="primary" icon={<ReloadOutlined />} onClick={onRetry}>
                                {translate(
                                    'components.create.project.preview.public.project.preview.provider.ca03b1cf'
                                )}
                            </Button>
                        }
                    />
                </main>
            </div>
        </div>
    )
}

export function PublicProjectPreviewProvider({children}: {children: ReactNode}) {
    const translate = useTranslation()
    const pathname = usePathname() ?? ''
    const router = useRouter()
    const searchParams = useSearchParams()
    const projectId = parsePublicProjectPreviewId(searchParams.get(PUBLIC_PROJECT_PREVIEW_ID_QUERY_KEY)) ?? 0
    const generationRef = useRef(0)
    const previousStoreRef = useRef<CreationStoreState | null>(null)
    const deactivateRuntimeRef = useRef<(() => void) | null>(null)
    const [request, setRequest] = useState<PreviewLoadState>({
        projectId: 0,
        loading: true,
        snapshot: null,
        error: ''
    })

    const stopPreviewRuntime = useCallback(() => {
        const previousStore = previousStoreRef.current
        if (previousStore) useCreationStore.setState(previousStore, true)
        deactivateRuntimeRef.current?.()
        if (deactivateRuntimeRef.current) resetProjectReadCaches()
        previousStoreRef.current = null
        deactivateRuntimeRef.current = null
    }, [])

    const startPreviewRuntime = useCallback(
        (snapshot: ProjectSnapshotPreviewData) => {
            stopPreviewRuntime()
            resetProjectReadCaches()
            previousStoreRef.current = useCreationStore.getState()
            deactivateRuntimeRef.current = activatePublicProjectPreviewRuntime(snapshot)
            useCreationStore.setState({
                ...createInitialCreationState(),
                isHydrated: true
            })
        },
        [stopPreviewRuntime]
    )

    const load = useCallback(
        (force = false) => {
            if (!projectId) return
            const generation = ++generationRef.current
            if (force) {
                stopPreviewRuntime()
                setRequest({projectId, loading: true, snapshot: null, error: ''})
            }
            void publicProjectSnapshotPreview(projectId, {force})
                .then((snapshot) => {
                    if (generation !== generationRef.current) return
                    if (!snapshot.allowPreview) {
                        setRequest({
                            projectId,
                            loading: false,
                            snapshot: null,
                            error: translate(
                                'components.create.project.preview.public.project.preview.provider.f1ec9c52'
                            )
                        })
                        return
                    }
                    startPreviewRuntime(snapshot)
                    setRequest({projectId, loading: false, snapshot, error: ''})
                })
                .catch((error: unknown) => {
                    if (generation !== generationRef.current) return
                    const detail = error as {msg?: string; message?: string}
                    setRequest({
                        projectId,
                        loading: false,
                        snapshot: null,
                        error:
                            detail?.msg ||
                            detail?.message ||
                            translate('components.create.project.preview.public.project.preview.provider.679546b5')
                    })
                })
        },
        [projectId, startPreviewRuntime, stopPreviewRuntime, translate]
    )

    useEffect(() => {
        stopPreviewRuntime()
        const timer = window.setTimeout(() => load(false), 0)
        return () => {
            window.clearTimeout(timer)
            generationRef.current += 1
            stopPreviewRuntime()
        }
    }, [load, stopPreviewRuntime])

    const snapshot = request.projectId === projectId ? request.snapshot : null
    const firstEpisodeId = useMemo(() => {
        if (!snapshot || String(snapshot.projectType).toLowerCase() !== 'series') return null
        const episode = snapshot.nodes
            .filter((node) => node.type === 'episode')
            .sort((left, right) => Number(left.order) - Number(right.order))[0]
        const id = Number(episode?.data.id)
        return Number.isFinite(id) && id > 0 ? id : null
    }, [snapshot])
    const needsEpisodeQuery = Boolean(firstEpisodeId && !Number(searchParams.get('episodeId')))
    useReadonlyDocumentGuard(Boolean(snapshot))

    useEffect(() => {
        if (!needsEpisodeQuery || !firstEpisodeId) return
        const next = new URLSearchParams(searchParams.toString())
        next.set('episodeId', String(firstEpisodeId))
        router.replace(`${pathname}?${next.toString()}`, {scroll: false})
    }, [firstEpisodeId, needsEpisodeQuery, pathname, router, searchParams])

    if (!projectId) {
        return (
            <PreviewError
                message={translate('components.create.project.preview.public.project.preview.provider.fd7dc5c0')}
                onRetry={() => router.push('/case')}
            />
        )
    }
    if (request.projectId !== projectId || request.loading || needsEpisodeQuery) return <PreviewLoading />
    if (request.error || !snapshot) {
        return (
            <PreviewError
                message={
                    request.error ||
                    translate('components.create.project.preview.public.project.preview.provider.679546b5')
                }
                onRetry={() => load(true)}
            />
        )
    }
    return <>{children}</>
}
