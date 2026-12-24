'use client'

import { Suspense, useEffect, useMemo, useState } from 'react'
import {
  ArrowRightOutlined,
  BookOutlined,
  CheckCircleOutlined,
  QuestionCircleOutlined,
  ReloadOutlined,
  SearchOutlined
} from '@ant-design/icons'
import Link from 'next/link'
import { useSearchParams } from 'next/navigation'
import './faq-page.css'

type FaqCategoryId = 'quick-start' | 'models-params' | 'canvas-assets' | 'generation-errors' | 'export-publish'
type FaqLoadStatus = 'loading' | 'ready' | 'error'

interface FaqItem {
  id: string
  title: string
  body: string[]
}

interface FaqCategory {
  id: FaqCategoryId
  name: string
  description: string
  items: FaqItem[]
}

const FAQ_CATEGORIES: readonly FaqCategory[] = [
  {
    id: 'quick-start',
    name: '快速开始',
    description: '登录、选择创作方式、创建第一个作品',
    items: [
      {
        id: 'qs-1',
        title: '如何开始第一个作品？',
        body: [
          '登录后进入首页。在中央输入框描述你的想法，或直接点击「制作大片」「制作连续剧」「无限画布」卡片。',
          '制作大片和制作连续剧会先打开创建项目弹窗，填写项目名称和配置后进入对应创作流程；无限画布会直接打开一张空白画布。'
        ]
      },
      {
        id: 'qs-2',
        title: '制作大片和制作连续剧有什么区别？',
        body: [
          '制作大片按单个项目推进，适合电影、短片和单条成片。',
          '制作连续剧按多集剧本和剧集管理，创建后会进入剧集脚本上传或分集流程，适合角色和世界观需要贯穿多集的内容。'
        ]
      },
      {
        id: 'qs-3',
        title: '剧本成片和自由画布怎么选？',
        body: [
          '剧本成片适合已经有故事、剧本或分镜思路的内容，按项目配置、剧本创作、素材准备、分镜设计、视频生成、音画同步、成品预览的流程推进。',
          '自由画布适合边生成边编排：用添加节点自由组合图片、视频、文本、音频，再通过连线控制素材流向。'
        ]
      },
      {
        id: 'qs-4',
        title: '没有剧本，能直接开始吗？',
        body: [
          '可以。你可以在首页输入框直接描述创作想法，也可以在剧本创作步骤里输入文本、导入已有剧本，或让助手协助整理。',
          '如果只是先试一个画面，使用自由画布或直接添加一个图片/视频节点会更快。'
        ]
      },
      {
        id: 'qs-5',
        title: '在哪里查看我的作品和最近画布？',
        body: [
          '左侧导航的「我的作品」可以查看全部项目；首页的「最近画布」会列出最近编辑过的画布。',
          '点击作品卡片即可继续编辑；未发布的作品会显示对应状态，发布后的作品可以在案例广场查看。'
        ]
      }
    ]
  },
  {
    id: 'models-params',
    name: '模型与参数',
    description: '模型选择、积分报价、比例与风格',
    items: [
      {
        id: 'mp-1',
        title: '如何选择生成模型？',
        body: [
          '在首页创作输入框或画布节点底部找到模型名称和下拉箭头，打开后选择当前可用的模型。',
          '不同模型支持的能力、参数和积分报价不同；选择后会在下一次提交时生效。'
        ]
      },
      {
        id: 'mp-2',
        title: '模型后面的「免费」和积分是什么意思？',
        body: [
          '这是本次生成的计费状态。显示「免费」时不会扣除积分；显示积分时，提交前会给出本次任务的报价。',
          '实际扣费以提交前显示的报价和任务记录为准，生成前请先确认模型和参数。'
        ]
      },
      {
        id: 'mp-3',
        title: '视频比例、时长和分辨率在哪里设置？',
        body: [
          '新建项目时可以在弹窗里选择视频比例；生成节点或模型参数面板中可以调整当前模型支持的时长、分辨率等参数。',
          '不同模型开放的参数不同，下拉里没有的选项表示当前模型不支持。'
        ]
      },
      {
        id: 'mp-4',
        title: '为什么有些参数是灰色的？',
        body: [
          '常见原因是当前模型或创作模式不支持该参数，切换到支持的模型后会恢复可选。',
          '如果项目已经生成角色、场景、道具或分镜脚本，画面风格可能被锁定，此时只能查看当前风格，不能直接更换。'
        ]
      },
      {
        id: 'mp-5',
        title: '如何选择或更换画面风格？',
        body: [
          '新建项目弹窗右侧是「我的风格库」，默认会选中精选风格的第一项。点击其他风格卡片即可切换。',
          '项目一旦生成角色、场景或分镜内容，风格会被锁定；需要更换时请先确认当前项目是否允许调整配置。'
        ]
      },
      {
        id: 'mp-6',
        title: '可以保存自己的风格吗？',
        body: [
          '可以在风格库里点击「添加风格」，创建后新风格会出现在「我的风格库」中，后续新建项目时可以复用。',
          '风格创建完成后会默认选中；如果项目已经锁定风格，新建的风格仍会保留在风格库中。'
        ]
      }
    ]
  },
  {
    id: 'canvas-assets',
    name: '画布与素材',
    description: '节点、连线、参考图与素材库',
    items: [
      {
        id: 'ca-1',
        title: '画布里的节点和连线分别是什么？',
        body: [
          '节点是画布里的生成单元，可以承载图片、视频、文本、音频或 3D 预演内容。',
          '连线表示素材流向：把上游节点的结果连接到下游节点，下游生成时会把它作为参考或输入。'
        ]
      },
      {
        id: 'ca-2',
        title: '如何添加图片、视频或文本节点？',
        body: [
          '点击画布顶部的「添加节点」，在菜单里选择图片、视频、文本、3D预演、音频或备注。',
          '也可以从画布空状态里的快捷入口开始，例如「文字生视频」「图片换背景」「首帧生成视频」。'
        ]
      },
      {
        id: 'ca-3',
        title: '素材库能做什么？',
        body: [
          '顶部「素材库」用于为画布节点选择项目历史素材、上传素材和截取帧，不会自动公开或发布你的内容。',
          '首次使用需要阅读并同意资料库使用声明；请确认你对上传的图片、音频、视频和人物形象拥有合法使用权。'
        ]
      },
      {
        id: 'ca-4',
        title: '参考图怎么参与生成？',
        body: [
          '把图片节点连接到下游生成节点，图片就会作为下游任务的参考输入；也可以在生成面板的附件入口上传参考图。',
          '不同模型对参考图数量和用途的支持不同，选择模型后可以查看当前可用的输入项。'
        ]
      },
      {
        id: 'ca-5',
        title: '画布太乱，怎么缩放或整理？',
        body: [
          '画布左下角有缩放控制，可以放大、缩小或恢复 100%；顶部工具栏还提供「适应全部内容」和「整理画布」。',
          '节点较多时可以先框选或分组，再使用整理功能重新排布。'
        ]
      },
      {
        id: 'ca-6',
        title: '删除节点会怎样？',
        body: [
          '删除节点会同时移除与它关联的连线，请先确认没有其他节点依赖它的输出。',
          '误删后可以使用顶部的「撤销」恢复节点结构；删除前建议先下载需要保留的结果。'
        ]
      }
    ]
  },
  {
    id: 'generation-errors',
    name: '生成失败',
    description: '失败原因、排队、刷新与任务记录',
    items: [
      {
        id: 'ge-1',
        title: '生成失败怎么办？',
        body: [
          '先查看节点或任务记录里的错误提示，确认是提示词、素材、参数还是模型服务问题。',
          '按提示修改后重试；如果同一任务连续失败，可以换一个模型或缩短提示词后再试。'
        ]
      },
      {
        id: 'ge-2',
        title: '提示词为什么会被拒绝？',
        body: [
          '提示词或参考素材可能触发了内容安全校验。请删除可能涉及违规、侵权或敏感内容的描述后重新提交。',
          '如果只是描述不够清楚，也可能导致生成结果不符合预期，可以补充主体、场景、动作和风格。'
        ]
      },
      {
        id: 'ge-3',
        title: '生成任务一直排队或很久没有完成怎么办？',
        body: [
          '高峰期或模型服务繁忙时任务会排队，页面会持续显示任务状态。可以先继续编辑其他节点，稍后再回来查看。',
          '不要反复刷新或重复提交同一个任务，以免产生多条重复生成。'
        ]
      },
      {
        id: 'ge-4',
        title: '刷新页面会丢失生成中的任务吗？',
        body: [
          '画布修改会自动保存；已经提交的生成任务会在服务端继续处理。重新打开项目后，可以在对应节点或任务记录中查看进度。',
          '如果任务长时间没有状态变化，请保留当前项目并记录任务信息后再排查。'
        ]
      },
      {
        id: 'ge-5',
        title: '在哪里查看失败原因和任务记录？',
        body: [
          '生成失败的信息会显示在对应节点上，也可以打开节点详情或生成记录查看任务状态和错误说明。',
          '如果错误信息不明确，请先截图保留任务状态，再尝试重新生成。'
        ]
      }
    ]
  },
  {
    id: 'export-publish',
    name: '导出与发布',
    description: '保存、下载、发布与回退',
    items: [
      {
        id: 'ep-1',
        title: '作品会自动保存吗？',
        body: [
          '画布上的操作会自动保存，顶部会显示当前项目状态；剧本和项目配置页面有单独的保存按钮，修改后请留意页面提示。',
          '关闭页面前建议确认最近的保存状态，避免丢失尚未提交的编辑。'
        ]
      },
      {
        id: 'ep-2',
        title: '如何导出视频或图片？',
        body: [
          '图片或视频节点右上角提供下载操作，可以单独下载生成结果。',
          '剧本成片的完整视频在「交付」或「导出/发布」里导出；自由画布可以下载节点结果，或通过「发布与分享」生成分享链接。'
        ]
      },
      {
        id: 'ep-3',
        title: '如何把作品发布到案例广场？',
        body: [
          '打开画布右上角的「发布与分享」，选择「在案例广场发布」，按面板提示填写发布信息即可。',
          '发布前请确认作品内容和素材使用权；发布后的作品会出现在案例广场。'
        ]
      },
      {
        id: 'ep-4',
        title: '如何分享画布链接？',
        body: [
          '在「发布与分享」中选择「分享链接」，复制生成的链接发给其他创作者。',
          '拥有链接的人可以查看并复制你的画布；请只分享给信任的人。'
        ]
      },
      {
        id: 'ep-5',
        title: '如何撤销或重做画布操作？',
        body: [
          '画布顶部工具栏有撤销和重做按钮，也可以使用快捷键 Ctrl/⌘ Z 撤销、Ctrl/⌘ Shift Z 重做。',
          '撤销只影响当前画布操作，已经生成并保存到节点的文件不受影响。'
        ]
      },
      {
        id: 'ep-6',
        title: '如何删除作品？',
        body: [
          '在画布左上角的作品菜单里选择「删除作品」，或在「我的作品」里对目标项目执行删除。',
          '删除前请确认作品已经导出或不再需要；删除操作不可恢复。'
        ]
      }
    ]
  }
] as const

