'use client'

import {useTranslation} from '@/locales'
import {useMemo, useState} from 'react'
import {Button, Collapse, Input, message, Modal} from 'antd'
import {
    ApartmentOutlined,
    AppstoreOutlined,
    ClockCircleOutlined,
    DeleteOutlined,
    DoubleLeftOutlined,
    SaveOutlined,
    SearchOutlined,
    ShareAltOutlined,
    ThunderboltOutlined
} from '@ant-design/icons'
import {STUDIO_NODE_META, STUDIO_SKILLS} from '@/utils/studio/catalog'
import {useStudioCommands} from '@/hooks/studio/use-commands'
import {useUiStore as useStudioUiStore} from '@/stores/canvas/ui'
import type {Skill as StudioSkill} from '@/types'
import {NodeIcon as StudioNodeIcon} from '@/components/canvas/node/node-icon'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'
import {StatusBadge as StudioStatusBadge} from '@/components/canvas/node/status-badge'
import {PANE_ADD_MENU as STUDIO_PANE_ADD_MENU} from '@/utils/studio/pane-menu'
import {StudioTaskList} from './studio-task-list'
import {
    useExitingPanelRef as useStudioExitingPanelRef,
    usePanelPresence as useStudioPanelPresence
} from '@/hooks/studio/use-panel-presence'

export function StudioLeftPanel({readOnly = false}: {readOnly?: boolean}) {
    const collapsed = useStudioUiStore((state) => state.leftCollapsed)
    const setCollapsed = useStudioUiStore((state) => state.setLeftCollapsed)
    const {rendered, exiting} = useStudioPanelPresence(!collapsed)

    return rendered ? (
        <StudioFreeLeftPanel readOnly={readOnly} exiting={exiting} onCollapse={() => setCollapsed(true)} />
    ) : null
}

function StudioFreeLeftPanel({
    onCollapse,
    exiting,
    readOnly
}: {
    onCollapse: () => void
    exiting: boolean
    readOnly: boolean
}) {
    const translate = useTranslation()
    const panelRef = useStudioExitingPanelRef(exiting)
    return (
        <aside
            ref={panelRef}
            className={`studio-left-panel${exiting ? ' is-exiting' : ''}`}
            data-guide="planning"
            aria-hidden={exiting}
            inert={exiting || readOnly}
            aria-label={translate('components.studio.shell.studio.left.panel.e71c4d73')}
        >
            <div className="studio-left-panel__content">
                <div className="studio-panel-scroll studio-start-panel">
                    <AddNodePanel onCollapse={onCollapse} exiting={exiting} />
                    <Collapse
                        ghost
                        size="small"
                        className="studio-left-collapse"
                        items={[
                            {
                                key: 'tasks',
                                label: (
                                    <span>
                                        <ClockCircleOutlined />{' '}
                                        {translate('components.studio.shell.studio.left.panel.f8ab5f1c')}
                                    </span>
                                ),
                                children: <StudioTaskList limit={14} />
                            },
                            {
                                key: 'skills',
                                label: (
                                    <span>
                                        <ThunderboltOutlined /> {translate('components.shared.bddaf3a9')}
                                    </span>
                                ),
                                children: <SkillPanel />
                            },
                            {
                                key: 'nodes',
                                label: (
                                    <span>
                                        <ApartmentOutlined />{' '}
                                        {translate('components.studio.shell.studio.left.panel.89061bf1')}
                                    </span>
                                ),
                                children: <NodeListPanel />
                            }
                        ]}
                    />
                </div>
            </div>
        </aside>
    )
}

function AddNodePanel({onCollapse, exiting}: {onCollapse: () => void; exiting: boolean}) {
    const translate = useTranslation()
    const addUserNode = useStudioUiStore((state) => state.addUserNode)

    return (
        <section className="studio-panel-section studio-start-grid">
            <header className="studio-start-grid__heading">
                <h3>{translate('components.studio.shell.studio.left.panel.2548f3c2')}</h3>
                <StudioCanvasTooltip title={translate('components.studio.shell.studio.left.panel.cf774c86')}>
                    <Button
                        size="small"
                        type="text"
                        icon={<DoubleLeftOutlined />}
                        aria-label={translate('components.studio.shell.studio.left.panel.cf774c86')}
                        aria-expanded={!exiting}
                        onClick={onCollapse}
                    />
                </StudioCanvasTooltip>
            </header>
            <div>
                {STUDIO_PANE_ADD_MENU.map(({kind, label}) => (
                    <button key={kind} type="button" onClick={() => addUserNode(kind)}>
                        <StudioNodeIcon kind={kind} />
                        <span>{label}</span>
                    </button>
                ))}
            </div>
        </section>
    )
}

