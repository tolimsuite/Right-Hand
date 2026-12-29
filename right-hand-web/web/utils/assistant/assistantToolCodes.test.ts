import { describe, expect, it } from 'vitest'
import type { AssistantActivity, AssistantRunStep, AssistantSessionSnapshot } from '~/types/assistant-api'
import { assistantToolLabel, isSkillDraftProposalToolCode } from './assistantToolCodes'
import { assistantConversationReconciliationLabel, assistantConversationStepTitle } from './assistantConversationPresentation'
import { assistantConversationSegments } from './assistantConversationSegments'

const step = (toolCode: string, status = 'SUCCEEDED', stepId = '1'): AssistantRunStep => ({
  stepId, planRevision: 1, attemptNo: 1, toolCode, status, effects: [], outputArtifactRefs: []
})

function snapshotWith(steps: AssistantRunStep[], activities: AssistantActivity[] = []): AssistantSessionSnapshot {
  return {
    sessionId: 'session-1',
    activeRun: { runId: 'run-1', status: 'RUNNING' },
    steps,
    activities,
    tasks: [],
    conversationArtifacts: []
  } as unknown as AssistantSessionSnapshot
}

describe('assistant tool labels', () => {
  it('resolves exact RightHand and canvas labels without prototype lookup', () => {
    const labels = { 'right-hand.model.query': '可用模型', 'right-hand.previz.build': '三维构建' }
    expect(assistantToolLabel(labels, 'right-hand.model.query')).toBe('可用模型')
    expect(assistantToolLabel(labels, 'right-hand.agent.resolve-version')).toBeUndefined()
    expect(assistantToolLabel(labels, 'constructor')).toBeUndefined()
    expect(assistantToolLabel(labels, undefined)).toBeUndefined()
  })

  it('recognizes current skill draft proposal codes including v2', () => {
    expect(isSkillDraftProposalToolCode('right-hand.skill.propose-draft')).toBe(true)
    expect(isSkillDraftProposalToolCode('right-hand.skill.propose-draft-v2')).toBe(true)
    expect(isSkillDraftProposalToolCode('right-hand.skill.read-resource')).toBe(false)
    expect(isSkillDraftProposalToolCode(undefined)).toBe(false)
  })

  it('labels reconciling RightHand operations and leaves unknown tools generic', () => {
    const expected: Record<string, string> = {
      'model.query': '可用模型',
      'skill.resolve-version': '创作方法版本',
      'skill.read-resource': '创作方法文件',
      'agent.read-resource': '助手指引文件',
      'previz.preview': '三维预览',
      'previz.render-preview': '三维预览',
      'previz.build': '三维构建',
      'previz.build-scoped': '三维构建'
    }
    for (const [suffix, subject] of Object.entries(expected)) {
      expect(assistantConversationReconciliationLabel(step(`right-hand.${suffix}`, 'RECONCILING')))
        .toBe(`正在核实${subject}状态`)
    }
    expect(assistantConversationReconciliationLabel(step('right-hand.agent.resolve-version', 'RECONCILING')))
      .toBe('正在核实任务状态')
  })

  it('titles current RightHand read and previz steps', () => {
    expect(assistantConversationStepTitle(step('right-hand.skill.read-resource'), [])).toBe('已读取创作方法')
    expect(assistantConversationStepTitle(step('right-hand.agent.read-resource'), [])).toBe('已读取助手指引')
    expect(assistantConversationStepTitle(step('right-hand.model.query'), [])).toBe('已读取可用模型')

    const previzCases: Array<[string, string]> = [
      ['previz.source-inspect', '查询工程目录'],
      ['previz.source-read', '读取工程源码'],
      ['previz.source-write', '保存工程源码'],
      ['previz.source-edit', '精确修改工程源码'],
      ['previz.source-read-page', '分页读取工程源码'],
      ['previz.source-list', '列出工程目录'],
      ['previz.source-glob', '查找工程文件'],
      ['previz.source-grep', '搜索工程源码'],
      ['previz.progress-list', '整理搭建进度'],
      ['previz.preview', '预览三维场景'],
      ['previz.render-preview', '生成并保存场景预览'],
      ['previz.build', '构建三维场景']
    ]
    for (const [suffix, label] of previzCases) {
      expect(assistantConversationStepTitle(step(`right-hand.${suffix}`), [])).toContain(label)
    }
  })

  it('renders conversation segments for current RightHand lookup tools', () => {
    const current = assistantConversationSegments(snapshotWith([step('right-hand.model.query-target')]), [])
    expect(current).toHaveLength(1)
    expect(current[0].label).toContain('模型能力查询')
  })

  it('uses execution summaries for completed RightHand read-resource steps', () => {
    const activity = (toolCode: string): AssistantActivity => ({
      activityId: 'a1', runId: 'run-1', outerStepId: '1', activityKind: 'COMPLETED', stepKind: 'TOOL',
      safeSummary: 'fallback', status: 'SUCCEEDED', executionStatus: 'SUCCEEDED', executionSummary: '已读取创作方法内容', toolCode
    })
    for (const code of ['right-hand.skill.read-resource', 'right-hand.agent.read-resource']) {
      const segments = assistantConversationSegments(snapshotWith([step(code, 'SUCCEEDED')], [activity(code)]), [])
      expect(segments).toHaveLength(1)
      expect(segments[0].label).toBe('已读取创作方法内容')
    }
    const other = assistantConversationSegments(snapshotWith([step('right-hand.model.query', 'SUCCEEDED')], [activity('right-hand.model.query')]), [])
    expect(other[0].label).not.toBe('已读取创作方法内容')
  })
})