const ALL_ITEMS = FAQ_CATEGORIES.flatMap((category) =>
  category.items.map((item) => ({ ...item, categoryId: category.id, categoryName: category.name }))
)

function FaqLoading() {
  return (
    <div className="home-new-sub-page faq-page">
      <div className="faq-page__inner">
        <div className="faq-state" role="status" aria-live="polite">正在加载常见问题…</div>
      </div>
    </div>
  )
}

function FaqPageContent() {
  const searchParams = useSearchParams()
  const [status, setStatus] = useState<FaqLoadStatus>('loading')
  const [keyword, setKeyword] = useState('')
  const [activeCategory, setActiveCategory] = useState<FaqCategoryId>('quick-start')
  const [activeQuestionId, setActiveQuestionId] = useState('qs-1')

  useEffect(() => {
    let cancelled = false
    const timer = window.setTimeout(() => {
      if (!cancelled) setStatus(FAQ_CATEGORIES.length ? 'ready' : 'error')
    }, 80)
    return () => {
      cancelled = true
      window.clearTimeout(timer)
    }
  }, [])

  useEffect(() => {
    if (status !== 'ready') return
    const category = searchParams.get('category') as FaqCategoryId | null
    const questionId = searchParams.get('q')
    const targetCategory = FAQ_CATEGORIES.find((item) => item.id === category)
    if (targetCategory) {
      setActiveCategory(targetCategory.id)
      const targetQuestion = questionId
        ? targetCategory.items.find((item) => item.id === questionId)
        : targetCategory.items[0]
      setActiveQuestionId(targetQuestion?.id || targetCategory.items[0]?.id || '')
    } else if (questionId) {
      const targetQuestion = ALL_ITEMS.find((item) => item.id === questionId)
      if (targetQuestion) {
        setActiveCategory(targetQuestion.categoryId as FaqCategoryId)
        setActiveQuestionId(targetQuestion.id)
      }
    }
  }, [searchParams, status])

  const filteredItems = useMemo(() => {
    const needle = keyword.trim().toLocaleLowerCase('zh-CN')
    if (!needle) return []
    return ALL_ITEMS.filter((item) => {
      const haystack = [item.title, item.body.join(' '), item.categoryName].join(' ').toLocaleLowerCase('zh-CN')
      return haystack.includes(needle)
    })
  }, [keyword])

  const searchActive = keyword.trim().length > 0
  const visibleItems = searchActive
    ? filteredItems
    : FAQ_CATEGORIES.find((item) => item.id === activeCategory)?.items || []

  useEffect(() => {
    if (!searchActive) return
    if (!filteredItems.length) {
      setActiveQuestionId('')
      return
    }
    if (!filteredItems.some((item) => item.id === activeQuestionId)) {
      setActiveQuestionId(filteredItems[0].id)
    }
  }, [searchActive, filteredItems, activeQuestionId])

  const activeItem = ALL_ITEMS.find((item) => item.id === activeQuestionId)
  const activeCategoryMeta = FAQ_CATEGORIES.find((item) => item.id === activeCategory)
  const activeCategoryItems = searchActive
    ? visibleItems
    : activeCategoryMeta?.items || []

  function selectCategory(id: FaqCategoryId) {
    const category = FAQ_CATEGORIES.find((item) => item.id === id)
    setKeyword('')
    setActiveCategory(id)
    setActiveQuestionId(category?.items[0]?.id || '')
  }

  return (
    <div className="home-new-sub-page faq-page">
      <div className="faq-page__inner">
        <header className="faq-hero">
          <div>
            <p className="faq-hero__eyebrow">帮助中心</p>
            <h1>常见问题</h1>
            <p>按分类浏览真实使用问题，或搜索关键词快速定位答案。</p>
          </div>
          <Link className="faq-hero__tutorial" href="/tutorial">
            <BookOutlined aria-hidden /> 查看新手教程 <ArrowRightOutlined aria-hidden />
          </Link>
        </header>

        <div className="faq-search">
          <SearchOutlined className="faq-search__icon" aria-hidden />
          <input
            type="search"
            value={keyword}
            onChange={(event) => setKeyword(event.target.value)}
            placeholder="搜索问题，例如：模型、积分、导出、撤销…"
            aria-label="搜索常见问题"
          />
          {searchActive ? (
            <button type="button" className="faq-search__clear" onClick={() => setKeyword('')} aria-label="清除搜索">
              清除
            </button>
          ) : null}
        </div>

        <div className="faq-layout">
          <aside className="faq-sidebar" aria-label="问题与分类">
            <nav className="faq-categories" aria-label="问题分类">
              {FAQ_CATEGORIES.map((category) => (
                <button
                  key={category.id}
                  type="button"
                  className={'faq-category' + (!searchActive && activeCategory === category.id ? ' is-active' : '')}
                  aria-pressed={!searchActive && activeCategory === category.id}
                  onClick={() => selectCategory(category.id)}
                >
                  <span className="faq-category__name">{category.name}</span>
                  <span className="faq-category__count">{category.items.length}</span>
                </button>
              ))}
            </nav>

            <div className="faq-question-list" aria-live="polite">
              <div className="faq-question-list__head">
                <strong>{searchActive ? '搜索结果' : activeCategoryMeta?.name || '问题'}</strong>
                <span>{searchActive ? filteredItems.length + ' 条' : activeCategoryItems.length + ' 条'}</span>
              </div>
              {status === 'error' ? (
                <div className="faq-state faq-state--small faq-state--error" role="alert">
                  问题加载失败
                  <button type="button" className="faq-retry" onClick={() => setStatus('ready')}>
                    <ReloadOutlined aria-hidden /> 重试
                  </button>
                </div>
              ) : status === 'loading' ? (
                <div className="faq-state faq-state--small" role="status">加载中…</div>
              ) : !activeCategoryItems.length ? (
                <div className="faq-empty" role="status">
                  <QuestionCircleOutlined aria-hidden />
                  <strong>{searchActive ? '没有找到相关问题' : '该分类暂无问题'}</strong>
                  <span>{searchActive ? '换个关键词，或清除搜索后按分类浏览。' : '请选择其他分类。'}</span>
                  {searchActive ? (
                    <button type="button" className="faq-retry" onClick={() => setKeyword('')}>清除搜索</button>
                  ) : null}
                </div>
              ) : (
                <ul>
                  {activeCategoryItems.map((item) => (
                    <li key={item.id}>
                      <button
                        type="button"
                        className={'faq-question' + (item.id === activeQuestionId ? ' is-active' : '')}
                        aria-current={item.id === activeQuestionId ? 'true' : undefined}
                        onClick={() => setActiveQuestionId(item.id)}
                      >
                        <span>{item.title}</span>
                        {searchActive && 'categoryName' in item && typeof item.categoryName === 'string' ? <small>{item.categoryName}</small> : null}
                      </button>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </aside>

          <section className="faq-answer" aria-label="问题答案">
            {status === 'loading' ? (
              <div className="faq-state" role="status">正在读取问题…</div>
            ) : status === 'error' ? (
              <div className="faq-state faq-state--error" role="alert">
                <strong>问答内容加载失败</strong>
                <p>请稍后重试，已选中的问题不会丢失。</p>
                <button type="button" className="faq-retry" onClick={() => setStatus('ready')}>
                  <ReloadOutlined aria-hidden /> 重新加载
                </button>
              </div>
            ) : activeItem ? (
              <article className="faq-answer__body">
                <p className="faq-answer__category">{activeItem.categoryName}</p>
                <h2>{activeItem.title}</h2>
                {activeItem.body.map((paragraph) => (
                  <p key={paragraph}>{paragraph}</p>
                ))}
                <div className="faq-answer__foot">
                  <CheckCircleOutlined aria-hidden />
                  <span>没有解决？先回到新手教程按步骤操作一遍。</span>
                  <Link href="/tutorial">打开教程 <ArrowRightOutlined aria-hidden /></Link>
                </div>
              </article>
            ) : (
              <div className="faq-state" role="status">
                <QuestionCircleOutlined aria-hidden />
                <strong>请选择一个具体问题</strong>
                <p>左侧问题列表会显示答案详情。</p>
              </div>
            )}
          </section>
        </div>
      </div>
    </div>
  )
}

export default function FaqPage() {
  return (
    <Suspense fallback={<FaqLoading />}>
      <FaqPageContent />
    </Suspense>
  )
}
