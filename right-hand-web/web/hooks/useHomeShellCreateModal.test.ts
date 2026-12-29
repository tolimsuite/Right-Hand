import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { GlobalSettingData } from '~/types'

const mocks = vi.hoisted(() => {
  const globalSetting = {
    title: '',
    genre: '',
    style: '',
    description: '',
    aspectRatio: '16:9',
    scriptType: 'plot',
    modelStrategy: 'economy',
    creationMode: 'pro',
    selectedStyle: null,
    myStyles: []
  } as GlobalSettingData
  return {
    globalSetting,
    creationState: {
      formData: { globalSetting },
      setCurrentStepIndex: vi.fn(),
      setWorkTitle: vi.fn(),
      updateFormData: vi.fn(),
      setCurrentProjectContext: vi.fn(),
      setCurrentProjectType: vi.fn(),
      setSeriesFlowEnteredStoryScript: vi.fn()
    },
    beginOverlay: vi.fn(),
    endOverlay: vi.fn(),
    createProject: vi.fn(),
    scriptSave: vi.fn(),
    splitPreview: vi.fn(),
    splitConfirm: vi.fn(),
    stepAdvance: vi.fn(),
    storeScreenplayRequest: vi.fn(),
    message: {
      success: vi.fn(),
      warning: vi.fn(),
      error: vi.fn()
    }
  }
})

vi.mock('antd', () => ({ message: mocks.message }))
vi.mock('next/navigation', () => ({ useRouter: vi.fn() }))
vi.mock('~/stores/creation', () => ({
  useCreationStore: { getState: () => mocks.creationState }
}))
vi.mock('~/composables/useEnterCreateFlowOverlay', () => ({
  beginEnterCreateFlowOverlay: mocks.beginOverlay,
  endEnterCreateFlowOverlay: mocks.endOverlay
}))
vi.mock('~/utils/studio/studioFlowProjectCreate', () => {
  class StudioFlowProjectValidationError extends Error {}
  return {
    StudioFlowProjectValidationError,
    createStudioFlowProject: mocks.createProject
  }
})
vi.mock('~/utils/businessApi', () => ({
  creationStepAdvance: mocks.stepAdvance,
  userScriptSave: mocks.scriptSave,
  userScriptSplitConfirm: mocks.splitConfirm,
  userScriptSplitPreview: mocks.splitPreview
}))
vi.mock('~/utils/homeComposerScreenplay', () => ({
  storeHomeScreenplayRequest: mocks.storeScreenplayRequest
}))

import { StudioFlowProjectValidationError } from '~/utils/studio/studioFlowProjectCreate'
import { runCreateConfirm, useHomeShellCreateModalStore } from './useHomeShellCreateModal'

function makeRouter() {
  return {
    push: vi.fn(),
    prefetch: vi.fn()
  }
}

function setConfirmState(overrides?: Partial<{ projectType: 'movie' | 'series'; title: string }>) {
  useHomeShellCreateModalStore.setState({
    showCreateFirstStepModal: true,
    createConfirmLoading: false,
    syncProjectTypeFromParent: false,
    hideProjectType: true,
    postCreateDestination: 'steps',
    creationTitleDraft: overrides?.title ?? '新建项目',
    creationProjectTypeDraft: overrides?.projectType ?? 'movie',
    creationGlobalSettingDraft: { ...mocks.globalSetting }
  })
}

