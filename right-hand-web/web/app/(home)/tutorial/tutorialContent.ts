export type TutorialStepId =
  | 'before-start'
  | 'choose-mode'
  | 'first-generation'
  | 'canvas-assets'
  | 'save-export'

export interface TutorialFaqLink {
  categoryId: string
  categoryLabel: string
  questionId?: string
}

export interface TutorialStep {
  id: TutorialStepId
  navLabel: string
  title: string
  goal: string
  image: {
    src: string
    alt: string
  }
  action: string
  notes: string[]
  faq: TutorialFaqLink
}

export const TUTORIAL_STEPS: readonly TutorialStep[] = [
  {
    id: 'before-start',
    navLabel: '开始之前',
    title: '开始之前：登录并认识首页',
    goal: '完成登录，确认已经进入右手 AI 的首页工作台。',
    image: {
      src: '/tutorial/step-1-home.png',
      alt: '右手 AI 首页：左侧导航、创作输入框和四个创作入口'
    },
    action: '先看左侧导航：案例广场、我的作品、资产库；再确认右上角头像已经登录。',
    notes: [
      '未登录时点击任何创作入口都会先跳转登录，登录后会回到首页。',
      '首页中间是创作输入框，下面是制作大片、制作连续剧、无限画布和新手教程四个入口。'
    ],
    faq: { categoryId: 'quick-start', categoryLabel: '快速开始', questionId: 'qs-1' }
  },
  {
    id: 'choose-mode',
    navLabel: '选择创作方式',
    title: '选择创作方式：剧本成片还是自由画布',
    goal: '根据手上的内容，选择「剧本成片」或「自由画布」。',
    image: {
      src: '/tutorial/step-2-modes.png',
      alt: '首页标题右侧的剧本成片与自由画布切换，以及四个创作入口卡片'
    },
    action: '在首页标题右侧切换「剧本成片 / 自由画布」，再点击对应的创作卡片。',
    notes: [
      '剧本成片适合已有故事或剧本，会按项目配置、剧本、素材、分镜、视频、音画、成品的流程推进。',
      '自由画布适合边生成边编排，用节点和连线自由组合图片、视频、文本与音频。'
    ],
    faq: { categoryId: 'quick-start', categoryLabel: '快速开始', questionId: 'qs-3' }
  },
  {
    id: 'first-generation',
    navLabel: '第一次生成',
    title: '第一次生成：提示词、模型与提交',
    goal: '输入一条清晰的提示词，选好模型并提交第一次生成。',
    image: {
      src: '/tutorial/step-3-generation.png',
      alt: '画布节点下方的提示词输入框、DeepSeek 模型选择和提交按钮'
    },
    action: '在输入框写清主体、动作、场景和风格，打开模型下拉选择模型，再点击发送按钮。',
    notes: [
      '描述越具体，结果越可控；可以先用短句跑通，再逐步补充镜头、光线和风格细节。',
      '生成前确认模型与积分/免费状态，提交后可在节点或生成记录里查看任务进度。'
    ],
    faq: { categoryId: 'models-params', categoryLabel: '模型与参数', questionId: 'mp-1' }
  },
  {
    id: 'canvas-assets',
    navLabel: '看懂画布与素材',
    title: '看懂画布与素材：节点、连线、参考图',
    goal: '认识画布节点、连线、参考图和素材库，知道素材怎样参与生成。',
    image: {
      src: '/tutorial/step-4-canvas.png',
      alt: '自由画布中的文本节点、节点加号连线入口、提示词面板和底部工具栏'
    },
    action: '点击顶部「添加节点」，选择图片、视频或文本；拖动节点边缘的 + 可以建立连线。',
    notes: [
      '节点是生成单元，连线把上游结果作为下游参考；选中节点后可在右侧调整参数。',
      '顶部「素材库」可查看项目历史素材、上传素材和截取帧；首次使用需阅读并同意资料库使用声明。'
    ],
    faq: { categoryId: 'canvas-assets', categoryLabel: '画布与素材', questionId: 'ca-1' }
  },
  {
    id: 'save-export',
    navLabel: '保存、导出与回退',
    title: '保存、导出与回退：把结果带走',
    goal: '知道画布会自动保存，并能导出结果、撤销误操作。',
    image: {
      src: '/tutorial/step-5-publish.png',
      alt: '画布顶部的撤销重做按钮，以及发布与分享面板中的在案例广场发布和分享链接'
    },
    action: '画布修改会自动保存；需要交付时打开右上角「发布与分享」，图片或视频节点也可以单独下载。',
    notes: [
      '剧本和项目配置页面有单独的保存按钮，离开前留意页面上的保存提示。',
      '撤销/重做只影响当前画布操作，已生成的文件仍可在对应节点内下载。'
    ],
    faq: { categoryId: 'export-publish', categoryLabel: '导出与发布', questionId: 'ep-1' }
  }
] as const

export const TUTORIAL_TOTAL_STEPS = TUTORIAL_STEPS.length
export const TUTORIAL_STORAGE_KEY = 'rh.tutorial.progress.v1'

export interface TutorialProgress {
  step: number
  completed: boolean
  updatedAt: string
}

type TutorialProgressMap = Record<string, TutorialProgress>

export function tutorialScopeKey(userId?: string | number | null): string {
  const environment = typeof window === 'undefined' ? 'ssr' : window.location.host
  return `${environment}|${userId == null || userId === '' ? 'guest' : String(userId)}`
}

export function readTutorialProgress(scope: string): TutorialProgress | null {
  if (typeof window === 'undefined') return null
  try {
    const raw = window.localStorage.getItem(TUTORIAL_STORAGE_KEY)
    if (!raw) return null
    const parsed = JSON.parse(raw) as TutorialProgressMap
    const entry = parsed?.[scope]
    if (!entry || !Number.isFinite(entry.step)) return null
    return {
      step: Math.min(Math.max(Math.trunc(entry.step), 1), TUTORIAL_TOTAL_STEPS),
      completed: entry.completed === true,
      updatedAt: typeof entry.updatedAt === 'string' ? entry.updatedAt : ''
    }
  } catch {
    return null
  }
}

export function writeTutorialProgress(scope: string, step: number, completed: boolean): TutorialProgress | null {
  if (typeof window === 'undefined') return null
  const entry: TutorialProgress = {
    step: Math.min(Math.max(Math.trunc(step), 1), TUTORIAL_TOTAL_STEPS),
    completed,
    updatedAt: new Date().toISOString()
  }
  try {
    const raw = window.localStorage.getItem(TUTORIAL_STORAGE_KEY)
    const parsed = raw ? (JSON.parse(raw) as TutorialProgressMap) : {}
    const next: TutorialProgressMap = { ...(parsed && typeof parsed === 'object' ? parsed : {}), [scope]: entry }
    window.localStorage.setItem(TUTORIAL_STORAGE_KEY, JSON.stringify(next))
    return entry
  } catch {
    return null
  }
}

export function tutorialProgressLabel(progress: TutorialProgress | null): string {
  if (!progress) return `0/${TUTORIAL_TOTAL_STEPS} 步`
  if (progress.completed) return '已完成 · 重新查看'
  return `继续上次：第 ${progress.step} 步`
}