function SkillPanel() {
    const translate = useTranslation()
    const [query, setQuery] = useState('')
    const [saveOpen, setSaveOpen] = useState(false)
    const [name, setName] = useState(translate('components.studio.shell.studio.left.panel.f2de0a8e'))
    const personalSkills = useStudioUiStore((state) => state.personalSkills)
    const savePersonalSkill = useStudioUiStore((state) => state.savePersonalSkill)
    const deletePersonalSkill = useStudioUiStore((state) => state.deletePersonalSkill)
    const {runSkill} = useStudioCommands()
    const items = [...STUDIO_SKILLS, ...personalSkills].filter((item) =>
        `${item.name}${item.description}`.toLowerCase().includes(query.trim().toLowerCase())
    )

    return (
        <div className="studio-embedded-panel">
            <Input
                allowClear
                prefix={<SearchOutlined />}
                placeholder={translate('components.studio.shell.studio.left.panel.bf9023e9')}
                value={query}
                onChange={(event) => setQuery(event.target.value)}
            />
            <div className="studio-library-actions">
                <Button icon={<SaveOutlined />} onClick={() => setSaveOpen(true)}>
                    {translate('components.studio.shell.studio.left.panel.a44966fe')}
                </Button>
                <Button
                    icon={<AppstoreOutlined />}
                    onClick={() => message.info(translate('components.studio.shell.studio.left.panel.1f1a3bb7'))}
                >
                    {translate('components.studio.shell.studio.left.panel.3be369f1')}
                </Button>
            </div>
            <div className="studio-library-list">
                {items.map((skill) => (
                    <SkillCard
                        key={skill.id}
                        skill={skill}
                        onRun={() => runSkill(skill)}
                        onDelete={skill.source === 'personal' ? () => deletePersonalSkill(skill.id) : undefined}
                    />
                ))}
            </div>
            <Modal
                open={saveOpen}
                title={translate('components.studio.shell.studio.left.panel.584c70fa')}
                okText={translate('components.studio.shell.studio.left.panel.5b4f366c')}
                cancelText={translate('components.studio.shell.studio.left.panel.000894d0')}
                className="create-flow-modal"
                onCancel={() => setSaveOpen(false)}
                onOk={() => {
                    savePersonalSkill(name, translate('components.studio.shell.studio.left.panel.8a5fc436'))
                    setSaveOpen(false)
                    message.success(translate('components.studio.shell.studio.left.panel.23f10d7b'))
                }}
            >
                <Input value={name} onChange={(event) => setName(event.target.value)} />
            </Modal>
        </div>
    )
}

function SkillCard({skill, onRun, onDelete}: {skill: StudioSkill; onRun: () => void; onDelete?: () => void}) {
    const translate = useTranslation()
    const share = async () => {
        const link = `${window.location.origin}/create/studio?skill=${encodeURIComponent(skill.id)}`
        await navigator.clipboard?.writeText(link)
        message.success(translate('components.studio.shell.studio.left.panel.7d59236d'))
    }
    return (
        <article className="studio-library-card">
            <header>
                <strong>{skill.name}</strong>
                <span>
                    {skill.source === 'preset'
                        ? translate('components.studio.shell.studio.left.panel.b84f7965')
                        : translate('components.studio.shell.studio.left.panel.2808c7b1')}
                </span>
            </header>
            <p>{skill.description}</p>
            <div>
                <Button size="small" type="primary" onClick={onRun}>
                    {translate('components.studio.shell.studio.left.panel.00924080')}
                </Button>
                <Button size="small" icon={<ShareAltOutlined />} onClick={() => void share()}>
                    {translate('components.studio.shell.studio.left.panel.826db4f6')}
                </Button>
                {onDelete ? <Button size="small" danger icon={<DeleteOutlined />} onClick={onDelete} /> : null}
            </div>
        </article>
    )
}

function NodeListPanel() {
    const translate = useTranslation()
    const [query, setQuery] = useState('')
    const nodes = useStudioUiStore((state) => state.nodes)
    const selectNodes = useStudioUiStore((state) => state.selectNodes)
    const activeNodeId = useStudioUiStore((state) => state.activeNodeId)
    const filtered = useMemo(
        () =>
            nodes.filter((node) =>
                `${node.data.title}${STUDIO_NODE_META[node.data.kind].label}`
                    .toLowerCase()
                    .includes(query.trim().toLowerCase())
            ),
        [nodes, query]
    )
    const visible = filtered.slice(0, 250)

    return (
        <div className="studio-embedded-panel">
            <Input
                allowClear
                prefix={<SearchOutlined />}
                placeholder={translate('components.studio.shell.studio.left.panel.67adf5fe', {p0: nodes.length ?? ''})}
                value={query}
                onChange={(event) => setQuery(event.target.value)}
            />
            <div className="studio-node-list">
                {visible.map((node) => (
                    <button
                        key={node.id}
                        type="button"
                        className={node.id === activeNodeId ? 'is-active' : ''}
                        onClick={() => selectNodes([node.id])}
                    >
                        <span className="studio-node-list__icon">
                            <StudioNodeIcon kind={node.data.kind} />
                        </span>
                        <span>
                            <strong>{node.data.title}</strong>
                            <small>{STUDIO_NODE_META[node.data.kind].label}</small>
                        </span>
                        <StudioStatusBadge status={node.data.status} />
                    </button>
                ))}
                {!filtered.length ? (
                    <div className="studio-panel-empty">
                        {translate('components.studio.shell.studio.left.panel.e11f75e8')}
                    </div>
                ) : null}
                {filtered.length > visible.length ? (
                    <div className="studio-panel-empty">
                        {translate('components.studio.shell.studio.left.panel.08994cec', {p0: visible.length ?? ''})}
                    </div>
                ) : null}
            </div>
        </div>
    )
}
