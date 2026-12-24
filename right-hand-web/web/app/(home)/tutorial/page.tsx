'use client'

import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  ArrowLeftOutlined,
  ArrowRightOutlined,
  BulbOutlined,
  CheckCircleFilled,
  CheckOutlined,
  QuestionCircleOutlined,
  ReloadOutlined
} from '@ant-design/icons'
import Link from 'next/link'
import { useUserStore } from '~/stores/user'
import {
  TUTORIAL_STEPS,
  TUTORIAL_TOTAL_STEPS,
  readTutorialProgress,
  tutorialProgressLabel,
  tutorialScopeKey,
  writeTutorialProgress,
  type TutorialProgress
} from './tutorialContent'
import './tutorial-page.css'

type TutorialStatus = 'loading' | 'ready' | 'error'

function scrollTutorialTop() {
  if (typeof document === 'undefined') return
  document.querySelector<HTMLElement>('.home-new-main')?.scrollTo({ top: 0, behavior: 'smooth' })
}

export default function TutorialPage() {
  const userId = useUserStore((state) => state.user?.id)
  const scope = useMemo(() => tutorialScopeKey(userId), [userId])
  const [status, setStatus] = useState<TutorialStatus>('loading')
  const [progress, setProgress] = useState<TutorialProgress | null>(null)
  const [stepIndex, setStepIndex] = useState(0)
  const [completed, setCompleted] = useState(false)
  const [progressError, setProgressError] = useState('')
  const [imageFailed, setImageFailed] = useState(false)

  const loadProgress = useCallback(() => {
    setStatus('loading')
    try {
      const saved = readTutorialProgress(scope)
      setProgress(saved)
      setCompleted(saved?.completed === true)
      setStepIndex(
        saved?.completed
          ? TUTORIAL_TOTAL_STEPS - 1
          : Math.min(Math.max((saved?.step ?? 1) - 1, 0), TUTORIAL_TOTAL_STEPS - 1)
      )
      setStatus('ready')
    } catch {
      setStatus('error')
    }
  }, [scope])

  useEffect(() => {
    loadProgress()
  }, [loadProgress])

  useEffect(() => {
    setImageFailed(false)
  }, [stepIndex])

  const saveProgress = useCallback(
    (nextStepIndex: number, nextCompleted: boolean) => {
      const next = writeTutorialProgress(scope, nextStepIndex + 1, nextCompleted)
      if (!next) {
        setProgressError('教程进度暂时无法写入本机，当前步骤仍可继续浏览。')
        return
      }
      setProgressError('')
      setProgress(next)
      setCompleted(nextCompleted)
    },
    [scope]
  )

  const goToStep = useCallback(
    (nextIndex: number) => {
      const bounded = Math.min(Math.max(nextIndex, 0), TUTORIAL_TOTAL_STEPS - 1)
      setStepIndex(bounded)
      saveProgress(bounded, completed)
      scrollTutorialTop()
    },
    [completed, saveProgress]
  )

  const finishTutorial = useCallback(() => {
    setStepIndex(TUTORIAL_TOTAL_STEPS - 1)
    saveProgress(TUTORIAL_TOTAL_STEPS - 1, true)
    scrollTutorialTop()
  }, [saveProgress])

  if (status === 'loading') {
    return (
      <div className="home-new-sub-page tutorial-page">
        <div className="tutorial-page__inner">
          <div className="tutorial-state" role="status" aria-live="polite">
            正在加载新手教程…
          </div>
        </div>
      </div>
    )
  }

  if (status === 'error') {
    return (
      <div className="home-new-sub-page tutorial-page">
        <div className="tutorial-page__inner">
          <div className="tutorial-state tutorial-state--error" role="alert">
            <p>新手教程加载失败，请稍后重试。</p>
            <button type="button" className="tutorial-state__retry" onClick={loadProgress}>
              <ReloadOutlined aria-hidden /> 重新加载
            </button>
          </div>
        </div>
      </div>
    )
  }

  if (!TUTORIAL_STEPS.length) {
    return (
      <div className="home-new-sub-page tutorial-page">
        <div className="tutorial-page__inner">
          <div className="tutorial-state" role="status">
            教程内容暂不可用。
          </div>
        </div>
      </div>
    )
  }

  const step = TUTORIAL_STEPS[stepIndex]
  const isLastStep = stepIndex === TUTORIAL_TOTAL_STEPS - 1
  const progressPercent = completed ? 100 : ((stepIndex + 1) / TUTORIAL_TOTAL_STEPS) * 100
  const faqHref = '/faq?category=' + encodeURIComponent(step.faq.categoryId)
    + (step.faq.questionId ? '&q=' + encodeURIComponent(step.faq.questionId) : '')

  return (
    <div className="home-new-sub-page tutorial-page">
      <div className="tutorial-page__inner">
        <header className="tutorial-hero">
          <div className="tutorial-hero__copy">
            <p className="tutorial-hero__eyebrow">新手教程</p>
            <h1>5 步完成第一次创作</h1>
            <p>跟着真实界面操作，从登录到导出，把第一个作品完整跑通。</p>
          </div>
          <div className="tutorial-hero__status" aria-live="polite">
            <span className="tutorial-hero__status-label">
              {completed ? '已完成 · 重新查看' : '第 ' + (stepIndex + 1) + ' / ' + TUTORIAL_TOTAL_STEPS + ' 步'}
            </span>
            <span className="tutorial-hero__progress" aria-hidden="true">
              <i style={{ width: progressPercent + '%' }} />
            </span>
            <span className="tutorial-hero__progress-text">{tutorialProgressLabel(progress)}</span>
          </div>
        </header>

        {progressError ? (
          <div className="tutorial-alert" role="status">
            {progressError}
          </div>
        ) : null}

        {completed ? (
          <section className="tutorial-complete" aria-label="教程已完成">
            <CheckCircleFilled className="tutorial-complete__icon" aria-hidden />
            <div>
              <strong>已完成，开始创作</strong>
              <p>教程已全部完成。你可以回到首页选择创作方式，也可以随时重新查看任意一步。</p>
            </div>
            <div className="tutorial-complete__actions">
              <button type="button" className="tutorial-btn tutorial-btn--ghost" onClick={() => goToStep(0)}>
                重新查看
              </button>
              <Link className="tutorial-btn tutorial-btn--primary" href="/">
                开始创作 <ArrowRightOutlined aria-hidden />
              </Link>
            </div>
          </section>
        ) : null}

        <div className="tutorial-layout">
          <aside className="tutorial-steps" aria-label="教程步骤">
            <p className="tutorial-steps__hint">按顺序跟着做，也可以点任意一步回看。</p>
            <ol>
              {TUTORIAL_STEPS.map((item, index) => {
                const done = completed || index < stepIndex
                return (
                  <li key={item.id}>
                    <button
                      type="button"
                      className={'tutorial-step-nav' + (index === stepIndex ? ' is-active' : '') + (done ? ' is-done' : '')}
                      aria-current={index === stepIndex ? 'step' : undefined}
                      aria-label={'第 ' + (index + 1) + ' 步：' + item.navLabel}
                      onClick={() => goToStep(index)}
                    >
                      <span className="tutorial-step-nav__index" aria-hidden="true">
                        {done ? <CheckOutlined /> : index + 1}
                      </span>
                      <span className="tutorial-step-nav__text">
                        <strong>{item.navLabel}</strong>
                        <small>{index + 1} / {TUTORIAL_TOTAL_STEPS}</small>
                      </span>
                    </button>
                  </li>
                )
              })}
            </ol>
          </aside>

          <main className="tutorial-main">
            <article className="tutorial-card" aria-labelledby="tutorial-step-title">
              <div className="tutorial-card__head">
                <p className="tutorial-card__eyebrow">第 {stepIndex + 1} 步</p>
                <h2 id="tutorial-step-title">{step.title}</h2>
                <p className="tutorial-card__goal">{step.goal}</p>
              </div>

              <figure className="tutorial-media">
                {imageFailed ? (
                  <div className="tutorial-media__fallback" role="status">
                    截图暂时无法加载，请刷新页面后重试。
                  </div>
                ) : (
                  <img
                    src={step.image.src}
                    alt={step.image.alt}
                    loading="lazy"
                    onError={() => setImageFailed(true)}
                  />
                )}
                <figcaption>真实 3100 界面截图</figcaption>
              </figure>

              <section className="tutorial-block tutorial-block--action" aria-label="本步操作">
                <span className="tutorial-block__icon" aria-hidden="true">
                  <BulbOutlined />
                </span>
                <div>
                  <h3>现在做这一步</h3>
                  <p>{step.action}</p>
                </div>
              </section>

              <section className="tutorial-block" aria-label="注意事项">
                <h3>注意</h3>
                <ul>
                  {step.notes.map((note) => (
                    <li key={note}>{note}</li>
                  ))}
                </ul>
              </section>

              <a className="tutorial-faq-link" href={faqHref}>
                <QuestionCircleOutlined aria-hidden />
                查看相关问题：{step.faq.categoryLabel}
                <ArrowRightOutlined aria-hidden />
              </a>
            </article>

            <footer className="tutorial-footer">
              <button
                type="button"
                className="tutorial-btn tutorial-btn--ghost"
                onClick={() => goToStep(stepIndex - 1)}
                disabled={stepIndex === 0}
              >
                <ArrowLeftOutlined aria-hidden /> 上一步
              </button>

              <span className="tutorial-footer__count" aria-live="polite">
                {stepIndex + 1} / {TUTORIAL_TOTAL_STEPS}
              </span>

              {completed ? (
                <Link className="tutorial-btn tutorial-btn--primary" href="/">
                  开始创作 <ArrowRightOutlined aria-hidden />
                </Link>
              ) : isLastStep ? (
                <button type="button" className="tutorial-btn tutorial-btn--primary" onClick={finishTutorial}>
                  完成教程 <CheckOutlined aria-hidden />
                </button>
              ) : (
                <button
                  type="button"
                  className="tutorial-btn tutorial-btn--primary"
                  onClick={() => goToStep(stepIndex + 1)}
                >
                  下一步 <ArrowRightOutlined aria-hidden />
                </button>
              )}
            </footer>
          </main>
        </div>
      </div>
    </div>
  )
}
