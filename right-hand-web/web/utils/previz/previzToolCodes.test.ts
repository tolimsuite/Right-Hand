import { describe, expect, it } from 'vitest'
import type { AssistantRunStep, AssistantSessionSnapshot } from '@/types/assistant-api'
import {
  isPrevizBuildToolCode,
  isPrevizMutationToolCode,
  isPrevizPreviewToolCode,
  isPrevizSceneEditToolCode,
  previzBuildToolCodes
} from './automaticBuildAdoption'
import { previzRunFeedback } from './runFeedback'

const step = (toolCode: string, status = 'RUNNING'): AssistantRunStep => ({
  stepId: '1', planRevision: 1, attemptNo: 1, toolCode, status, effects: [], outputArtifactRefs: []
})
const snapshot = (toolCode: string, status = 'RUNNING'): AssistantSessionSnapshot => ({
  sessionId: 'session-1',
  activeRun: { runId: 'run-1', status: 'RUNNING' },
  steps: [step(toolCode, status)],
  activities: [],
  tasks: [],
  conversationArtifacts: []
} as unknown as AssistantSessionSnapshot)

describe('previz tool codes', () => {
  it('uses current right-hand.* build tool codes', () => {
    expect(previzBuildToolCodes).toEqual(['right-hand.previz.build', 'right-hand.previz.build-scoped'])
    for (const suffix of ['previz.build', 'previz.build-scoped']) {
      expect(isPrevizBuildToolCode(`right-hand.${suffix}`)).toBe(true)
    }
    expect(isPrevizBuildToolCode('right-hand.previz.scene-edit')).toBe(false)
    expect(isPrevizBuildToolCode(undefined)).toBe(false)
  })

  it('recognizes current scene edits, mutations and previews', () => {
    expect(isPrevizSceneEditToolCode('right-hand.previz.scene-edit')).toBe(true)
    expect(isPrevizMutationToolCode('right-hand.previz.scene-edit')).toBe(true)
    for (const code of ['right-hand.previz.build', 'right-hand.previz.build-scoped']) {
      expect(isPrevizMutationToolCode(code)).toBe(true)
    }
    expect(isPrevizSceneEditToolCode('right-hand.previz.build')).toBe(false)
    expect(isPrevizMutationToolCode('right-hand.previz.preview')).toBe(false)
    expect(isPrevizPreviewToolCode('right-hand.previz.preview')).toBe(true)
    expect(isPrevizPreviewToolCode('right-hand.previz.build')).toBe(false)
  })

  it('reports run feedback for current previz steps', () => {
    expect(previzRunFeedback(snapshot('right-hand.previz.build'))).toEqual({ busy: true, label: '正在构建三维场景…' })
    expect(previzRunFeedback(snapshot('right-hand.previz.source-read'))).toEqual({ busy: true, label: '正在编排场景与模型…' })
    expect(previzRunFeedback(snapshot('right-hand.previz.render-preview'))).toEqual({ busy: true, label: '正在生成场景预览…' })
  })
})
