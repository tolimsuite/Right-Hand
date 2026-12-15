'use client'

import { useMemo, useState } from 'react'
import { Button, Collapse, Input, Modal, message } from 'antd'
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
import { STUDIO_NODE_META, STUDIO_SKILLS } from '@/utils/studio/catalog'
import { useStudioCommands } from '@/hooks/studio/use-commands'
import { useUiStore as useStudioUiStore } from "@/stores/canvas/ui"
import type { Skill as StudioSkill } from "@/types"
import { NodeIcon as StudioNodeIcon } from "@/components/canvas/node/node-icon"
import { CanvasTooltip as StudioCanvasTooltip } from "@/components/canvas/chrome/canvas-tooltip"
import { StatusBadge as StudioStatusBadge } from "@/components/canvas/node/status-badge"
import { PANE_ADD_MENU as STUDIO_PANE_ADD_MENU } from "@/utils/studio/pane-menu"
import { StudioTaskList } from './studio-task-list'
import { usePanelPresence as useStudioPanelPresence, useExitingPanelRef as useStudioExitingPanelRef } from "@/hooks/studio/use-panel-presence"

export function StudioLeftPanel({ readOnly = false }: { readOnly?: boolean }) {
  const collapsed = useStudioUiStore((state) => state.leftCollapsed)
  const setCollapsed = useStudioUiStore((state) => state.setLeftCollapsed)
  const { rendered, exiting } = useStudioPanelPresence(!collapsed)

  return rendered
    ? <StudioFreeLeftPanel readOnly={readOnly} exiting={exiting} onCollapse={() => setCollapsed(true)} />
    : null
}

function StudioFreeLeftPanel({ onCollapse, exiting, readOnly }: { onCollapse: () => void; exiting: boolean; readOnly: boolean }) {
  const panelRef = useStudioExitingPanelRef(exiting)
  return (
    <aside
      ref={panelRef}
      className={`studio-left-panel${exiting ? ' is-exiting' : ''}`}
      data-guide="planning"
      aria-hidden={exiting}
      inert={exiting || readOnly}
      aria-label="画布工具"
    >
      <div className="studio-left-panel__content">
        <div className="studio-panel-scroll studio-start-panel">
          <AddNodePanel onCollapse={onCollapse} exiting={exiting} />
          <Collapse
            ghost
            size="small"
            className="studio-left-collapse"
            items={[
              { key: 'tasks', label: <span><ClockCircleOutlined /> 任务</span>, children: <StudioTaskList limit={14} /> },
              { key: 'skills', label: <span><ThunderboltOutlined /> Skill</span>, children: <SkillPanel /> },
              { key: 'nodes', label: <span><ApartmentOutlined /> 节点</span>, children: <NodeListPanel /> }
            ]}
          />
        </div>
      </div>
    </aside>
  )
}

function AddNodePanel({ onCollapse, exiting }: { onCollapse: () => void; exiting: boolean }) {
  const addUserNode = useStudioUiStore((state) => state.addUserNode)

  return (
    <section className="studio-panel-section studio-start-grid">
      <header className="studio-start-grid__heading">
        <h3>添加节点</h3>
        <StudioCanvasTooltip title="收起画布工具">
          <Button size="small" type="text" icon={<DoubleLeftOutlined />} aria-label="收起画布工具" aria-expanded={!exiting} onClick={onCollapse} />
        </StudioCanvasTooltip>
      </header>
      <div>
        {STUDIO_PANE_ADD_MENU.map(({ kind, label }) => (
          <button key={kind} type="button" onClick={() => addUserNode(kind)}>
            <StudioNodeIcon kind={kind} /><span>{label}</span>
          </button>
        ))}
      </div>
    </section>
  )
}

