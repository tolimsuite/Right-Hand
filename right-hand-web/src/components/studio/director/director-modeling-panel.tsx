'use client'

import {useTranslation} from '@/locales'
import type {ComponentProps} from 'react'
import {useEffect, useMemo, useRef, useState} from 'react'
import {App} from 'antd'
import {ArrowRightOutlined, FolderOpenOutlined} from '@ant-design/icons'
import {PrevizProjectDialog} from '@/components/previz/previz-project-dialog'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {PrevizAuthoring, type PrevizAuthoringTools} from '@/components/previz/previz-editor'
import {PrevizModalProvider} from '@/components/previz/previz-modal-provider'
import {createPrevizWorkingCopyStore} from '@/utils/previz/gateway'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import type {PrevizProject} from '@/types/previz'
import '@/components/previz/previz-styles'
import '@/components/previz/previz-workspace-styles'

export function DirectorModelingTools({
    onImport,
    children,
    ...authoring
}: Omit<ComponentProps<typeof PrevizAuthoring>, 'initial' | 'onOpenProjects' | 'children'> & {
    onImport: (project: PrevizProject) => void
    children: (tools: PrevizAuthoringTools) => React.ReactNode
}) {
    const translate = useTranslation()
    const {message} = App.useApp()
    const {owner, session} = authoring
    const gateway = useMemo(() => createPrevizWorkingCopyStore(owner), [owner])
    const [projectsOpen, setProjectsOpen] = useState(false)
    const [opening, setOpening] = useState(false)
    const [workingCopies, setWorkingCopies] = useState<PrevizProject[]>([])
    const flight = useRef(false)
    const scopeKey = useStudioUiStore((state) => state.scopeKey)
    useEffect(() => {
        if (!projectsOpen) return
        let current = true
        void gateway
            .list()
            .then((items) => {
                if (current) setWorkingCopies(items)
            })
            .catch((error) => {
                if (current)
                    message.error(
                        error instanceof Error
                            ? error.message
                            : translate('components.studio.director.director.modeling.panel.4180fcb0')
                    )
            })
        return () => {
            current = false
        }
    }, [gateway, projectsOpen, message])
    const open = async (id: string) => {
        if (flight.current) return
        flight.current = true
        setOpening(true)
        const guard = () => {
            if (useStudioUiStore.getState().scopeKey !== scopeKey)
                throw new Error(translate('components.studio.director.director.modeling.panel.4fa64a9e'))
        }
        try {
            await session.flush()
            guard()
            const local = await gateway.get(id)
            guard()
            const project = local
            if (!project) throw new Error(translate('components.studio.director.director.modeling.panel.059314a3'))
            onImport(project)
            setProjectsOpen(false)
        } catch (error) {
            message.error(
                error instanceof Error
                    ? error.message
                    : translate('components.studio.director.director.modeling.panel.189a8690')
            )
        } finally {
            flight.current = false
            setOpening(false)
        }
    }
    const localProjects = workingCopies.filter((project) => !project.remoteWorkspaceId)
    return (
        <PrevizModalProvider>
            <PrevizAuthoring
                key={session.project.id}
                initial={session.project}
                {...authoring}
                onOpenProjects={() => setProjectsOpen(true)}
            >
                {children}
            </PrevizAuthoring>
            <PrevizProjectDialog
                title={translate('components.studio.director.director.modeling.panel.69a39a7d')}
                open={projectsOpen}
                onCancel={() => {
                    if (!opening) setProjectsOpen(false)
                }}
            >
                <div className="pv-project-import">
                    <p className="pv-project-import__note">
                        {translate('components.studio.director.director.modeling.panel.90f6ce06')}
                    </p>
                    {localProjects.length > 0 && (
                        <section
                            className="pv-local-projects"
                            aria-label={translate('components.studio.director.director.modeling.panel.4cc7979e')}
                        >
                            <h2>{translate('components.studio.director.director.modeling.panel.4cc7979e')}</h2>
                            <div className="pv-local-projects__list">
                                {localProjects.map((project) => (
                                    <StudioCanvasTooltip
                                        key={project.id}
                                        title={project.title}
                                        trigger={['hover', 'focus']}
                                    >
                                        <button type="button" disabled={opening} onClick={() => void open(project.id)}>
                                            <FolderOpenOutlined aria-hidden />
                                            <span className="pv-local-projects__title">{project.title}</span>
                                            <ArrowRightOutlined aria-hidden />
                                        </button>
                                    </StudioCanvasTooltip>
                                ))}
                            </div>
                        </section>
                    )}
                </div>
            </PrevizProjectDialog>
        </PrevizModalProvider>
    )
}
