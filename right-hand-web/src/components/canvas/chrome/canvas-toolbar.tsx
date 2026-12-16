'use client'

import {useTranslation} from '@/locales'
import {memo, useRef, useState} from 'react'
import {createPortal} from 'react-dom'
import {useStudioChromeTarget} from '@/components/studio/shell/studio-chrome-slot'
import {StudioChromeIcon} from '@/components/studio/theme/studio-chrome-icon'
import {Button, Dropdown, type MenuProps, message} from 'antd'
import {
    ApartmentOutlined,
    AppstoreAddOutlined,
    BorderOutlined,
    CheckOutlined,
    CompressOutlined,
    DatabaseOutlined,
    DeploymentUnitOutlined,
    DragOutlined,
    FilterOutlined,
    MoreOutlined,
    RedoOutlined,
    SafetyCertificateOutlined,
    UndoOutlined
} from '@ant-design/icons'
import {useReactFlow} from '@xyflow/react'
import {STUDIO_NODE_META} from '@/utils/studio/catalog'
import {useUiStore} from '@/stores/canvas/ui'
import type {EdgeKind, NodeData, NodeKind, SavedAsset} from '@/types'
import {useUserStore} from '@/stores/canvas/user'
import {hasSignedDisclaimer, signDisclaimer} from '@/utils/studio/disclaimer'
import {MaterialLibraryModal, type MaterialPick} from './material-library-modal'
import {StudioDisclaimerModal} from '@/components/studio/composer/studio-disclaimer-modal'
import {AddNodeMenuLabel} from './add-node-menu-label'
import {NODE_DEFAULT_DIMENSIONS, nodeDimensions} from '@/utils/studio/node-lod'
import {defaultZoneByKind} from '@/utils/studio/node-kind'
import {PANE_ADD_MENU} from '@/utils/studio/pane-menu'
import {requestFlowEditor} from '@/utils/studio/flow-events'
import {CanvasPopover} from './canvas-popover'
import {CanvasShortcutSheet} from './canvas-shortcut-sheet'
import {CanvasTooltip} from './canvas-tooltip'
import {useCanvasProjectRuntime} from '@/components/studio/free/canvas-project-runtime-context'
import {apiErrorMessage} from '@/utils/api-error'
import {resolveCatalogMaterial} from '@/utils/studio/material-library'

const EMPTY_LIBRARY_ASSETS: SavedAsset[] = []

const CANVAS_SUBMENU_CLASS = 'canvas-menu-overlay canvas-menu-overlay--canvas canvas-menu-overlay--submenu'

