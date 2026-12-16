'use client'

import {useI18n, useTranslation} from '@/locales'
import {
    AppstoreOutlined,
    CheckOutlined,
    CloseOutlined,
    CopyOutlined,
    DeleteOutlined,
    HistoryOutlined,
    LinkOutlined,
    ReloadOutlined,
    SettingOutlined,
    TeamOutlined,
    ThunderboltOutlined,
    UserAddOutlined
} from '@ant-design/icons'
import {
    Button,
    ConfigProvider,
    Empty,
    InputNumber,
    message,
    Modal,
    Pagination,
    Select,
    Space,
    Spin,
    Switch,
    Tag
} from 'antd'
import {type RefObject, useCallback, useEffect, useMemo, useRef, useState} from 'react'
import {useRouter} from 'next/navigation'
import type {
    CanvasApplication,
    CanvasDraft,
    CanvasInvite,
    CanvasMember,
    CanvasProjectSetting,
    CanvasShare,
    CanvasTaskHistory
} from '@/types/canvas-api'
import type {CanvasProjectWorkspaceRuntime} from '@/hooks/studio/use-canvas-project-workspace'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import {
    canvasApplicationList,
    canvasApplicationReview,
    canvasInviteCreate,
    canvasInviteList,
    canvasInviteRevoke,
    canvasMemberExit,
    canvasMemberList,
    canvasMemberRemove,
    canvasMemberRole,
    canvasProjectSettingList,
    canvasProjectSettingUpdate,
    canvasShareCreate,
    canvasShareList,
    canvasShareRevoke,
    canvasShareUpdate
} from '@/utils/business/canvas'
import {withAppBasePath} from '@/utils/app-base-path'
import {apiErrorMessage} from '@/utils/api-error'
import {
    type CanvasAccessUncertainty,
    canvasAccessUncertaintyStore,
    createCanvasAccessLinkSafely
} from '@/utils/canvas/canvas-access-creation'
import './canvas-project-panel-styles'

type PanelTab = 'members' | 'node' | 'history' | 'limits' | 'access' | 'shares' | 'settings'

const CAPACITY_LABEL_KEYS: Record<string, string> = {
    maxProjectsPerOwner: 'components.canvas.canvas.project.panel.f7e68c78',
    maxNodesPerWorkspace: 'components.canvas.canvas.project.panel.70034ca2',
    maxMembersPerProject: 'components.canvas.canvas.project.panel.9b6721eb',
    maxOnlineEditors: 'components.canvas.canvas.project.panel.ba445a3b'
}

const ACCESS_STATUS_LABEL_KEYS: Record<CanvasInvite['status'] | CanvasShare['status'], string> = {
    ACTIVE: 'components.canvas.canvas.project.panel.6b6413f8',
    REVOKED: 'components.canvas.canvas.project.panel.d8153db4',
    EXPIRED: 'components.canvas.canvas.project.panel.3669ceee'
}

async function writeClipboardText(value: string, translate: ReturnType<typeof useTranslation>) {
    try {
        await navigator.clipboard.writeText(value)
    } catch {
        const input = document.createElement('textarea')
        input.value = value
        input.style.position = 'fixed'
        input.style.opacity = '0'
        const copyHost = document.querySelector('dialog.canvas-project-panel[open]') || document.body
        copyHost.appendChild(input)
        input.select()
        const copied = document.execCommand('copy')
        input.remove()
        if (!copied) throw new Error(translate('components.canvas.canvas.project.panel.d84a4a0c'))
    }
}

async function copySecretLink(
    kind: 'invite' | 'share',
    token: string,
    feedback: {success: (text: string) => unknown; error: (text: string) => unknown},
    translate: ReturnType<typeof useTranslation>
) {
    const path = kind === 'invite' ? '/canvas/invite' : '/canvas/share'
    const link = `${window.location.origin}${withAppBasePath(path)}#token=${encodeURIComponent(token)}`
    try {
        await writeClipboardText(link, translate)
        feedback.success(
            kind === 'invite'
                ? translate('components.canvas.canvas.project.panel.a3a1d6b4')
                : translate('components.canvas.canvas.project.panel.69bd5911')
        )
    } catch {
        feedback.error(translate('components.canvas.canvas.project.panel.106b14d5'))
    }
}

function NumberWithUnit({
    min,
    max,
    value,
    unit,
    onChange
}: {
    min: number
    max: number
    value: number
    unit: string
    onChange: (value: number) => void
}) {
    useTranslation()
    return (
        <Space.Compact>
            <InputNumber min={min} max={max} value={value} onChange={(next) => onChange(Number(next) || min)} />
            <Button disabled tabIndex={-1}>
                {unit}
            </Button>
        </Space.Compact>
    )
}