function SkillPanel() {
  const [query, setQuery] = useState('')
  const [saveOpen, setSaveOpen] = useState(false)
  const [name, setName] = useState('我的镜头生产 Skill')
  const personalSkills = useStudioUiStore((state) => state.personalSkills)
  const savePersonalSkill = useStudioUiStore((state) => state.savePersonalSkill)
  const deletePersonalSkill = useStudioUiStore((state) => state.deletePersonalSkill)
  const { runSkill } = useStudioCommands()
  const items = [...STUDIO_SKILLS, ...personalSkills].filter((item) =>
    `${item.name}${item.description}`.toLowerCase().includes(query.trim().toLowerCase())
  )

  return (
    <div className="studio-embedded-panel">
      <Input allowClear prefix={<SearchOutlined />} placeholder="搜索 Skill" value={query} onChange={(event) => setQuery(event.target.value)} />
      <div className="studio-library-actions">
        <Button icon={<SaveOutlined />} onClick={() => setSaveOpen(true)}>保存个人 Skill</Button>
        <Button icon={<AppstoreOutlined />} onClick={() => message.info('Skill 广场使用 Mock 数据，复制后会形成独立副本')}>浏览广场</Button>
      </div>
      <div className="studio-library-list">
        {items.map((skill) => (
          <SkillCard key={skill.id} skill={skill} onRun={() => runSkill(skill)} onDelete={skill.source === 'personal' ? () => deletePersonalSkill(skill.id) : undefined} />
        ))}
      </div>
      <Modal
        open={saveOpen}
        title="保存为个人 Skill"
        okText="保存"
        cancelText="取消"
        className="create-flow-modal"
        onCancel={() => setSaveOpen(false)}
        onOk={() => { savePersonalSkill(name, '基于当前成功管线保存的个人执行配方'); setSaveOpen(false); message.success('已保存到我的 Skill') }}
      >
        <Input value={name} onChange={(event) => setName(event.target.value)} />
      </Modal>
    </div>
  )
}

function SkillCard({ skill, onRun, onDelete }: { skill: StudioSkill; onRun: () => void; onDelete?: () => void }) {
  const share = async () => {
    const link = `${window.location.origin}/create/studio?skill=${encodeURIComponent(skill.id)}`
    await navigator.clipboard?.writeText(link)
    message.success('分享链接已复制；接收方复制后得到独立副本')
  }
  return (
    <article className="studio-library-card">
      <header><strong>{skill.name}</strong><span>{skill.source === 'preset' ? '预置' : '我的'}</span></header>
      <p>{skill.description}</p>
      <div>
        <Button size="small" type="primary" onClick={onRun}>本地编排</Button>
        <Button size="small" icon={<ShareAltOutlined />} onClick={() => void share()}>分享</Button>
        {onDelete ? <Button size="small" danger icon={<DeleteOutlined />} onClick={onDelete} /> : null}
      </div>
    </article>
  )
}

function NodeListPanel() {
  const [query, setQuery] = useState('')
  const nodes = useStudioUiStore((state) => state.nodes)
  const selectNodes = useStudioUiStore((state) => state.selectNodes)
  const activeNodeId = useStudioUiStore((state) => state.activeNodeId)
  const filtered = useMemo(() => nodes.filter((node) =>
    `${node.data.title}${STUDIO_NODE_META[node.data.kind].label}`.toLowerCase().includes(query.trim().toLowerCase())
  ), [nodes, query])
  const visible = filtered.slice(0, 250)

  return (
    <div className="studio-embedded-panel">
      <Input allowClear prefix={<SearchOutlined />} placeholder={`搜索 ${nodes.length} 个节点`} value={query} onChange={(event) => setQuery(event.target.value)} />
      <div className="studio-node-list">
        {visible.map((node) => (
          <button key={node.id} type="button" className={node.id === activeNodeId ? 'is-active' : ''} onClick={() => selectNodes([node.id])}>
            <span className="studio-node-list__icon">
              <StudioNodeIcon kind={node.data.kind} />
            </span>
            <span><strong>{node.data.title}</strong><small>{STUDIO_NODE_META[node.data.kind].label}</small></span>
            <StudioStatusBadge status={node.data.status} />
          </button>
        ))}
        {!filtered.length ? <div className="studio-panel-empty">没有匹配节点</div> : null}
        {filtered.length > visible.length ? <div className="studio-panel-empty">已显示前 {visible.length} 项，请搜索定位其余节点</div> : null}
      </div>
    </div>
  )
}