function CanvasToolbarComponent() {
    const translate = useTranslation()
    const canvasRuntime = useCanvasProjectRuntime()
    const chromeTarget = useStudioChromeTarget()
    const addNode = useUiStore((state) => state.addNode)
    const addUserNode = useUiStore((state) => state.addUserNode)
    const nodes = useUiStore((state) => state.nodes)
    const zones = useUiStore((state) => state.zones)
    const historyPast = useUiStore((state) => state.historyPast)
    const historyFuture = useUiStore((state) => state.historyFuture)
    const undo = useUiStore((state) => state.undo)
    const redo = useUiStore((state) => state.redo)
    const dirtyRevision = useUiStore((state) => state.dirtyRevision)
    const [historyBusy, setHistoryBusy] = useState(false)
    const historyInFlight = useRef(false)
    const edgeKind = useUiStore((state) => state.edgeKind)
    const setEdgeKind = useUiStore((state) => state.setEdgeKind)
    const nodeFilter = useUiStore((state) => state.nodeFilter)
    const setNodeFilter = useUiStore((state) => state.setNodeFilter)
    const runDiagnostics = useUiStore((state) => state.runDiagnostics)
    const selectNodes = useUiStore((state) => state.selectNodes)
    const setRightCollapsed = useUiStore((state) => state.setRightCollapsed)
    const addMessage = useUiStore((state) => state.addMessage)
    const canvasTool = useUiStore((state) => state.canvasTool)
    const setCanvasTool = useUiStore((state) => state.setCanvasTool)
    const canvasMode = useUiStore((state) => state.canvasMode)
    const {fitView, fitBounds, screenToFlowPosition, setCenter, getViewport} = useReactFlow()
    const [shortcutsOpen, setShortcutsOpen] = useState(false)
    const [libraryOpen, setLibraryOpen] = useState(false)
    const [disclaimerOpen, setDisclaimerOpen] = useState(false)
    const assets = useUiStore((state) => (libraryOpen ? state.savedAssets : EMPTY_LIBRARY_ASSETS))
    const userId = useUserStore((state) => state.user?.id)

    const undoReason = canvasRuntime
        ? !canvasRuntime.canMutate
            ? translate('components.canvas.chrome.canvas.toolbar.66017b87')
            : historyBusy
              ? translate('components.canvas.chrome.canvas.toolbar.803c6483')
              : dirtyRevision > 0
                ? translate('components.canvas.chrome.canvas.toolbar.5a246d7e')
                : !canvasRuntime.undoAvailable
                  ? translate('components.canvas.chrome.canvas.toolbar.ee742488')
                  : ''
        : !historyPast.length
          ? translate('components.canvas.chrome.canvas.toolbar.85510d40')
          : ''
    const redoReason = canvasRuntime
        ? translate('components.canvas.chrome.canvas.toolbar.98935d1b')
        : !historyFuture.length
          ? translate('components.canvas.chrome.canvas.toolbar.9e0fcbc3')
          : ''
    const undoFromToolbar = async () => {
        if (undoReason || historyInFlight.current) return
        if (!canvasRuntime) {
            undo()
            return
        }
        historyInFlight.current = true
        setHistoryBusy(true)
        try {
            await canvasRuntime.undoLast()
        } catch (error) {
            message.error(apiErrorMessage(error, translate('components.canvas.chrome.canvas.toolbar.b3b3bbf6')))
        } finally {
            historyInFlight.current = false
            setHistoryBusy(false)
        }
    }

    const fitAll = () => {
        if (!nodes.length) {
            void fitView({padding: 0.14, duration: 220})
            return
        }
        const left = Math.min(...nodes.map((node) => node.position.x))
        const top = Math.min(...nodes.map((node) => node.position.y))
        const right = Math.max(...nodes.map((node) => node.position.x + nodeDimensions(node).width))
        const bottom = Math.max(...nodes.map((node) => node.position.y + nodeDimensions(node).height))
        void fitBounds({x: left, y: top, width: right - left, height: bottom - top}, {padding: 0.14, duration: 220})
    }

    const addAtZone = (kind: NodeKind, data?: Partial<NodeData>) => {
        if (canvasMode === 'free') {
            const pane = document.querySelector<HTMLElement>('.canvas .react-flow__pane')
            const paneRect = pane?.getBoundingClientRect()
            const center = paneRect
                ? {x: paneRect.left + paneRect.width / 2, y: paneRect.top + paneRect.height / 2}
                : {x: window.innerWidth / 2, y: window.innerHeight / 2}
            const flowCenter = screenToFlowPosition(center)
            const size = NODE_DEFAULT_DIMENSIONS[kind]
            const current = useUiStore.getState()
            const position =
                current.nodes.length > 0
                    ? undefined
                    : {x: flowCenter.x - size.width / 2, y: flowCenter.y - size.height / 2}
            const nodeId = addUserNode(kind, position, {
                title: STUDIO_NODE_META[kind].label,
                zoneId: defaultZoneByKind(kind),
                ...data
            })
            const added = useUiStore.getState().nodes.find((node) => node.id === nodeId)
            if (added) {
                const actualSize = nodeDimensions(added)
                void setCenter(added.position.x + actualSize.width / 2, added.position.y + actualSize.height / 2, {
                    zoom: getViewport().zoom,
                    duration: 220
                })
            }
            return nodeId
        }
        const zoneId = canvasMode === 'flow' ? defaultZoneByKind(kind) : undefined
        const zone = zones.find((item) => item.id === zoneId)
        const peers = zoneId ? nodes.filter((node) => node.data.zoneId === zoneId).length : nodes.length
        return addNode(
            kind,
            {
                x: (zone?.position.x ?? 80) + 32 + (peers % 2) * 250,
                y: (zone?.position.y ?? 80) + 72 + Math.floor(peers / 2) * 190
            },
            {
                title: `${STUDIO_NODE_META[kind].label} ${peers + 1}`,
                zoneId,
                ...data
            }
        )
    }

    const openLibrary = () => {
        if (hasSignedDisclaimer(window.localStorage, userId)) setLibraryOpen(true)
        else setDisclaimerOpen(true)
    }

    const placeLibraryPick = (pick: MaterialPick) => {
        if (pick.kind === 'node') {
            if (!canvasRuntime) {
                addAtZone(pick.nodeKind, pick.data)
                return
            }
            if (!canvasRuntime.canMutate) {
                message.warning(translate('components.canvas.chrome.canvas.toolbar.66017b87'))
                return
            }
            const {scopeKey} = useUiStore.getState()
            const nodeId = addAtZone(pick.nodeKind, {...pick.data, status: 'queued', canvasTransient: true})
            if (!nodeId) return
            const isCurrent = () => {
                const state = useUiStore.getState()
                return (
                    state.scopeKey === scopeKey &&
                    state.nodes.some(
                        ({id, data}) =>
                            id === nodeId &&
                            data.canvasTransient &&
                            data.status === 'queued' &&
                            data.kind === pick.nodeKind &&
                            data.mediaUrl === pick.data.mediaUrl
                    )
                )
            }
            void resolveCatalogMaterial(pick, canvasRuntime.resolveResourceReference, isCurrent)
                .then((data) => {
                    if (isCurrent()) useUiStore.getState().updateNodeData(nodeId, data)
                })
                .catch((error) => {
                    if (!isCurrent()) return
                    useUiStore.getState().updateNodeData(nodeId, {
                        status: 'failed',
                        errorMessage: apiErrorMessage(
                            error,
                            translate('components.canvas.chrome.canvas.toolbar.3ab7f002')
                        )
                    })
                })
            return
        }
        const ref = pick.ref
        if (ref.nodeId && nodes.some((node) => node.id === ref.nodeId)) {
            selectNodes([ref.nodeId])
            window.dispatchEvent(new CustomEvent('canvas:focus-node', {detail: {nodeId: ref.nodeId}}))
            return
        }
        if (!ref.previewUrl) return
        const kind: NodeKind = ref.mediaKind === 'video' ? 'video' : ref.mediaKind === 'audio' ? 'voice' : 'image'
        addAtZone(kind, {
            title: ref.title,
            status: 'success',
            mediaUrl: ref.previewUrl,
            mediaKind: ref.mediaKind,
            ...(ref.assetId && /^\d+$/.test(ref.assetId) ? {canvasResourceIds: [ref.assetId]} : {})
        })
    }

    const addMenu: MenuProps = {
        className: 'add-menu add-menu--canvas',
        items: PANE_ADD_MENU.map(({kind}) => ({
            key: kind,
            label: <AddNodeMenuLabel kind={kind} />,
            onClick: () => addAtZone(kind)
        }))
    }

    const flowAddMenu: MenuProps = {
        className: 'add-menu add-menu--canvas',
        items: [
            {
                key: 'project-config',
                icon: <DeploymentUnitOutlined />,
                label: translate('components.canvas.chrome.canvas.toolbar.2a17fedd'),
                onClick: () => requestFlowEditor('global-setting')
            },
            ...(
                [
                    ['story-script', translate('components.canvas.chrome.canvas.toolbar.d278a875')],
                    ['scene-character', translate('components.canvas.chrome.canvas.toolbar.420fba2a')],
                    ['storyboard-script', translate('components.canvas.chrome.canvas.toolbar.72be2adf')],
                    ['storyboard-video', translate('components.canvas.chrome.canvas.toolbar.3c611d26')],
                    ['dubbing', translate('components.canvas.chrome.canvas.toolbar.126494fb')],
                    ['preview', translate('components.canvas.chrome.canvas.toolbar.74d540bc')]
                ] as const
            ).map(([step, label]) => ({
                key: step,
                icon: <DeploymentUnitOutlined />,
                label,
                onClick: () => requestFlowEditor(step)
            }))
        ]
    }

    const moreMenu: MenuProps = {
        className: 'toolbar-more-menu toolbar-more-menu--canvas',
        selectable: false,
        items: [
            {
                key: 'edge',
                icon: <DeploymentUnitOutlined />,
                label: translate('components.canvas.chrome.canvas.toolbar.baa55dc0'),
                popupClassName: CANVAS_SUBMENU_CLASS,
                children: (
                    [
                        [
                            'edge:flow',
                            translate('components.canvas.chrome.canvas.toolbar.c7161476'),
                            edgeKind === 'flow'
                        ],
                        [
                            'edge:reference',
                            translate('components.canvas.chrome.canvas.toolbar.de325665'),
                            edgeKind === 'reference'
                        ],
                        [
                            'edge:sequence',
                            translate('components.canvas.chrome.canvas.toolbar.a14ba1a4'),
                            edgeKind === 'sequence'
                        ]
                    ] as const
                ).map(([key, label, checked]) => ({
                    key,
                    label: (
                        <span className="toolbar-more-option">
                            <span>{label}</span>
                            {checked ? <CheckOutlined aria-hidden /> : null}
                        </span>
                    )
                }))
            },
            {
                key: 'filter',
                icon: <FilterOutlined />,
                label: translate('components.canvas.chrome.canvas.toolbar.61ffb1a9'),
                popupClassName: CANVAS_SUBMENU_CLASS,
                children: (
                    [
                        [
                            'filter:all',
                            translate('components.canvas.chrome.canvas.toolbar.cf760bbd'),
                            nodeFilter === 'all'
                        ],
                        [
                            'filter:rerun',
                            translate('components.canvas.chrome.canvas.toolbar.583f72e9'),
                            nodeFilter === 'rerun'
                        ]
                    ] as const
                ).map(([key, label, checked]) => ({
                    key,
                    label: (
                        <span className="toolbar-more-option">
                            <span>{label}</span>
                            {checked ? <CheckOutlined aria-hidden /> : null}
                        </span>
                    )
                }))
            },
            {type: 'divider'},
            ...(canvasMode === 'flow'
                ? [
                      {
                          key: 'zones',
                          icon: <ApartmentOutlined />,
                          label: translate('components.canvas.chrome.canvas.toolbar.49a8ba1a'),
                          disabled: true
                      } as const
                  ]
                : []),
            {
                key: 'diagnostics',
                icon: <SafetyCertificateOutlined />,
                label: translate('components.canvas.chrome.canvas.toolbar.7442bd5f')
            }
        ],
        onClick: ({key}) => {
            if (key.startsWith('edge:')) setEdgeKind(key.slice(5) as EdgeKind)
            else if (key.startsWith('filter:')) setNodeFilter(key.slice(7) as 'all' | 'rerun')
            else if (key === 'diagnostics') {
                const result = runDiagnostics()
                const relatedNodeIds = [...new Set(result.map((item) => item.nodeId).filter(Boolean))] as string[]
                if (relatedNodeIds.length) selectNodes(relatedNodeIds)
                if (!result.length) {
                    message.success(translate('components.canvas.chrome.canvas.toolbar.eb98e1df'))
                    return
                }
                message.warning(
                    translate('components.canvas.chrome.canvas.toolbar.5e26912b', {p0: result.length ?? ''})
                )
                if (canvasMode === 'flow') {
                    setRightCollapsed(false)
                    addMessage({
                        role: 'assistant',
                        content: [
                            translate('components.canvas.chrome.canvas.toolbar.4e334f7a', {p0: result.length ?? ''}),
                            ...result.map((item, index) =>
                                item.action
                                    ? translate('components.canvas.chrome.canvas.toolbar.diagnosticItemWithAction', {
                                          p0: index + 1,
                                          p1: item.severity,
                                          p2: item.title,
                                          p3: item.reason,
                                          p4: item.action
                                      })
                                    : translate('components.canvas.chrome.canvas.toolbar.diagnosticItem', {
                                          p0: index + 1,
                                          p1: item.severity,
                                          p2: item.title,
                                          p3: item.reason
                                      })
                            )
                        ].join('\n')
                    })
                }
            }
        }
    }

    const dropdownClassNames = {root: 'canvas-menu-overlay canvas-menu-overlay--canvas'}

    const addControl = (
        <CanvasTooltip
            title={
                canvasMode === 'flow'
                    ? translate('components.canvas.chrome.canvas.toolbar.598cf857')
                    : translate('components.canvas.chrome.canvas.toolbar.2548f3c2')
            }
            key="add"
        >
            <span className="canvas-tool-trigger">
                <Dropdown
                    menu={canvasMode === 'flow' ? flowAddMenu : addMenu}
                    trigger={['click']}
                    placement="bottomLeft"
                    classNames={dropdownClassNames}
                >
                    <Button
                        className="canvas-tool canvas-tool--primary"
                        type="text"
                        icon={<StudioChromeIcon name="addNode" fallback={<AppstoreAddOutlined />} />}
                        aria-label={
                            canvasMode === 'flow'
                                ? translate('components.canvas.chrome.canvas.toolbar.0f86ad37')
                                : translate('components.canvas.chrome.canvas.toolbar.2548f3c2')
                        }
                    />
                </Dropdown>
            </span>
        </CanvasTooltip>
    )
    const addFirst = toolbarControlOrder(canvasMode)[0] === 'add'

    const toolbar = (
        <div className="canvas-toolbar" aria-label={translate('components.canvas.chrome.canvas.toolbar.5b3491c8')}>
            {addFirst ? addControl : null}
            {addFirst ? <span className="canvas-toolbar__divider" /> : null}
            <CanvasTooltip title={translate('components.canvas.chrome.canvas.toolbar.b9e7c1b2')}>
                <Button
                    className={`canvas-tool${canvasTool === 'select' ? ' is-active' : ''}`}
                    type="text"
                    icon={<StudioChromeIcon name="select" fallback={<BorderOutlined />} />}
                    aria-label={translate('components.canvas.chrome.canvas.toolbar.c84d76b5')}
                    onClick={() => setCanvasTool('select')}
                />
            </CanvasTooltip>
            <CanvasTooltip title={translate('components.canvas.chrome.canvas.toolbar.5a9614c7')}>
                <Button
                    className={`canvas-tool${canvasTool === 'pan' ? ' is-active' : ''}`}
                    type="text"
                    icon={<StudioChromeIcon name="hand" fallback={<DragOutlined />} />}
                    aria-label={translate('components.canvas.chrome.canvas.toolbar.57cf066f')}
                    onClick={() => setCanvasTool('pan')}
                />
            </CanvasTooltip>
            <span className="canvas-toolbar__divider" />
            <CanvasTooltip title={translate('components.canvas.chrome.canvas.toolbar.ae26058f')}>
                <Button
                    className={`canvas-tool${libraryOpen ? ' is-active' : ''}`}
                    type="text"
                    icon={<StudioChromeIcon name="library" fallback={<DatabaseOutlined />} />}
                    aria-label={translate('components.canvas.chrome.canvas.toolbar.ae26058f')}
                    aria-expanded={libraryOpen}
                    onClick={openLibrary}
                />
            </CanvasTooltip>
            <CanvasTooltip title={undoReason || translate('components.canvas.chrome.canvas.toolbar.54ce54f6')}>
                <Button
                    className="canvas-tool"
                    type="text"
                    icon={<StudioChromeIcon name="undo" fallback={<UndoOutlined />} />}
                    aria-label={translate('components.canvas.chrome.canvas.toolbar.041da4d4')}
                    disabled={Boolean(undoReason)}
                    onClick={() => void undoFromToolbar()}
                />
            </CanvasTooltip>
            <CanvasTooltip title={redoReason || translate('components.canvas.chrome.canvas.toolbar.341ba4c6')}>
                <Button
                    className="canvas-tool"
                    type="text"
                    icon={<StudioChromeIcon name="redo" fallback={<RedoOutlined />} />}
                    aria-label={translate('components.canvas.chrome.canvas.toolbar.57d02f90')}
                    disabled={Boolean(redoReason)}
                    onClick={redo}
                />
            </CanvasTooltip>
            <CanvasTooltip title={translate('components.canvas.chrome.canvas.toolbar.d9f048a7')}>
                <Button
                    className="canvas-tool"
                    type="text"
                    icon={<StudioChromeIcon name="fitView" fallback={<CompressOutlined />} />}
                    aria-label={translate('components.canvas.chrome.canvas.toolbar.d9f048a7')}
                    onClick={fitAll}
                />
            </CanvasTooltip>
            <span className="canvas-toolbar__divider" />
            {!addFirst ? addControl : null}
            <CanvasPopover
                content={<CanvasShortcutSheet onClose={() => setShortcutsOpen(false)} />}
                open={shortcutsOpen}
                onOpenChange={setShortcutsOpen}
                trigger="click"
                placement="bottom"
                classNames={{root: 'canvas-shortcuts-popover'}}
            >
                <span className="canvas-tool-trigger">
                    <CanvasTooltip title={translate('components.canvas.chrome.canvas.toolbar.6cc4fb75')}>
                        <Button
                            className={`canvas-tool${shortcutsOpen ? ' is-active' : ''}`}
                            type="text"
                            icon={
                                <StudioChromeIcon
                                    name="shortcuts"
                                    fallback={
                                        <svg
                                            width="16"
                                            height="16"
                                            viewBox="0 0 24 24"
                                            fill="none"
                                            stroke="currentColor"
                                            strokeWidth="1.6"
                                            strokeLinecap="round"
                                            aria-hidden="true"
                                        >
                                            <path d="M3 6h18a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2Zm2 3h2m2 0h2m2 0h2m2 0h2M6 12h2m2 0h2m2 0h2m2 0h2M8 15h8" />
                                        </svg>
                                    }
                                />
                            }
                            aria-label={translate('components.canvas.chrome.canvas.toolbar.6cc4fb75')}
                            aria-expanded={shortcutsOpen}
                        />
                    </CanvasTooltip>
                </span>
            </CanvasPopover>
            <CanvasTooltip title={translate('components.canvas.chrome.canvas.toolbar.98a1dacf')}>
                <span className="canvas-tool-trigger">
                    <Dropdown
                        menu={moreMenu}
                        trigger={['click']}
                        placement="bottomLeft"
                        classNames={dropdownClassNames}
                    >
                        <Button
                            className="canvas-tool"
                            type="text"
                            icon={<MoreOutlined />}
                            aria-label={translate('components.canvas.chrome.canvas.toolbar.ae1c6e22')}
                        />
                    </Dropdown>
                </span>
            </CanvasTooltip>
        </div>
    )
    return (
        <>
            {canvasMode === 'free' && chromeTarget ? createPortal(toolbar, chromeTarget) : toolbar}
            <StudioDisclaimerModal
                open={disclaimerOpen}
                variant={canvasMode}
                onCancel={() => setDisclaimerOpen(false)}
                onAgree={() => {
                    signDisclaimer(window.localStorage, userId)
                    setDisclaimerOpen(false)
                    setLibraryOpen(true)
                }}
            />
            <MaterialLibraryModal
                open={libraryOpen}
                onOpenChange={setLibraryOpen}
                nodes={nodes}
                assets={assets}
                onPick={placeLibraryPick}
            />
        </>
    )
}

export const CanvasToolbar = memo(CanvasToolbarComponent)

export function toolbarControlOrder(mode: 'flow' | 'free'): string[] {
    const primary = ['select', 'pan', 'library', 'undo', 'redo', 'fit']
    return mode === 'flow' ? ['add', ...primary, 'shortcuts', 'more'] : [...primary, 'add', 'shortcuts', 'more']
}