describe('首页新建项目确认流程', () => {
  beforeEach(() => {
    vi.useRealTimers()
    vi.clearAllMocks()
    setConfirmState()
  })

  it('创建电影成功后立即跳转，不等待计时器', async () => {
    vi.useFakeTimers()
    mocks.createProject.mockResolvedValue({ projectId: 42, message: '操作成功' })
    const router = makeRouter()

    const task = runCreateConfirm(router)
    expect(useHomeShellCreateModalStore.getState().createConfirmLoading).toBe(true)
    await Promise.resolve()
    await task

    expect(mocks.createProject).toHaveBeenCalledWith({
      title: '新建项目',
      projectType: 'movie',
      globalSetting: expect.objectContaining({ aspectRatio: '16:9' })
    })
    expect(router.prefetch.mock.calls.map(([href]) => href)).toEqual([
      '/create',
      '/create/story-script'
    ])
    expect(mocks.beginOverlay).toHaveBeenCalledWith({
      origin: 'home-create',
      projectType: 'movie'
    })
    expect(router.push).toHaveBeenCalledWith('/create?projectId=42&id=42&stepInitAdvance=1')
    expect(mocks.message.success).toHaveBeenCalledWith('项目已创建，正在进入创作流程')
    expect(useHomeShellCreateModalStore.getState()).toMatchObject({
      createConfirmLoading: false,
      showCreateFirstStepModal: false
    })
    vi.useRealTimers()
  })

  it('创建剧集成功后直接进入脚本上传页并预热剧集路由', async () => {
    setConfirmState({ projectType: 'series', title: '我的连续剧' })
    mocks.createProject.mockResolvedValue({ projectId: 9, message: '操作成功' })
    const router = makeRouter()

    await runCreateConfirm(router)

    expect(router.prefetch.mock.calls.map(([href]) => href)).toEqual([
      '/create/series-script-upload',
      '/create/series-episode-list'
    ])
    expect(router.push).toHaveBeenCalledWith(
      '/create/series-script-upload?projectId=9&id=9'
    )
    expect(mocks.beginOverlay).toHaveBeenCalledWith({
      origin: 'home-create',
      projectType: 'series'
    })
    expect(useHomeShellCreateModalStore.getState().createConfirmLoading).toBe(false)
  })

  it('重复点击只发起一次创建请求', async () => {
    let resolveCreate!: (value: { projectId: number; message: string }) => void
    mocks.createProject.mockReturnValue(
      new Promise((resolve) => {
        resolveCreate = resolve
      })
    )
    const router = makeRouter()

    const first = runCreateConfirm(router)
    const second = runCreateConfirm(router)
    await second

    expect(mocks.createProject).toHaveBeenCalledTimes(1)
    resolveCreate({ projectId: 5, message: '操作成功' })
    await first
    expect(router.push).toHaveBeenCalledTimes(1)
    expect(useHomeShellCreateModalStore.getState().createConfirmLoading).toBe(false)
  })

  it('创建成功后的意外异常也会复位 loading 并提示前往我的作品', async () => {
    mocks.createProject.mockResolvedValue({ projectId: 33, message: '操作成功' })
    mocks.creationState.setCurrentStepIndex.mockImplementationOnce(() => {
      throw new Error('unexpected state failure')
    })
    const router = makeRouter()

    await runCreateConfirm(router)

    expect(router.push).not.toHaveBeenCalled()
    expect(mocks.endOverlay).toHaveBeenCalled()
    expect(mocks.message.error).toHaveBeenCalledWith(
      '项目已创建，但进入创作流程失败，请前往「我的作品」查看项目并重试'
    )
    expect(useHomeShellCreateModalStore.getState()).toMatchObject({
      createConfirmLoading: false,
      showCreateFirstStepModal: false
    })
  })

  it('创建失败时复位 loading、保留弹窗并允许重试', async () => {
    mocks.createProject.mockRejectedValueOnce({ msg: '服务暂不可用' })
    const router = makeRouter()

    await runCreateConfirm(router)

    expect(mocks.message.error).toHaveBeenCalledWith('服务暂不可用')
    expect(router.push).not.toHaveBeenCalled()
    expect(mocks.beginOverlay).not.toHaveBeenCalled()
    expect(useHomeShellCreateModalStore.getState()).toMatchObject({
      createConfirmLoading: false,
      showCreateFirstStepModal: true
    })

    mocks.createProject.mockResolvedValueOnce({ projectId: 18, message: '操作成功' })
    await runCreateConfirm(router)
    expect(router.push).toHaveBeenCalledWith('/create?projectId=18&id=18&stepInitAdvance=1')
    expect(useHomeShellCreateModalStore.getState().createConfirmLoading).toBe(false)
  })

  it('校验失败时提示警告并复位 loading', async () => {
    mocks.createProject.mockRejectedValue(new StudioFlowProjectValidationError('请选择视频风格'))
    const router = makeRouter()

    await runCreateConfirm(router)

    expect(mocks.message.warning).toHaveBeenCalledWith('请选择视频风格')
    expect(router.push).not.toHaveBeenCalled()
    expect(useHomeShellCreateModalStore.getState().createConfirmLoading).toBe(false)
  })

  it('导航同步抛错时结束遮罩并复位 loading', async () => {
    mocks.createProject.mockResolvedValue({ projectId: 31, message: '操作成功' })
    const router = makeRouter()
    router.push.mockImplementationOnce(() => {
      throw new Error('navigation failed')
    })

    await runCreateConfirm(router)

    expect(mocks.beginOverlay).toHaveBeenCalled()
    expect(mocks.endOverlay).toHaveBeenCalled()
    expect(mocks.message.error).toHaveBeenCalledWith(
      '项目已创建，但进入创作流程失败，请前往「我的作品」查看项目并重试'
    )
    expect(useHomeShellCreateModalStore.getState()).toMatchObject({
      createConfirmLoading: false,
      showCreateFirstStepModal: false
    })
  })

  it('创作输入交接按类型落到对应创作页并完成分集跳转', async () => {
    setConfirmState({ projectType: 'movie' })
    mocks.createProject.mockResolvedValueOnce({ projectId: 21, message: '操作成功' })
    const router = makeRouter()
    await runCreateConfirm(router, { input: { kind: 'request', text: '一个简短想法' } })
    expect(mocks.storeScreenplayRequest).toHaveBeenCalledWith(21, '一个简短想法')
    expect(router.push).toHaveBeenCalledWith(
      '/create/story-script?projectId=21&id=21&stepInitAdvance=1'
    )

    setConfirmState({ projectType: 'series' })
    mocks.createProject.mockResolvedValueOnce({ projectId: 22, message: '操作成功' })
    mocks.splitPreview.mockRejectedValueOnce(new Error('split failed'))
    await runCreateConfirm(router, { input: { kind: 'series-script', text: '第一集\n第二集' } })
    expect(router.push).toHaveBeenLastCalledWith(
      '/create/series-script-upload?projectId=22&id=22'
    )
    expect(mocks.message.error).toHaveBeenCalledWith(
      '剧本导入失败。项目已创建，可在项目内继续。'
    )

    setConfirmState({ projectType: 'series' })
    mocks.createProject.mockResolvedValueOnce({ projectId: 23, message: '操作成功' })
    mocks.splitPreview.mockResolvedValueOnce({
      totalEpisodes: 2,
      items: [{}, {}],
      firstEpisodeNo: 1
    })
    mocks.splitConfirm.mockResolvedValueOnce({
      totalEpisodes: 2,
      episodes: [{ episodeId: 88 }]
    })
    mocks.stepAdvance.mockResolvedValueOnce(undefined)
    await runCreateConfirm(router, { input: { kind: 'series-script', text: '第一集\n第二集' } })
    expect(mocks.creationState.setSeriesFlowEnteredStoryScript).toHaveBeenCalledWith(true)
    expect(router.push).toHaveBeenLastCalledWith(
      '/create/series-episode-list?projectId=23&id=23&episodeId=88'
    )
  })
})