export function CanvasProjectPanel({
    runtime,
    open: controlledOpen,
    showTrigger = true,
    onOpenChange,
    returnFocusRef
}: {
    runtime: CanvasProjectWorkspaceRuntime
    open?: boolean
    showTrigger?: boolean
    onOpenChange?: (open: boolean) => void
    returnFocusRef?: RefObject<HTMLElement | null>
}) {
    const translate = useTranslation()
    const i18n = useI18n()
    const router = useRouter()
    const projectId = runtime.project ? String(runtime.project.projectId) : ''
    const dialogRef = useRef<HTMLDialogElement>(null)
    const triggerRef = useRef<HTMLButtonElement>(null)
    const [panelMessage, messageContextHolder] = message.useMessage({
        getContainer: () => dialogRef.current || document.body
    })
    const panelMessageRef = useRef(panelMessage)
    useEffect(() => {
        panelMessageRef.current = panelMessage
    }, [panelMessage])
    const [internalOpen, setInternalOpen] = useState(false)
    const open = controlledOpen ?? internalOpen
    const [tab, setTab] = useState<PanelTab>('members')
    const [loading, setLoading] = useState(false)
    const [members, setMembers] = useState<CanvasMember[]>([])
    const [membersLoaded, setMembersLoaded] = useState(false)
    const [invites, setInvites] = useState<CanvasInvite[]>([])
    const [applications, setApplications] = useState<CanvasApplication[]>([])
    const [applicationsLoaded, setApplicationsLoaded] = useState(false)
    const [shares, setShares] = useState<CanvasShare[]>([])
    const [sharesLoaded, setSharesLoaded] = useState(false)
    const [settings, setSettings] = useState<CanvasProjectSetting[]>([])
    const [inviteRole, setInviteRole] = useState<'EDITOR' | 'VIEWER'>('EDITOR')
    const [inviteDays, setInviteDays] = useState(7)
    const [inviteUses, setInviteUses] = useState(10)
    const [newInviteToken, setNewInviteToken] = useState('')
    const [newShareToken, setNewShareToken] = useState('')
    const [uncertainInviteState, setUncertainInviteState] = useState<{
        projectId: string
        value: CanvasAccessUncertainty | null
    } | null>(null)
    const [uncertainShareState, setUncertainShareState] = useState<{
        projectId: string
        value: CanvasAccessUncertainty | null
    } | null>(null)
    const [shareDays, setShareDays] = useState(7)
    const [history, setHistory] = useState<CanvasTaskHistory | null>(null)
    const [historyPage, setHistoryPage] = useState(1)
    const [historyLoading, setHistoryLoading] = useState(false)
    const [drafts, setDrafts] = useState<CanvasDraft[]>([])
    const [draftLoading, setDraftLoading] = useState(false)
    const [transferBusyId, setTransferBusyId] = useState('')
    const [transferredIds, setTransferredIds] = useState<string[]>([])
    const [pendingMutation, setPendingMutation] = useState('')
    const mutationRef = useRef('')
    const activeNodeId = useStudioUiStore((state) => state.activeNodeId)
    const selectedNodeIds = useStudioUiStore((state) => state.selectedNodeIds)
    const activeNode = useStudioUiStore((state) => state.nodes.find((item) => item.id === state.activeNodeId))
    const project = runtime.project
    const uncertainInvite =
        uncertainInviteState?.projectId === projectId
            ? uncertainInviteState.value
            : canvasAccessUncertaintyStore.read(projectId, 'invite')
    const uncertainShare =
        uncertainShareState?.projectId === projectId
            ? uncertainShareState.value
            : canvasAccessUncertaintyStore.read(projectId, 'share')
    const setUncertainInvite = (value: CanvasAccessUncertainty | null) => {
        if (value) canvasAccessUncertaintyStore.write(projectId, 'invite', value)
        else canvasAccessUncertaintyStore.clear(projectId, 'invite')
        setUncertainInviteState({projectId, value})
    }
    const setUncertainShare = (value: CanvasAccessUncertainty | null) => {
        if (value) canvasAccessUncertaintyStore.write(projectId, 'share', value)
        else canvasAccessUncertaintyStore.clear(projectId, 'share')
        setUncertainShareState({projectId, value})
    }
    const owner = runtime.role === 'OWNER'
    const activeTab =
        owner || tab === 'members' || tab === 'node' || tab === 'history' || tab === 'limits' ? tab : 'members'
    const refreshCollaboration = runtime.refreshCollaboration
    const loadNodeHistory = runtime.loadNodeHistory
    const runtimeLoadDrafts = runtime.loadDrafts

    const dateText = (value?: string | null): string => {
        if (!value) return '--'
        const date = new Date(value.replace(/-/g, '/'))
        return Number.isNaN(date.getTime()) ? value : i18n.formatDate(date, {hour12: false})
    }

    const collaborationStatusText = (targetRuntime: CanvasProjectWorkspaceRuntime): string => {
        if (targetRuntime.collaborationStatus === 'connected')
            return translate('components.canvas.canvas.project.panel.1d91b8da')
        if (targetRuntime.collaborationStatus === 'reconnecting')
            return translate('components.canvas.canvas.project.panel.da162218')
        if (targetRuntime.collaborationStatus === 'paused')
            return translate('components.canvas.canvas.project.panel.0a6e48f5')
        if (targetRuntime.collaborationStatus === 'connecting')
            return translate('components.canvas.canvas.project.panel.72b3898e')
        return translate('components.canvas.canvas.project.panel.751b76a3')
    }

    const setPanelOpen = (nextOpen: boolean) => {
        if (controlledOpen === undefined) setInternalOpen(nextOpen)
        onOpenChange?.(nextOpen)
    }

    useEffect(() => {
        const dialog = dialogRef.current
        if (!dialog) return
        if (open && !dialog.open) dialog.showModal()
        if (!open && dialog.open) dialog.close()
    }, [open])

    function closePanel() {
        if (dialogRef.current?.open) dialogRef.current.close()
        setPanelOpen(false)
        setNewInviteToken('')
        setNewShareToken('')
        const focusTarget = returnFocusRef?.current || triggerRef.current
        focusTarget?.focus()
    }

    function openPanel() {
        if (!dialogRef.current?.open) dialogRef.current?.showModal()
        setPanelOpen(true)
    }

    const loadMembers = useCallback(async () => {
        if (!projectId) return
        const data = await canvasMemberList(projectId)
        setMembers(data.items || [])
        setMembersLoaded(true)
    }, [projectId])

    const loadOwnerData = useCallback(async () => {
        if (!projectId || !owner) return
        const results = await Promise.allSettled([
            canvasInviteList(projectId),
            canvasApplicationList(projectId),
            canvasShareList(projectId),
            canvasProjectSettingList(projectId)
        ])
        const [inviteData, applicationData, shareData, settingData] = results
        if (inviteData.status === 'fulfilled') setInvites(inviteData.value.items || [])
        if (applicationData.status === 'fulfilled') {
            setApplications(applicationData.value.items || [])
            setApplicationsLoaded(true)
        }
        if (shareData.status === 'fulfilled') {
            setShares(shareData.value.items || [])
            setSharesLoaded(true)
        }
        if (settingData.status === 'fulfilled') setSettings(settingData.value.items || [])
        const failed = results.find((result) => result.status === 'rejected')
        if (failed?.status === 'rejected') throw failed.reason
    }, [owner, projectId])

    const reload = useCallback(async () => {
        if (!projectId) return
        setLoading(true)
        try {
            await Promise.all([loadMembers(), loadOwnerData(), refreshCollaboration()])
        } catch (error: unknown) {
            panelMessage.error(apiErrorMessage(error, translate('components.canvas.canvas.project.panel.a0023a5f')))
        } finally {
            setLoading(false)
        }
    }, [loadMembers, loadOwnerData, panelMessage, projectId, refreshCollaboration, translate])

    const previousOpenRef = useRef(false)
    useEffect(() => {
        const justOpened = open && !previousOpenRef.current
        previousOpenRef.current = open
        if (justOpened) void reload()
    }, [open, reload])

    const loadHistory = useCallback(
        async (pageNum = 1) => {
            if (!activeNodeId) {
                setHistory(null)
                setHistoryPage(1)
                return
            }
            setHistoryLoading(true)
            try {
                setHistory(await loadNodeHistory(activeNodeId, pageNum))
                setHistoryPage(pageNum)
            } catch (error: unknown) {
                panelMessageRef.current.error(
                    apiErrorMessage(error, translate('components.canvas.canvas.project.panel.94eb28eb'))
                )
            } finally {
                setHistoryLoading(false)
            }
        },
        [activeNodeId, loadNodeHistory, translate]
    )

    const loadDrafts = useCallback(async () => {
        setDraftLoading(true)
        try {
            setDrafts(await runtimeLoadDrafts())
        } catch (error: unknown) {
            panelMessageRef.current.error(
                apiErrorMessage(error, translate('components.canvas.canvas.project.panel.c5ca46f2'))
            )
        } finally {
            setDraftLoading(false)
        }
    }, [runtimeLoadDrafts, translate])

    useEffect(() => {
        if (!open || tab !== 'node') return
        const timer = window.setTimeout(() => void loadDrafts(), 0)
        return () => window.clearTimeout(timer)
    }, [loadDrafts, open, tab])

    useEffect(() => {
        if (!open || activeTab !== 'history') return
        const timer = window.setTimeout(() => void loadHistory(1), 0)
        return () => window.clearTimeout(timer)
    }, [activeTab, loadHistory, open])

    const onlineIds = useMemo(
        () => new Set((runtime.collaboration?.onlineUsers || []).map((item) => String(item.userId))),
        [runtime.collaboration?.onlineUsers]
    )

    async function runMutation(key: string, action: () => Promise<void>) {
        if (mutationRef.current) return
        mutationRef.current = key
        setPendingMutation(key)
        try {
            await action()
        } finally {
            mutationRef.current = ''
            setPendingMutation('')
        }
    }

    async function changeRole(member: CanvasMember, roleCode: 'EDITOR' | 'VIEWER') {
        await runMutation(`role:${member.userId}`, async () => {
            try {
                await canvasMemberRole({projectId, userId: String(member.userId), roleCode})
                await loadMembers()
                panelMessage.success(translate('components.canvas.canvas.project.panel.512e2c84'))
            } catch (error: unknown) {
                panelMessage.error(apiErrorMessage(error, translate('components.canvas.canvas.project.panel.d94667f9')))
            }
        })
    }

    function removeMember(member: CanvasMember) {
        Modal.confirm({
            getContainer: () => dialogRef.current || document.body,
            title: translate('components.canvas.canvas.project.panel.7ca0d63c'),
            content: translate('components.canvas.canvas.project.panel.bb310b49', {
                p0:
                    (member.nickName ||
                        member.userName ||
                        translate('components.canvas.canvas.project.panel.e02ea0bf')) ??
                    ''
            }),
            okText: translate('components.canvas.canvas.project.panel.cde7cc12'),
            cancelText: translate('components.canvas.canvas.project.panel.000894d0'),
            okType: 'danger',
            className: 'create-flow-modal',
            async onOk() {
                try {
                    await canvasMemberRemove(projectId, String(member.userId))
                    await Promise.all([loadMembers(), refreshCollaboration()])
                    panelMessage.success(translate('components.canvas.canvas.project.panel.f96ce00b'))
                } catch (error: unknown) {
                    panelMessage.error(
                        apiErrorMessage(error, translate('components.canvas.canvas.project.panel.9977066f'))
                    )
                }
            }
        })
    }

    async function createInvite() {
        if (uncertainInvite) return
        await runMutation('invite:create', async () => {
            const result = await createCanvasAccessLinkSafely(
                async () => (await canvasInviteList(projectId)).items || [],
                () =>
                    canvasInviteCreate({
                        projectId,
                        roleCode: inviteRole,
                        validDays: inviteDays,
                        maxUses: inviteUses
                    })
            )
            if (result.status === 'created') {
                setNewInviteToken(result.value.inviteToken || '')
                await canvasInviteList(projectId)
                    .then((data) => setInvites(data.items || []))
                    .catch(() => undefined)
                panelMessage.success(translate('components.canvas.canvas.project.panel.0a52bde7'))
            } else if (result.status === 'uncertain') {
                if (result.rows) setInvites(result.rows)
                setUncertainInvite({beforeIds: result.beforeIds, newActiveIds: result.newActiveIds})
                panelMessage.warning(translate('components.canvas.canvas.project.panel.fc2da99a'))
            } else {
                panelMessage.error(
                    apiErrorMessage(result.error, translate('components.canvas.canvas.project.panel.df86a515'))
                )
            }
        })
    }

    async function reconcileUncertainInvite() {
        if (!uncertainInvite) return
        try {
            const rows = (await canvasInviteList(projectId)).items || []
            setInvites(rows)
            const known = new Set(uncertainInvite.beforeIds)
            const newActiveIds = rows
                .filter((item) => item.status === 'ACTIVE' && !known.has(String(item.id)))
                .map((item) => String(item.id))
            if (newActiveIds.length) {
                setUncertainInvite({...uncertainInvite, newActiveIds})
                panelMessage.warning(translate('components.canvas.canvas.project.panel.e955b42c'))
            } else {
                setUncertainInvite(null)
                panelMessage.success(translate('components.canvas.canvas.project.panel.3475a35b'))
            }
        } catch (error: unknown) {
            panelMessage.error(apiErrorMessage(error, translate('components.canvas.canvas.project.panel.761d9235')))
        }
    }

    async function review(application: CanvasApplication, decision: 'APPROVE' | 'REJECT') {
        await runMutation(`application:${application.id}`, async () => {
            try {
                await canvasApplicationReview({id: String(application.id), decision})
                const [applicationData, memberData, inviteData] = await Promise.all([
                    canvasApplicationList(projectId),
                    canvasMemberList(projectId),
                    canvasInviteList(projectId)
                ])
                setApplications(applicationData.items || [])
                setMembers(memberData.items || [])
                setInvites(inviteData.items || [])
                panelMessage.success(
                    decision === 'APPROVE'
                        ? translate('components.canvas.canvas.project.panel.3dbe35e2')
                        : translate('components.canvas.canvas.project.panel.cd209c24')
                )
            } catch (error: unknown) {
                panelMessage.error(apiErrorMessage(error, translate('components.canvas.canvas.project.panel.6d63deb7')))
            }
        })
    }

    async function revokeInvite(id: string) {
        await runMutation(`invite:revoke:${id}`, async () => {
            try {
                await canvasInviteRevoke(projectId, id)
                const rows = (await canvasInviteList(projectId)).items || []
                setInvites(rows)
                if (
                    uncertainInvite &&
                    !rows.some(
                        (item) => item.status === 'ACTIVE' && !uncertainInvite.beforeIds.includes(String(item.id))
                    )
                ) {
                    setUncertainInvite(null)
                }
                panelMessage.success(translate('components.canvas.canvas.project.panel.bdf5d3c5'))
            } catch (error: unknown) {
                panelMessage.error(apiErrorMessage(error, translate('components.canvas.canvas.project.panel.7ca35fd5')))
            }
        })
    }

    async function createShare() {
        if (uncertainShare) return
        await runMutation('share:create', async () => {
            const result = await createCanvasAccessLinkSafely(
                async () => (await canvasShareList(projectId)).items || [],
                () => canvasShareCreate({projectId, validDays: shareDays})
            )
            if (result.status === 'created') {
                setNewShareToken(result.value.shareToken || '')
                await canvasShareList(projectId)
                    .then((data) => setShares(data.items || []))
                    .catch(() => undefined)
                panelMessage.success(translate('components.canvas.canvas.project.panel.cdd11bfb'))
            } else if (result.status === 'uncertain') {
                if (result.rows) setShares(result.rows)
                setUncertainShare({beforeIds: result.beforeIds, newActiveIds: result.newActiveIds})
                panelMessage.warning(translate('components.canvas.canvas.project.panel.2d1bdc86'))
            } else {
                panelMessage.error(
                    apiErrorMessage(result.error, translate('components.canvas.canvas.project.panel.0996b991'))
                )
            }
        })
    }

    async function reconcileUncertainShare() {
        if (!uncertainShare) return
        try {
            const rows = (await canvasShareList(projectId)).items || []
            setShares(rows)
            const known = new Set(uncertainShare.beforeIds)
            const newActiveIds = rows
                .filter((item) => item.status === 'ACTIVE' && !known.has(String(item.id)))
                .map((item) => String(item.id))
            if (newActiveIds.length) {
                setUncertainShare({...uncertainShare, newActiveIds})
                panelMessage.warning(translate('components.canvas.canvas.project.panel.c506f519'))
            } else {
                setUncertainShare(null)
                panelMessage.success(translate('components.canvas.canvas.project.panel.193288ca'))
            }
        } catch (error: unknown) {
            panelMessage.error(apiErrorMessage(error, translate('components.canvas.canvas.project.panel.dbe011ce')))
        }
    }

    async function updateShare(id: string) {
        await runMutation(`share:update:${id}`, async () => {
            try {
                await canvasShareUpdate(projectId, id)
                setShares((await canvasShareList(projectId)).items || [])
                panelMessage.success(translate('components.canvas.canvas.project.panel.1d0d0cb7'))
            } catch (error: unknown) {
                panelMessage.error(apiErrorMessage(error, translate('components.canvas.canvas.project.panel.72596205')))
            }
        })
    }

    async function revokeShare(id: string) {
        await runMutation(`share:revoke:${id}`, async () => {
            try {
                await canvasShareRevoke(projectId, id)
                const rows = (await canvasShareList(projectId)).items || []
                setShares(rows)
                if (
                    uncertainShare &&
                    !rows.some(
                        (item) => item.status === 'ACTIVE' && !uncertainShare.beforeIds.includes(String(item.id))
                    )
                ) {
                    setUncertainShare(null)
                }
                panelMessage.success(translate('components.canvas.canvas.project.panel.810ba4b3'))
            } catch (error: unknown) {
                panelMessage.error(apiErrorMessage(error, translate('components.canvas.canvas.project.panel.0dea6fb1')))
            }
        })
    }

    const transferSetting = settings.find((item) => item.settingKey === 'asset.transfer.member.enabled')

    async function toggleTransfer(enabled: boolean) {
        if (!transferSetting) return
        await runMutation('setting:transfer', async () => {
            try {
                const updated = await canvasProjectSettingUpdate({
                    projectId,
                    settingKey: transferSetting.settingKey,
                    expectedVersion: transferSetting.version,
                    value: enabled
                })
                setSettings((current) =>
                    current.map((item) => (item.settingKey === updated.settingKey ? updated : item))
                )
                panelMessage.success(translate('components.canvas.canvas.project.panel.b91b84e6'))
            } catch (error: unknown) {
                panelMessage.error(apiErrorMessage(error, translate('components.canvas.canvas.project.panel.c43c2d33')))
                try {
                    setSettings((await canvasProjectSettingList(projectId)).items || [])
                } catch {}
            }
        })
    }

    async function exitProject() {
        try {
            await canvasMemberExit(projectId)
            panelMessage.success(translate('components.canvas.canvas.project.panel.52ba6540'))
            router.push('/works?tab=canvas')
        } catch (error: unknown) {
            panelMessage.error(apiErrorMessage(error, translate('components.canvas.canvas.project.panel.48e9636d')))
        }
    }

    async function copyProjectId() {
        try {
            await writeClipboardText(projectId, translate)
            panelMessage.success(translate('components.canvas.canvas.project.panel.23ac4290'))
        } catch {
            panelMessage.error(translate('components.canvas.canvas.project.panel.eb590114'))
        }
    }

    async function selectHistoryResult(resultId: string) {
        if (!activeNodeId) return
        setHistoryLoading(true)
        try {
            await runtime.selectNodeResult(activeNodeId, resultId)
            await loadHistory()
            panelMessage.success(translate('components.canvas.canvas.project.panel.2145ae8c'))
        } catch (error: unknown) {
            panelMessage.error(apiErrorMessage(error, translate('components.canvas.canvas.project.panel.3db3168f')))
        } finally {
            setHistoryLoading(false)
        }
    }

    async function applyHistoryText(taskId: string, inputObjectVersion: number, textContent: string) {
        if (!activeNodeId) return
        setHistoryLoading(true)
        try {
            await runtime.applyNodeTextResult(activeNodeId, taskId, inputObjectVersion, textContent)
            await loadHistory(historyPage)
            panelMessage.success(translate('components.canvas.canvas.project.panel.c06d162e'))
        } catch (error: unknown) {
            panelMessage.error(apiErrorMessage(error, translate('components.canvas.canvas.project.panel.ab5138a0')))
        } finally {
            setHistoryLoading(false)
        }
    }

    async function saveCurrentDraft() {
        if (!activeNodeId) return
        setDraftLoading(true)
        try {
            const existing = drafts.find((draft) => String(draft.objectId) === activeNodeId)
            await runtime.saveNodeDraft(activeNodeId, existing?.draftVersion || 0)
            await loadDrafts()
            panelMessage.success(translate('components.canvas.canvas.project.panel.da7a348d'))
        } catch (error: unknown) {
            await loadDrafts()
            panelMessage.error(apiErrorMessage(error, translate('components.canvas.canvas.project.panel.22c55261')))
        } finally {
            setDraftLoading(false)
        }
    }

    async function removeDraft(draft: CanvasDraft) {
        setDraftLoading(true)
        try {
            await runtime.deleteNodeDraft(String(draft.objectId), draft.draftVersion)
            await loadDrafts()
            panelMessage.success(translate('components.canvas.canvas.project.panel.c8150f2f'))
        } catch (error: unknown) {
            await loadDrafts()
            panelMessage.error(apiErrorMessage(error, translate('components.canvas.canvas.project.panel.7b5d2a26')))
        } finally {
            setDraftLoading(false)
        }
    }

    function applyDraft(draft: CanvasDraft) {
        const prompt =
            draft.payload && typeof draft.payload === 'object' && !Array.isArray(draft.payload)
                ? String((draft.payload as Record<string, unknown>).prompt || '')
                : ''
        const apply = (acceptStale: boolean) => {
            try {
                runtime.applyNodeDraft(draft, acceptStale)
                panelMessage.success(translate('components.canvas.canvas.project.panel.8db79dd9'))
            } catch (error: unknown) {
                panelMessage.error(apiErrorMessage(error, translate('components.canvas.canvas.project.panel.113d4989')))
            }
        }
        if (!draft.stale) {
            apply(false)
            return
        }
        const sharedPrompt =
            useStudioUiStore.getState().nodes.find((node) => node.id === String(draft.objectId))?.data.prompt || ''
        Modal.confirm({
            getContainer: () => dialogRef.current || document.body,
            title: translate('components.canvas.canvas.project.panel.2798a15c'),
            className: 'canvas-project-panel-confirm create-flow-modal',
            okText: translate('components.canvas.canvas.project.panel.91a495d9'),
            cancelText: translate('components.canvas.canvas.project.panel.5df1dbe9'),
            content: (
                <div className="canvas-draft-compare">
                    <strong>{translate('components.canvas.canvas.project.panel.c317ae87')}</strong>
                    <pre>{sharedPrompt}</pre>
                    <strong>{translate('components.canvas.canvas.project.panel.786b996d')}</strong>
                    <pre>{prompt}</pre>
                    <small>{translate('components.canvas.canvas.project.panel.bdfa989c')}</small>
                </div>
            ),
            onOk: () => apply(true)
        })
    }

    async function transfer(resourceId: string, assetName: string) {
        if (transferBusyId) return
        setTransferBusyId(resourceId)
        try {
            await runtime.transferResource(resourceId, assetName)
            setTransferredIds((items) => (items.includes(resourceId) ? items : [...items, resourceId]))
            panelMessage.success(translate('components.canvas.canvas.project.panel.5948fa97'))
        } catch (error: unknown) {
            panelMessage.error(apiErrorMessage(error, translate('components.canvas.canvas.project.panel.e95d3852')))
        } finally {
            setTransferBusyId('')
        }
    }

    async function copySelection() {
        await runMutation('node:copy', async () => {
            try {
                await runtime.copyNodes(selectedNodeIds.length ? selectedNodeIds : activeNodeId ? [activeNodeId] : [])
                panelMessage.success(translate('components.canvas.canvas.project.panel.3bf414cd'))
            } catch (error: unknown) {
                panelMessage.error(apiErrorMessage(error, translate('components.canvas.canvas.project.panel.75827e4f')))
            }
        })
    }

    async function undoCanvas() {
        await runMutation('node:undo', async () => {
            try {
                await runtime.undoLast()
                panelMessage.success(translate('components.canvas.canvas.project.panel.34751d61'))
            } catch (error: unknown) {
                panelMessage.error(apiErrorMessage(error, translate('components.canvas.canvas.project.panel.cd2a1ad7')))
            }
        })
    }

    const tabs: Array<{key: PanelTab; label: string; icon: React.ReactNode; ownerOnly?: boolean}> = [
        {key: 'members', label: translate('components.canvas.canvas.project.panel.86eada61'), icon: <TeamOutlined />},
        {key: 'node', label: translate('components.canvas.canvas.project.panel.daccf9c0'), icon: <AppstoreOutlined />},
        {
            key: 'history',
            label: translate('components.canvas.canvas.project.panel.82354d3e'),
            icon: <HistoryOutlined />
        },
        {
            key: 'limits',
            label: translate('components.canvas.canvas.project.panel.ff70e9e9'),
            icon: <ThunderboltOutlined />
        },
        {
            key: 'access',
            label: translate('components.canvas.canvas.project.panel.fd35c354'),
            icon: <UserAddOutlined />,
            ownerOnly: true
        },
        {
            key: 'shares',
            label: translate('components.canvas.canvas.project.panel.ddbaa6b4'),
            icon: <LinkOutlined />,
            ownerOnly: true
        },
        {
            key: 'settings',
            label: translate('components.canvas.canvas.project.panel.1f2cedf5'),
            icon: <SettingOutlined />,
            ownerOnly: true
        }
    ]
    const visibleTabs = tabs.filter((item) => owner || !item.ownerOnly)
    const pendingApplications = applications.filter((item) => item.status === 'PENDING').length
    const activeShares = shares.filter((item) => item.status === 'ACTIVE').length
    const historyRows = (history?.items || []).reduce<
        Array<{
            task: CanvasTaskHistory['items'][number]
            result: CanvasTaskHistory['items'][number]['results'][number] | null
        }>
    >((rows, task) => {
        if (task.results.length) rows.push(...task.results.map((result) => ({task, result})))
        else rows.push({task, result: null})
        return rows
    }, [])
    const selectedResources = activeNodeId ? runtime.nodeResources(activeNodeId) : []

    return (
        <>
            {showTrigger ? (
                <Button
                    ref={triggerRef}
                    icon={<TeamOutlined />}
                    className="canvas-project-panel-trigger"
                    onClick={openPanel}
                >
                    {translate('components.canvas.canvas.project.panel.535a8777')}
                    {runtime.collaboration?.onlineUsers?.length ? (
                        <em>{runtime.collaboration.onlineUsers.length}</em>
                    ) : null}
                </Button>
            ) : null}
            <dialog
                ref={dialogRef}
                className="canvas-project-panel"
                aria-labelledby="canvas-project-panel-title"
                onCancel={(event) => {
                    event.preventDefault()
                    closePanel()
                }}
            >
                <ConfigProvider getPopupContainer={() => dialogRef.current || document.body}>
                    {messageContextHolder}
                    <div className="canvas-project-panel__layout">
                        <aside className="canvas-project-panel__sidebar">
                            <nav
                                className="canvas-project-panel__tabs"
                                role="tablist"
                                aria-label={translate('components.canvas.canvas.project.panel.152b3e26')}
                            >
                                {visibleTabs.map((item, index) => (
                                    <button
                                        key={item.key}
                                        id={`canvas-project-panel-tab-${item.key}`}
                                        type="button"
                                        role="tab"
                                        aria-selected={activeTab === item.key}
                                        aria-controls="canvas-project-panel-view"
                                        tabIndex={activeTab === item.key ? 0 : -1}
                                        className={activeTab === item.key ? 'is-active' : ''}
                                        onClick={() => setTab(item.key)}
                                        onKeyDown={(event) => {
                                            const next =
                                                event.key === 'ArrowDown'
                                                    ? (index + 1) % visibleTabs.length
                                                    : event.key === 'ArrowUp'
                                                      ? (index - 1 + visibleTabs.length) % visibleTabs.length
                                                      : event.key === 'Home'
                                                        ? 0
                                                        : event.key === 'End'
                                                          ? visibleTabs.length - 1
                                                          : -1
                                            if (next < 0) return
                                            event.preventDefault()
                                            setTab(visibleTabs[next].key)
                                            document
                                                .getElementById(`canvas-project-panel-tab-${visibleTabs[next].key}`)
                                                ?.focus()
                                        }}
                                    >
                                        {item.icon}
                                        <span>{item.label}</span>
                                    </button>
                                ))}
                            </nav>
                        </aside>
                        <div className="canvas-project-panel__content">
                            <header className="canvas-project-panel__header">
                                <span className="canvas-project-panel__brand" aria-hidden="true">
                                    {(
                                        project?.projectName ||
                                        translate('components.canvas.canvas.project.panel.3458873b')
                                    ).slice(0, 1)}
                                </span>
                                <div className="canvas-project-panel__title">
                                    <h2 id="canvas-project-panel-title">
                                        {project?.projectName ||
                                            translate('components.canvas.canvas.project.panel.d4418a27')}
                                        <Tag>
                                            {owner
                                                ? translate('components.canvas.canvas.project.panel.c730ca24')
                                                : runtime.role === 'EDITOR'
                                                  ? translate('components.canvas.canvas.project.panel.1e55c9e7')
                                                  : translate('components.canvas.canvas.project.panel.dcb54c3f')}
                                        </Tag>
                                    </h2>
                                    <small>
                                        {translate('components.canvas.canvas.project.panel.0e89b15c', {p0: projectId})}
                                        <button
                                            type="button"
                                            className="canvas-project-panel__copy-id"
                                            aria-label={translate('components.canvas.canvas.project.panel.4ae6bc93')}
                                            onClick={() => void copyProjectId()}
                                        >
                                            <CopyOutlined />
                                        </button>
                                        ·{' '}
                                        {runtime.collaborationError
                                            ? translate(
                                                  'components.canvas.canvas.project.panel.collaborationWithError',
                                                  {
                                                      p0: collaborationStatusText(runtime),
                                                      p1: runtime.collaborationError
                                                  }
                                              )
                                            : collaborationStatusText(runtime)}
                                    </small>
                                </div>
                                {runtime.collaborationStatus === 'paused' ? (
                                    <Button
                                        size="small"
                                        type="text"
                                        icon={<LinkOutlined />}
                                        onClick={runtime.retryCollaboration}
                                    >
                                        {translate('components.canvas.canvas.project.panel.b0525c6d')}
                                    </Button>
                                ) : null}
                                <Button
                                    type="text"
                                    icon={<ReloadOutlined />}
                                    loading={loading}
                                    onClick={() => void reload()}
                                    aria-label={translate('components.canvas.canvas.project.panel.adb04e47')}
                                />
                                <button
                                    type="button"
                                    className="canvas-project-panel__close"
                                    aria-label={translate('components.canvas.canvas.project.panel.75db43ef')}
                                    onClick={closePanel}
                                >
                                    <CloseOutlined />
                                </button>
                            </header>
                            <div
                                id="canvas-project-panel-view"
                                className="canvas-project-panel__scroll"
                                role="tabpanel"
                                aria-labelledby={`canvas-project-panel-tab-${activeTab}`}
                            >
                                <div
                                    className="canvas-project-panel__overview"
                                    aria-label={translate('components.canvas.canvas.project.panel.c2c5ac99')}
                                >
                                    <div>
                                        <span>{translate('components.canvas.canvas.project.panel.1c6860b6')}</span>
                                        <strong>{membersLoaded ? members.length : '—'}</strong>
                                        <small>
                                            {runtime.entitlements?.effectiveLimits?.maxMembersPerProject == null
                                                ? translate('components.canvas.canvas.project.panel.4773647a')
                                                : translate('components.canvas.canvas.project.panel.8a4c9cd2', {
                                                      p0:
                                                          runtime.entitlements.effectiveLimits.maxMembersPerProject ??
                                                          ''
                                                  })}
                                        </small>
                                    </div>
                                    <div>
                                        <span>{translate('components.canvas.canvas.project.panel.3e2e69f6')}</span>
                                        <strong>{runtime.collaboration?.onlineUsers?.length ?? '—'}</strong>
                                        <small>
                                            {runtime.connected
                                                ? translate('components.canvas.canvas.project.panel.1c4b83b8')
                                                : translate('components.canvas.canvas.project.panel.ba1357eb')}
                                        </small>
                                    </div>
                                    <div>
                                        <span>{translate('components.canvas.canvas.project.panel.fa283c73')}</span>
                                        <strong>{owner && applicationsLoaded ? pendingApplications : '—'}</strong>
                                        <small>
                                            {owner
                                                ? translate('components.canvas.canvas.project.panel.c86ae74e')
                                                : translate('components.canvas.canvas.project.panel.cd87a307')}
                                        </small>
                                    </div>
                                    <div>
                                        <span>{translate('components.canvas.canvas.project.panel.87982b60')}</span>
                                        <strong>{owner && sharesLoaded ? activeShares : '—'}</strong>
                                        <small>
                                            {owner
                                                ? translate('components.canvas.canvas.project.panel.08126939')
                                                : translate('components.canvas.canvas.project.panel.cd87a307')}
                                        </small>
                                    </div>
                                </div>
                                <Spin spinning={loading}>
                                    {activeTab === 'members' ? (
                                        <section className="canvas-project-panel__section">
                                            <div className="canvas-project-panel__section-head">
                                                <h3>{translate('components.canvas.canvas.project.panel.882f10db')}</h3>
                                                <span>
                                                    {membersLoaded
                                                        ? translate('components.canvas.canvas.project.panel.7cf46141', {
                                                              p0: members.length ?? ''
                                                          })
                                                        : translate('components.canvas.canvas.project.panel.4d3cbdae')}
                                                </span>
                                            </div>
                                            <div
                                                className="canvas-project-panel__member-table"
                                                role="table"
                                                aria-label={translate(
                                                    'components.canvas.canvas.project.panel.6463f071'
                                                )}
                                            >
                                                <div className="canvas-project-panel__member-table-head" role="row">
                                                    <span role="columnheader">
                                                        {translate('components.canvas.canvas.project.panel.cf6e27f8')}
                                                    </span>
                                                    <span role="columnheader">
                                                        {translate('components.canvas.canvas.project.panel.154c18ba')}
                                                    </span>
                                                    <span role="columnheader">
                                                        {translate('components.canvas.canvas.project.panel.4b144f0e')}
                                                    </span>
                                                    <span role="columnheader">
                                                        {translate('components.canvas.canvas.project.panel.4467eb98')}
                                                    </span>
                                                    <span role="columnheader">
                                                        {translate('components.canvas.canvas.project.panel.f07d3c17')}
                                                    </span>
                                                    <span role="columnheader">
                                                        {translate('components.canvas.canvas.project.panel.eded7668')}
                                                    </span>
                                                    <span role="columnheader">
                                                        {translate('components.canvas.canvas.project.panel.a96c09ca')}
                                                    </span>
                                                </div>
                                                {members.map((member) => (
                                                    <div
                                                        className="canvas-member-row"
                                                        role="row"
                                                        key={String(member.id)}
                                                    >
                                                        <span className="canvas-member-row__member" role="cell">
                                                            <span
                                                                className={`canvas-member-row__avatar${onlineIds.has(String(member.userId)) ? ' is-online' : ''}`}
                                                            >
                                                                {member.avatarUrl ? (
                                                                    <img src={member.avatarUrl} alt="" />
                                                                ) : (
                                                                    (member.nickName || member.userName || '?').slice(
                                                                        0,
                                                                        1
                                                                    )
                                                                )}
                                                            </span>
                                                            <strong>
                                                                {member.nickName ||
                                                                    member.userName ||
                                                                    translate(
                                                                        'components.canvas.canvas.project.panel.ec5bda7f'
                                                                    )}
                                                            </strong>
                                                        </span>
                                                        <span role="cell" title={String(member.userId)}>
                                                            {String(member.userId)}
                                                        </span>
                                                        <span role="cell" title={member.userName || ''}>
                                                            {member.userName || '—'}
                                                        </span>
                                                        <span role="cell">{dateText(member.joinedTime)}</span>
                                                        <span role="cell">
                                                            {member.roleCode === 'OWNER' ? (
                                                                <Tag color="blue">
                                                                    {translate(
                                                                        'components.canvas.canvas.project.panel.c730ca24'
                                                                    )}
                                                                </Tag>
                                                            ) : owner ? (
                                                                <Select
                                                                    value={member.roleCode}
                                                                    disabled={Boolean(pendingMutation)}
                                                                    aria-label={translate(
                                                                        'components.canvas.canvas.project.panel.ecdaaa2e',
                                                                        {
                                                                            p0:
                                                                                (member.nickName ||
                                                                                    member.userName ||
                                                                                    translate(
                                                                                        'components.canvas.canvas.project.panel.cf6e27f8'
                                                                                    )) ??
                                                                                ''
                                                                        }
                                                                    )}
                                                                    options={[
                                                                        {
                                                                            label: translate(
                                                                                'components.canvas.canvas.project.panel.1e55c9e7'
                                                                            ),
                                                                            value: 'EDITOR'
                                                                        },
                                                                        {
                                                                            label: translate(
                                                                                'components.canvas.canvas.project.panel.dcb54c3f'
                                                                            ),
                                                                            value: 'VIEWER'
                                                                        }
                                                                    ]}
                                                                    onChange={(value) => void changeRole(member, value)}
                                                                />
                                                            ) : (
                                                                <Tag>
                                                                    {member.roleCode === 'EDITOR'
                                                                        ? translate(
                                                                              'components.canvas.canvas.project.panel.1e55c9e7'
                                                                          )
                                                                        : translate(
                                                                              'components.canvas.canvas.project.panel.dcb54c3f'
                                                                          )}
                                                                </Tag>
                                                            )}
                                                        </span>
                                                        <span role="cell">
                                                            {onlineIds.has(String(member.userId))
                                                                ? translate(
                                                                      'components.canvas.canvas.project.panel.4e911e85'
                                                                  )
                                                                : translate(
                                                                      'components.canvas.canvas.project.panel.fb902fd3'
                                                                  )}
                                                        </span>
                                                        <span role="cell">
                                                            {owner && member.roleCode !== 'OWNER' ? (
                                                                <Button
                                                                    type="text"
                                                                    danger
                                                                    icon={<DeleteOutlined />}
                                                                    onClick={() => removeMember(member)}
                                                                    aria-label={translate(
                                                                        'components.canvas.canvas.project.panel.7d4459d5',
                                                                        {
                                                                            p0:
                                                                                (member.nickName ||
                                                                                    member.userName ||
                                                                                    translate(
                                                                                        'components.canvas.canvas.project.panel.cf6e27f8'
                                                                                    )) ??
                                                                                ''
                                                                        }
                                                                    )}
                                                                />
                                                            ) : (
                                                                '—'
                                                            )}
                                                        </span>
                                                    </div>
                                                ))}
                                                {membersLoaded && !members.length ? (
                                                    <Empty
                                                        image={Empty.PRESENTED_IMAGE_SIMPLE}
                                                        description={translate(
                                                            'components.canvas.canvas.project.panel.4bed350f'
                                                        )}
                                                    />
                                                ) : null}
                                                {!membersLoaded && !loading ? (
                                                    <Empty
                                                        image={Empty.PRESENTED_IMAGE_SIMPLE}
                                                        description={translate(
                                                            'components.canvas.canvas.project.panel.563b57db'
                                                        )}
                                                    />
                                                ) : null}
                                            </div>
                                            {!owner ? (
                                                <Button
                                                    danger
                                                    className="canvas-project-panel__exit"
                                                    onClick={() => void exitProject()}
                                                >
                                                    {translate('components.canvas.canvas.project.panel.bcd2fb8d')}
                                                </Button>
                                            ) : null}
                                        </section>
                                    ) : null}

                                    {activeTab === 'node' ? (
                                        <section className="canvas-project-panel__section">
                                            <div className="canvas-project-panel__section-head">
                                                <h3>{translate('components.canvas.canvas.project.panel.73c0c2f2')}</h3>
                                                <span>
                                                    {activeNode?.data.title ||
                                                        translate('components.canvas.canvas.project.panel.04a9617d')}
                                                </span>
                                            </div>
                                            <div className="canvas-node-actions">
                                                <Button
                                                    disabled={
                                                        !runtime.canMutate || !activeNodeId || Boolean(pendingMutation)
                                                    }
                                                    loading={pendingMutation === 'node:copy'}
                                                    onClick={() => void copySelection()}
                                                >
                                                    {translate('components.canvas.canvas.project.panel.a97e6cf8')}
                                                </Button>
                                                <Button
                                                    disabled={
                                                        !runtime.canMutate ||
                                                        !runtime.undoAvailable ||
                                                        Boolean(pendingMutation)
                                                    }
                                                    loading={pendingMutation === 'node:undo'}
                                                    onClick={() => void undoCanvas()}
                                                >
                                                    {translate('components.canvas.canvas.project.panel.597f3add')}
                                                </Button>
                                            </div>
                                            <div className="canvas-project-panel__section-head">
                                                <h3>{translate('components.canvas.canvas.project.panel.3f16d20b')}</h3>
                                                <Button
                                                    size="small"
                                                    type="text"
                                                    icon={<ReloadOutlined />}
                                                    loading={draftLoading}
                                                    onClick={() => void loadDrafts()}
                                                >
                                                    {translate('components.canvas.canvas.project.panel.67a83e50')}
                                                </Button>
                                            </div>
                                            {runtime.role !== 'VIEWER' && activeNodeId ? (
                                                <Button
                                                    className="canvas-draft-save"
                                                    loading={draftLoading}
                                                    onClick={() => void saveCurrentDraft()}
                                                >
                                                    {translate('components.canvas.canvas.project.panel.a5d4a947')}
                                                </Button>
                                            ) : null}
                                            <div className="canvas-project-panel__list">
                                                {drafts.map((draft) => {
                                                    const payload =
                                                        draft.payload &&
                                                        typeof draft.payload === 'object' &&
                                                        !Array.isArray(draft.payload)
                                                            ? (draft.payload as Record<string, unknown>)
                                                            : {}
                                                    const title =
                                                        useStudioUiStore
                                                            .getState()
                                                            .nodes.find((node) => node.id === String(draft.objectId))
                                                            ?.data.title || String(draft.objectId)
                                                    return (
                                                        <div className="canvas-draft-row" key={String(draft.objectId)}>
                                                            <div className="canvas-draft-row__heading">
                                                                <strong>{title}</strong>
                                                                {draft.stale ? (
                                                                    <Tag color="orange">
                                                                        {translate(
                                                                            'components.canvas.canvas.project.panel.803c3679'
                                                                        )}
                                                                    </Tag>
                                                                ) : (
                                                                    <Tag>
                                                                        {translate(
                                                                            'components.canvas.canvas.project.panel.3f16d20b'
                                                                        )}
                                                                    </Tag>
                                                                )}
                                                            </div>
                                                            <pre>
                                                                {String(
                                                                    payload.prompt ||
                                                                        payload.documentContent ||
                                                                        translate(
                                                                            'components.canvas.canvas.project.panel.b83bc93a'
                                                                        )
                                                                )}
                                                            </pre>
                                                            <div className="canvas-draft-row__actions">
                                                                <Button
                                                                    size="small"
                                                                    disabled={runtime.role === 'VIEWER' || draftLoading}
                                                                    onClick={() => applyDraft(draft)}
                                                                >
                                                                    {draft.stale
                                                                        ? translate(
                                                                              'components.canvas.canvas.project.panel.79d02dcc'
                                                                          )
                                                                        : translate(
                                                                              'components.canvas.canvas.project.panel.9a870fcf'
                                                                          )}
                                                                </Button>
                                                                <Button
                                                                    size="small"
                                                                    danger
                                                                    disabled={draftLoading}
                                                                    onClick={() => void removeDraft(draft)}
                                                                >
                                                                    {translate(
                                                                        'components.canvas.canvas.project.panel.274c0925'
                                                                    )}
                                                                </Button>
                                                            </div>
                                                        </div>
                                                    )
                                                })}
                                                {!drafts.length ? (
                                                    <Empty
                                                        image={Empty.PRESENTED_IMAGE_SIMPLE}
                                                        description={translate(
                                                            'components.canvas.canvas.project.panel.a8ae1c92'
                                                        )}
                                                    />
                                                ) : null}
                                            </div>
                                            {activeNodeId ? (
                                                <>
                                                    <div className="canvas-project-panel__section-head">
                                                        <h3>
                                                            {translate(
                                                                'components.canvas.canvas.project.panel.948a3afb'
                                                            )}
                                                        </h3>
                                                        <span>
                                                            {translate(
                                                                'components.canvas.canvas.project.panel.e05bb665',
                                                                {p0: selectedResources.length ?? ''}
                                                            )}
                                                        </span>
                                                    </div>
                                                    <div className="canvas-project-panel__list">
                                                        {selectedResources.map((resource) => (
                                                            <div
                                                                className="canvas-setting-row"
                                                                key={String(resource.resourceId)}
                                                            >
                                                                <span className="canvas-project-panel__row-copy">
                                                                    <strong>
                                                                        {resource.fileName ||
                                                                            translate(
                                                                                'components.canvas.canvas.project.panel.10259c5e',
                                                                                {p0: resource.mediaType ?? ''}
                                                                            )}
                                                                    </strong>
                                                                    <small>
                                                                        {translate(
                                                                            'components.canvas.canvas.project.panel.bfb9a8a9',
                                                                            {p0: resource.resourceId ?? ''}
                                                                        )}
                                                                    </small>
                                                                </span>
                                                                {transferredIds.includes(
                                                                    String(resource.resourceId)
                                                                ) ? (
                                                                    <Tag color="green">
                                                                        {translate(
                                                                            'components.canvas.canvas.project.panel.a6d360f6'
                                                                        )}
                                                                    </Tag>
                                                                ) : (
                                                                    <Button
                                                                        size="small"
                                                                        disabled={
                                                                            runtime.role === 'VIEWER' ||
                                                                            resource.mediaType === 'AUDIO' ||
                                                                            resource.mediaType === 'DOCUMENT' ||
                                                                            Boolean(transferBusyId)
                                                                        }
                                                                        loading={
                                                                            transferBusyId ===
                                                                            String(resource.resourceId)
                                                                        }
                                                                        onClick={() =>
                                                                            void transfer(
                                                                                String(resource.resourceId),
                                                                                resource.fileName ||
                                                                                    activeNode?.data.title ||
                                                                                    translate(
                                                                                        'components.canvas.canvas.project.panel.4d14d58f'
                                                                                    )
                                                                            )
                                                                        }
                                                                    >
                                                                        {translate(
                                                                            'components.canvas.canvas.project.panel.3a187177'
                                                                        )}
                                                                    </Button>
                                                                )}
                                                            </div>
                                                        ))}
                                                        {!selectedResources.length ? (
                                                            <Empty
                                                                image={Empty.PRESENTED_IMAGE_SIMPLE}
                                                                description={translate(
                                                                    'components.canvas.canvas.project.panel.163cbd89'
                                                                )}
                                                            />
                                                        ) : null}
                                                    </div>
                                                </>
                                            ) : null}
                                        </section>
                                    ) : null}

                                    {activeTab === 'history' ? (
                                        <section className="canvas-project-panel__section">
                                            <div className="canvas-project-panel__section-head">
                                                <h3>
                                                    {activeNode
                                                        ? translate('components.canvas.canvas.project.panel.783e47da', {
                                                              p0: activeNode.data.title ?? ''
                                                          })
                                                        : translate('components.canvas.canvas.project.panel.d83cb92e')}
                                                </h3>
                                                {activeNodeId ? (
                                                    <Button
                                                        size="small"
                                                        type="text"
                                                        icon={<ReloadOutlined />}
                                                        loading={historyLoading}
                                                        onClick={() => void loadHistory(historyPage)}
                                                    >
                                                        {translate('components.canvas.canvas.project.panel.67a83e50')}
                                                    </Button>
                                                ) : null}
                                            </div>
                                            {!activeNodeId ? (
                                                <Empty
                                                    image={Empty.PRESENTED_IMAGE_SIMPLE}
                                                    description={translate(
                                                        'components.canvas.canvas.project.panel.eda9c25a'
                                                    )}
                                                />
                                            ) : (
                                                <Spin spinning={historyLoading}>
                                                    <div className="canvas-history-list">
                                                        {historyRows.map(({task, result}, index) => {
                                                            const mediaType = String(
                                                                result?.mediaType || task.mediaType || ''
                                                            ).toUpperCase()
                                                            const textContent =
                                                                result?.textContent == null
                                                                    ? ''
                                                                    : String(result.textContent)
                                                            const failed =
                                                                String(task.status).toUpperCase() === 'FAILED'
                                                            const currentText =
                                                                mediaType === 'TEXT' &&
                                                                String(activeNode?.data.canvasCurrentTaskId || '') ===
                                                                    String(result?.taskId || task.taskId || '') &&
                                                                activeNode?.data.documentContent === textContent
                                                            return (
                                                                <article
                                                                    className={`canvas-history-result${mediaType === 'TEXT' ? ' is-text' : ''}${failed ? ' is-error' : ''}`}
                                                                    key={`${String(task.operationId || task.taskId || 'task')}-${String(result?.resultId || index)}`}
                                                                >
                                                                    <div className="canvas-history-result__preview">
                                                                        {mediaType === 'TEXT' && textContent ? (
                                                                            <pre>{textContent}</pre>
                                                                        ) : result?.resultUrl ? (
                                                                            mediaType === 'VIDEO' ? (
                                                                                <video
                                                                                    src={result.resultUrl}
                                                                                    muted
                                                                                    playsInline
                                                                                    preload="metadata"
                                                                                />
                                                                            ) : mediaType === 'AUDIO' ? (
                                                                                <audio
                                                                                    src={result.resultUrl}
                                                                                    controls
                                                                                    preload="none"
                                                                                />
                                                                            ) : mediaType === 'FILE' ||
                                                                              mediaType === 'DOCUMENT' ? (
                                                                                <a
                                                                                    href={result.resultUrl}
                                                                                    download
                                                                                    rel="noreferrer"
                                                                                >
                                                                                    {translate(
                                                                                        'components.canvas.canvas.project.panel.24f5f320'
                                                                                    )}
                                                                                </a>
                                                                            ) : (
                                                                                <img
                                                                                    src={result.resultUrl}
                                                                                    alt={translate(
                                                                                        'components.canvas.canvas.project.panel.5ba3132c'
                                                                                    )}
                                                                                />
                                                                            )
                                                                        ) : (
                                                                            <span>
                                                                                {failed
                                                                                    ? task.userMessage ||
                                                                                      task.errorMessage ||
                                                                                      translate(
                                                                                          'components.canvas.canvas.project.panel.f133f05a'
                                                                                      )
                                                                                    : translate(
                                                                                          'components.canvas.canvas.project.panel.7d78df9a'
                                                                                      )}
                                                                            </span>
                                                                        )}
                                                                    </div>
                                                                    <div className="canvas-history-result__meta">
                                                                        <strong>
                                                                            {mediaType === 'TEXT'
                                                                                ? translate(
                                                                                      'components.canvas.canvas.project.panel.9dade8a8'
                                                                                  )
                                                                                : mediaType === 'VIDEO'
                                                                                  ? translate(
                                                                                        'components.canvas.canvas.project.panel.59098404'
                                                                                    )
                                                                                  : mediaType === 'AUDIO'
                                                                                    ? translate(
                                                                                          'components.canvas.canvas.project.panel.2a2c6021'
                                                                                      )
                                                                                    : mediaType === 'FILE' ||
                                                                                        mediaType === 'DOCUMENT'
                                                                                      ? translate(
                                                                                            'components.canvas.canvas.project.panel.98d02921'
                                                                                        )
                                                                                      : translate(
                                                                                            'components.canvas.canvas.project.panel.988900c0'
                                                                                        )}
                                                                        </strong>
                                                                        <small>
                                                                            {dateText(
                                                                                task.updateTime || task.createTime
                                                                            )}
                                                                        </small>
                                                                        {failed &&
                                                                        (task.userMessage || task.errorMessage) ? (
                                                                            <small className="is-error">
                                                                                {task.userMessage || task.errorMessage}
                                                                            </small>
                                                                        ) : null}
                                                                    </div>
                                                                    {mediaType === 'TEXT' && textContent ? (
                                                                        currentText ? (
                                                                            <Tag color="blue">
                                                                                {translate(
                                                                                    'components.canvas.canvas.project.panel.47106df5'
                                                                                )}
                                                                            </Tag>
                                                                        ) : (
                                                                            <Button
                                                                                size="small"
                                                                                disabled={
                                                                                    !runtime.canMutate ||
                                                                                    task.inputObjectVersion == null
                                                                                }
                                                                                onClick={() =>
                                                                                    void applyHistoryText(
                                                                                        String(
                                                                                            result?.taskId ||
                                                                                                task.taskId
                                                                                        ),
                                                                                        Number(task.inputObjectVersion),
                                                                                        textContent
                                                                                    )
                                                                                }
                                                                            >
                                                                                {translate(
                                                                                    'components.canvas.canvas.project.panel.4e26d244'
                                                                                )}
                                                                            </Button>
                                                                        )
                                                                    ) : result?.selected ? (
                                                                        <Tag color="blue">
                                                                            {translate(
                                                                                'components.canvas.canvas.project.panel.9af40f5a'
                                                                            )}
                                                                        </Tag>
                                                                    ) : result?.resultId &&
                                                                      (activeNode?.data.kind !== 'voice' ||
                                                                          mediaType === 'AUDIO') ? (
                                                                        <Button
                                                                            size="small"
                                                                            disabled={!runtime.canMutate}
                                                                            onClick={() =>
                                                                                void selectHistoryResult(
                                                                                    String(result.resultId)
                                                                                )
                                                                            }
                                                                        >
                                                                            {translate(
                                                                                'components.canvas.canvas.project.panel.2b584aa2'
                                                                            )}
                                                                        </Button>
                                                                    ) : failed ? (
                                                                        <Tag color="red">
                                                                            {translate(
                                                                                'components.canvas.canvas.project.panel.eb208cd0'
                                                                            )}
                                                                        </Tag>
                                                                    ) : null}
                                                                </article>
                                                            )
                                                        })}
                                                        {(history?.runtimeRuns || []).map((run) => (
                                                            <article
                                                                className={`canvas-history-result is-text${run.status === 'FAILED' ? ' is-error' : ''}`}
                                                                key={`run-${run.runId}`}
                                                            >
                                                                <div className="canvas-history-result__preview">
                                                                    {run.resultPreview?.textContent ? (
                                                                        <pre>{run.resultPreview.textContent}</pre>
                                                                    ) : (
                                                                        <span>
                                                                            {run.status === 'FAILED'
                                                                                ? translate(
                                                                                      'components.canvas.canvas.project.panel.c52e3dbf'
                                                                                  )
                                                                                : translate(
                                                                                      'components.canvas.canvas.project.panel.b1b6fa8d',
                                                                                      {p0: run.status ?? ''}
                                                                                  )}
                                                                        </span>
                                                                    )}
                                                                </div>
                                                                <div className="canvas-history-result__meta">
                                                                    <strong>
                                                                        {translate(
                                                                            'components.canvas.canvas.project.panel.8e7222c3',
                                                                            {p0: run.memberType ?? ''}
                                                                        )}
                                                                    </strong>
                                                                    <small>
                                                                        {dateText(run.updateTime || run.createTime)}
                                                                    </small>
                                                                    <small>
                                                                        {translate(
                                                                            'components.canvas.canvas.project.panel.ce3257a0',
                                                                            {p0: run.runId ?? ''}
                                                                        )}
                                                                    </small>
                                                                </div>
                                                                {run.status === 'SUCCEEDED' &&
                                                                String(run.mediaType).toUpperCase() === 'TEXT' ? (
                                                                    <Button
                                                                        size="small"
                                                                        disabled={!runtime.canEdit}
                                                                        onClick={() =>
                                                                            void runtime
                                                                                .adoptRun(
                                                                                    activeNodeId,
                                                                                    String(run.runId),
                                                                                    'APPEND'
                                                                                )
                                                                                .then(() =>
                                                                                    panelMessage.success(
                                                                                        translate(
                                                                                            'components.canvas.canvas.project.panel.27327438'
                                                                                        )
                                                                                    )
                                                                                )
                                                                                .catch((error) =>
                                                                                    panelMessage.error(
                                                                                        apiErrorMessage(
                                                                                            error,
                                                                                            translate(
                                                                                                'components.canvas.canvas.project.panel.89fbcd64'
                                                                                            )
                                                                                        )
                                                                                    )
                                                                                )
                                                                        }
                                                                    >
                                                                        {translate(
                                                                            'components.canvas.canvas.project.panel.6e429416'
                                                                        )}
                                                                    </Button>
                                                                ) : (
                                                                    <Tag>{run.status}</Tag>
                                                                )}
                                                            </article>
                                                        ))}
                                                        {!historyRows.length && !history?.runtimeRuns?.length ? (
                                                            <Empty
                                                                image={Empty.PRESENTED_IMAGE_SIMPLE}
                                                                description={translate(
                                                                    'components.canvas.canvas.project.panel.97703ac3'
                                                                )}
                                                            />
                                                        ) : null}
                                                    </div>
                                                    {(history?.total || 0) > 20 ? (
                                                        <Pagination
                                                            className="canvas-history-pagination"
                                                            current={historyPage}
                                                            pageSize={20}
                                                            total={history?.total || 0}
                                                            showSizeChanger={false}
                                                            disabled={historyLoading}
                                                            onChange={(page) => void loadHistory(page)}
                                                        />
                                                    ) : null}
                                                </Spin>
                                            )}
                                        </section>
                                    ) : null}

                                    {activeTab === 'limits' ? (
                                        <section className="canvas-project-panel__section">
                                            <h3>{translate('components.canvas.canvas.project.panel.b63db603')}</h3>
                                            <div className="canvas-project-panel__list">
                                                {(runtime.entitlements?.items || []).map((item) => (
                                                    <div className="canvas-setting-row" key={item.entitlementCode}>
                                                        <span className="canvas-project-panel__row-copy">
                                                            <strong>{item.name || item.entitlementCode}</strong>
                                                        </span>
                                                        <Tag color={item.enabled ? 'green' : 'default'}>
                                                            {item.enabled
                                                                ? translate(
                                                                      'components.canvas.canvas.project.panel.0021e8a5'
                                                                  )
                                                                : translate(
                                                                      'components.canvas.canvas.project.panel.169757c8'
                                                                  )}
                                                        </Tag>
                                                    </div>
                                                ))}
                                            </div>
                                            <h3>{translate('components.canvas.canvas.project.panel.ad41db63')}</h3>
                                            <div className="canvas-project-panel__list">
                                                {Object.entries(runtime.entitlements?.effectiveLimits || {}).map(
                                                    ([name, limit]) => {
                                                        const labelKey = CAPACITY_LABEL_KEYS[name]
                                                        return (
                                                            <div className="canvas-setting-row" key={name}>
                                                                <span className="canvas-project-panel__row-copy">
                                                                    <strong>
                                                                        {labelKey ? translate(labelKey) : name}
                                                                    </strong>
                                                                    <small>
                                                                        {translate(
                                                                            'components.canvas.canvas.project.panel.44b10398'
                                                                        )}
                                                                    </small>
                                                                </span>
                                                                <Tag>{limit}</Tag>
                                                            </div>
                                                        )
                                                    }
                                                )}
                                            </div>
                                            {!runtime.entitlements ? (
                                                <Empty
                                                    image={Empty.PRESENTED_IMAGE_SIMPLE}
                                                    description={translate(
                                                        'components.canvas.canvas.project.panel.53f3e00c'
                                                    )}
                                                />
                                            ) : null}
                                        </section>
                                    ) : null}

                                    {owner && activeTab === 'access' ? (
                                        <section className="canvas-project-panel__section">
                                            <h3>{translate('components.canvas.canvas.project.panel.4becf80a')}</h3>
                                            <div className="canvas-project-panel__form-row">
                                                <Select
                                                    value={inviteRole}
                                                    onChange={setInviteRole}
                                                    options={[
                                                        {
                                                            label: translate(
                                                                'components.canvas.canvas.project.panel.1e55c9e7'
                                                            ),
                                                            value: 'EDITOR'
                                                        },
                                                        {
                                                            label: translate(
                                                                'components.canvas.canvas.project.panel.dcb54c3f'
                                                            ),
                                                            value: 'VIEWER'
                                                        }
                                                    ]}
                                                />
                                                <NumberWithUnit
                                                    min={1}
                                                    max={365}
                                                    value={inviteDays}
                                                    unit={translate('components.canvas.canvas.project.panel.4ec10f0e')}
                                                    onChange={setInviteDays}
                                                />
                                                <NumberWithUnit
                                                    min={1}
                                                    max={1000}
                                                    value={inviteUses}
                                                    unit={translate('components.canvas.canvas.project.panel.9cf071e5')}
                                                    onChange={setInviteUses}
                                                />
                                                <Button
                                                    type="primary"
                                                    loading={pendingMutation === 'invite:create'}
                                                    disabled={Boolean(pendingMutation) || Boolean(uncertainInvite)}
                                                    onClick={() => void createInvite()}
                                                >
                                                    {translate('components.canvas.canvas.project.panel.3b6ba8b3')}
                                                </Button>
                                            </div>
                                            {uncertainInvite ? (
                                                <div className="canvas-project-panel__uncertain" role="alert">
                                                    {translate('components.canvas.canvas.project.panel.8a6918cf')}
                                                    <Button
                                                        size="small"
                                                        onClick={() => void reconcileUncertainInvite()}
                                                    >
                                                        {translate('components.canvas.canvas.project.panel.c06bf530')}
                                                    </Button>
                                                </div>
                                            ) : null}
                                            {newInviteToken ? (
                                                <Button
                                                    block
                                                    icon={<CopyOutlined />}
                                                    onClick={() =>
                                                        void copySecretLink(
                                                            'invite',
                                                            newInviteToken,
                                                            panelMessage,
                                                            translate
                                                        )
                                                    }
                                                >
                                                    {translate('components.canvas.canvas.project.panel.96911b83')}
                                                </Button>
                                            ) : null}
                                            <h3>{translate('components.canvas.canvas.project.panel.fa283c73')}</h3>
                                            <div className="canvas-project-panel__list">
                                                {applications
                                                    .filter((item) => item.status === 'PENDING')
                                                    .map((application) => (
                                                        <div className="canvas-access-row" key={String(application.id)}>
                                                            <span className="canvas-project-panel__row-copy">
                                                                <strong>
                                                                    {application.nickName ||
                                                                        application.userName ||
                                                                        translate(
                                                                            'components.canvas.canvas.project.panel.62d52b3b'
                                                                        )}
                                                                </strong>
                                                                <small>
                                                                    {application.applyMessage ||
                                                                        translate(
                                                                            'components.canvas.canvas.project.panel.49b8d303'
                                                                        )}
                                                                </small>
                                                            </span>
                                                            <Tag>
                                                                {application.requestedRole === 'EDITOR'
                                                                    ? translate(
                                                                          'components.canvas.canvas.project.panel.1e55c9e7'
                                                                      )
                                                                    : translate(
                                                                          'components.canvas.canvas.project.panel.dcb54c3f'
                                                                      )}
                                                            </Tag>
                                                            <Button
                                                                size="small"
                                                                type="primary"
                                                                icon={<CheckOutlined />}
                                                                loading={
                                                                    pendingMutation === `application:${application.id}`
                                                                }
                                                                disabled={Boolean(pendingMutation)}
                                                                onClick={() => void review(application, 'APPROVE')}
                                                            >
                                                                {translate(
                                                                    'components.canvas.canvas.project.panel.d8580ea7'
                                                                )}
                                                            </Button>
                                                            <Button
                                                                size="small"
                                                                icon={<CloseOutlined />}
                                                                disabled={Boolean(pendingMutation)}
                                                                onClick={() => void review(application, 'REJECT')}
                                                            >
                                                                {translate(
                                                                    'components.canvas.canvas.project.panel.0c57c18e'
                                                                )}
                                                            </Button>
                                                        </div>
                                                    ))}
                                                {!applications.some((item) => item.status === 'PENDING') ? (
                                                    <Empty
                                                        image={Empty.PRESENTED_IMAGE_SIMPLE}
                                                        description={translate(
                                                            'components.canvas.canvas.project.panel.c8153888'
                                                        )}
                                                    />
                                                ) : null}
                                            </div>
                                            <h3>{translate('components.canvas.canvas.project.panel.2307235a')}</h3>
                                            <div className="canvas-project-panel__list">
                                                {invites.map((invite) => (
                                                    <div className="canvas-access-row" key={String(invite.id)}>
                                                        <span className="canvas-project-panel__row-copy">
                                                            <strong>
                                                                {invite.roleCode === 'EDITOR'
                                                                    ? translate(
                                                                          'components.canvas.canvas.project.panel.2b1f2309'
                                                                      )
                                                                    : translate(
                                                                          'components.canvas.canvas.project.panel.52ec379b'
                                                                      )}
                                                            </strong>
                                                            <small>
                                                                {translate(
                                                                    'components.canvas.canvas.project.panel.1fa7fed0',
                                                                    {
                                                                        p0: dateText(invite.expireTime) ?? '',
                                                                        p1: invite.remainingUses ?? ''
                                                                    }
                                                                )}
                                                            </small>
                                                        </span>
                                                        {uncertainInvite?.newActiveIds.includes(String(invite.id)) ? (
                                                            <Tag color="warning">
                                                                {translate(
                                                                    'components.canvas.canvas.project.panel.6817075e'
                                                                )}
                                                            </Tag>
                                                        ) : null}
                                                        <Tag color={invite.status === 'ACTIVE' ? 'green' : 'default'}>
                                                            {translate(ACCESS_STATUS_LABEL_KEYS[invite.status])}
                                                        </Tag>
                                                        {invite.status === 'ACTIVE' ? (
                                                            <Button
                                                                size="small"
                                                                danger
                                                                loading={
                                                                    pendingMutation === `invite:revoke:${invite.id}`
                                                                }
                                                                disabled={Boolean(pendingMutation)}
                                                                onClick={() => void revokeInvite(String(invite.id))}
                                                            >
                                                                {translate(
                                                                    'components.canvas.canvas.project.panel.041da4d4'
                                                                )}
                                                            </Button>
                                                        ) : null}
                                                    </div>
                                                ))}
                                            </div>
                                        </section>
                                    ) : null}

                                    {owner && activeTab === 'shares' ? (
                                        <section className="canvas-project-panel__section">
                                            <h3>{translate('components.canvas.canvas.project.panel.02ce3faa')}</h3>
                                            <div className="canvas-project-panel__form-row">
                                                <NumberWithUnit
                                                    min={1}
                                                    max={365}
                                                    value={shareDays}
                                                    unit={translate('components.canvas.canvas.project.panel.4ec10f0e')}
                                                    onChange={setShareDays}
                                                />
                                                <Button
                                                    type="primary"
                                                    icon={<LinkOutlined />}
                                                    loading={pendingMutation === 'share:create'}
                                                    disabled={Boolean(pendingMutation) || Boolean(uncertainShare)}
                                                    onClick={() => void createShare()}
                                                >
                                                    {translate('components.canvas.canvas.project.panel.82d11e34')}
                                                </Button>
                                            </div>
                                            {uncertainShare ? (
                                                <div className="canvas-project-panel__uncertain" role="alert">
                                                    {translate('components.canvas.canvas.project.panel.90a2a1d2')}
                                                    <Button size="small" onClick={() => void reconcileUncertainShare()}>
                                                        {translate('components.canvas.canvas.project.panel.c06bf530')}
                                                    </Button>
                                                </div>
                                            ) : null}
                                            {newShareToken ? (
                                                <Button
                                                    block
                                                    icon={<CopyOutlined />}
                                                    onClick={() =>
                                                        void copySecretLink(
                                                            'share',
                                                            newShareToken,
                                                            panelMessage,
                                                            translate
                                                        )
                                                    }
                                                >
                                                    {translate('components.canvas.canvas.project.panel.5330b078')}
                                                </Button>
                                            ) : null}
                                            <h3>{translate('components.canvas.canvas.project.panel.9c7b1e51')}</h3>
                                            <div className="canvas-project-panel__list">
                                                {shares.map((share) => (
                                                    <div className="canvas-access-row" key={String(share.id)}>
                                                        <span className="canvas-project-panel__row-copy">
                                                            <strong>
                                                                {translate(
                                                                    'components.canvas.canvas.project.panel.9c54b4a5',
                                                                    {p0: share.snapshotRevision ?? ''}
                                                                )}
                                                            </strong>
                                                            <small>
                                                                {translate(
                                                                    'components.canvas.canvas.project.panel.fa62281c',
                                                                    {p0: dateText(share.expireTime) ?? ''}
                                                                )}
                                                            </small>
                                                        </span>
                                                        {uncertainShare?.newActiveIds.includes(String(share.id)) ? (
                                                            <Tag color="warning">
                                                                {translate(
                                                                    'components.canvas.canvas.project.panel.6817075e'
                                                                )}
                                                            </Tag>
                                                        ) : null}
                                                        <Tag color={share.status === 'ACTIVE' ? 'green' : 'default'}>
                                                            {translate(ACCESS_STATUS_LABEL_KEYS[share.status])}
                                                        </Tag>
                                                        {share.status === 'ACTIVE' ? (
                                                            <>
                                                                <Button
                                                                    size="small"
                                                                    loading={
                                                                        pendingMutation === `share:update:${share.id}`
                                                                    }
                                                                    disabled={Boolean(pendingMutation)}
                                                                    onClick={() => void updateShare(String(share.id))}
                                                                >
                                                                    {translate(
                                                                        'components.canvas.canvas.project.panel.df3dbd92'
                                                                    )}
                                                                </Button>
                                                                <Button
                                                                    size="small"
                                                                    danger
                                                                    loading={
                                                                        pendingMutation === `share:revoke:${share.id}`
                                                                    }
                                                                    disabled={Boolean(pendingMutation)}
                                                                    onClick={() => void revokeShare(String(share.id))}
                                                                >
                                                                    {translate(
                                                                        'components.canvas.canvas.project.panel.041da4d4'
                                                                    )}
                                                                </Button>
                                                            </>
                                                        ) : null}
                                                    </div>
                                                ))}
                                                {!shares.length ? (
                                                    <Empty
                                                        image={Empty.PRESENTED_IMAGE_SIMPLE}
                                                        description={translate(
                                                            'components.canvas.canvas.project.panel.85cf3efe'
                                                        )}
                                                    />
                                                ) : null}
                                            </div>
                                        </section>
                                    ) : null}

                                    {owner && activeTab === 'settings' ? (
                                        <section className="canvas-project-panel__section">
                                            <h3>{translate('components.canvas.canvas.project.panel.45608780')}</h3>
                                            <div className="canvas-setting-row">
                                                <span className="canvas-project-panel__row-copy">
                                                    <strong>
                                                        {translate('components.canvas.canvas.project.panel.fa50bdcf')}
                                                    </strong>
                                                    <small>
                                                        {translate('components.canvas.canvas.project.panel.84d06d84')}
                                                    </small>
                                                </span>
                                                <Switch
                                                    checked={Boolean(transferSetting?.value)}
                                                    loading={pendingMutation === 'setting:transfer'}
                                                    disabled={!transferSetting || Boolean(pendingMutation)}
                                                    onChange={(value) => void toggleTransfer(value)}
                                                />
                                            </div>
                                        </section>
                                    ) : null}
                                </Spin>
                            </div>
                        </div>
                    </div>
                </ConfigProvider>
            </dialog>
        </>
    )
}
