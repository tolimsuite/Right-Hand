import { translate as translateGlobal } from '@/locales'

export type StoryScriptAgentDocumentStatus = 'complete' | 'streaming' | 'error' | 'stopped'

export interface StoryScriptAgentDocumentViewInput {
  status: StoryScriptAgentDocumentStatus
  content: string
  contentIsPlaceholder?: boolean
  actionsAllowed?: boolean
  statusText?: string
  responseMode?: 'SCREENPLAY' | 'DIAGNOSTIC'
}

export interface StoryScriptAgentDocumentView {
  title: string
  subtitle: string
  bodyText: string
  bodyIsPlaceholder: boolean
  showBody: boolean
  showActions: boolean
}

export function resolveStoryScriptAgentDocumentView(
  input: StoryScriptAgentDocumentViewInput
): StoryScriptAgentDocumentView {
  const isStreaming = input.status === 'streaming'
  const isError = input.status === 'error'
  const isStopped = input.status === 'stopped'
  const rawContent = String(input.content || '')
  const stoppedStatusOnly = isStopped && /^(?:生成|诊断)?已停止$/.test(rawContent.trim())
  const content = stoppedStatusOnly ? '' : rawContent
  const hasRenderableContent = Boolean(content.trim())
  const hasContent = hasRenderableContent && input.contentIsPlaceholder !== true
  const showBody = isError || hasRenderableContent
  const bodyIsPlaceholder = !hasContent

  const view: StoryScriptAgentDocumentView = {
    title: isError ? translateGlobal('components.supporting.utils.story.script.agent.document.view.8497e7b1') : isStopped ? translateGlobal('components.supporting.utils.story.script.agent.document.view.25ede959') : isStreaming ? (hasContent ? translateGlobal('components.supporting.utils.story.script.agent.document.view.c98d0f82') : translateGlobal('components.supporting.utils.story.script.agent.document.view.3f460800')) : translateGlobal('components.supporting.utils.story.script.agent.document.view.b420c1ad'),
    subtitle: isStreaming
      ? hasContent
        ? translateGlobal('components.supporting.utils.story.script.agent.document.view.00fa32b8')
        : translateGlobal('components.supporting.utils.story.script.agent.document.view.f3f828a3')
      : isStopped
        ? translateGlobal('components.supporting.utils.story.script.agent.document.view.9520116b')
        : isError ? translateGlobal('components.supporting.utils.story.script.agent.document.view.2359591a') : translateGlobal('components.supporting.utils.story.script.agent.document.view.96a6eda1'),
    bodyText: hasRenderableContent ? content : isError ? translateGlobal('components.supporting.utils.story.script.agent.document.view.3f187044') : '',
    bodyIsPlaceholder,
    showBody,
    showActions: !isStreaming && !isError && hasContent && input.actionsAllowed !== false
  }
  if (input.responseMode === 'DIAGNOSTIC' && isStopped) {
    return {
      ...view,
      title: translateGlobal('components.supporting.utils.story.script.agent.document.view.a2e5c9af'),
      subtitle: translateGlobal('components.supporting.utils.story.script.agent.document.view.8d2e2e10')
    }
  }
  if (input.responseMode === 'DIAGNOSTIC' && !isStreaming && !isError && !isStopped) {
    return {
      ...view,
      title: translateGlobal('components.supporting.utils.story.script.agent.document.view.d91dfe8e'),
      subtitle: translateGlobal('components.supporting.utils.story.script.agent.document.view.54c435ce')
    }
  }
  return view
}
