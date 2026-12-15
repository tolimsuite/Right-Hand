'use client'


import { looksLikeHtmlFragment, scriptApiTextToEditorHtml } from '~/utils/html-plain'
import { sanitizeDisplayHtml } from '~/utils/safe-display-html'
import {
  pickStoryboardCoverImage,
  resolveStoryboardPanelCoverImage
} from '~/utils/storyboard-image-cover'
import {
  getPreviewableStoryboardReferenceImages,
  resolveStoryboardReferenceImageTitle
} from '~/utils/storyboard-reference-images'
import { resolveStoryboardListDisplayTitle } from '~/utils/storyboard-panel-title'
import type { StoryboardPanel } from '~/types'
import type { BillingQuoteRequest } from '~/types/business-api'

export type { StoryboardPanel }

export function storyboardApiErr(e: unknown): string {
  const x = e as { msg?: string; message?: string }
  return x?.msg || x?.message || '操作失败'
}

export function displayPanelTitle(panel: StoryboardPanel, index: number): string {
  return resolveStoryboardListDisplayTitle(panel.title, index, 'script')
}

export function getPanelCoverImage(panel: StoryboardPanel) {
  return resolveStoryboardPanelCoverImage(panel)
}

export function getPanelCoverImageIndex(panel: StoryboardPanel): number {
  const cover = getPanelCoverImage(panel)
  if (!cover?.id || !panel.images?.length) return -1
  return panel.images.findIndex((im) => String(im?.id ?? '') === String(cover.id))
}

export function getPanelReferencePreviewImages(panel: StoryboardPanel) {
  return getPreviewableStoryboardReferenceImages(panel.referenceImages)
}

export function getPanelReferencePreviewTitle(panel: StoryboardPanel) {
  const first = getPanelReferencePreviewImages(panel)[0]
  return first ? resolveStoryboardReferenceImageTitle(first) : '参考图'
}

export function renderStoryboardScriptContent(content?: string): string {
  const raw = (content ?? '').trim()
  if (!raw) return ''
  const html = looksLikeHtmlFragment(raw) ? raw : scriptApiTextToEditorHtml(raw)
  return sanitizeDisplayHtml(html)
}

export { pickStoryboardCoverImage, resolveStoryboardReferenceImageTitle }

export interface StoryboardFailedPanelItem {
  id: string
  title: string
  message: string
}

export interface StoryboardScriptViewSharedProps {
  panels: StoryboardPanel[]
  isProMode: boolean
  editingId: string | null
  editingTitle: string
  onEditingTitleChange: (v: string) => void
  onStartEditTitle: (panel: StoryboardPanel) => void
  onFinishEditTitle: (panel: StoryboardPanel) => void
  onCancelEditTitle: () => void
  isPanelImageGenerating: (panel: StoryboardPanel) => boolean
  onOpenStoryboardScriptModal: (index: number) => void
  onOpenStoryboardImage: (index: number) => void
  onCopyPanel: (index: number) => void
  onRemovePanel: (index: number) => void
  onJumpToVideoWithModal: (index: number) => void
  onPreviewStoryboardImage: (panelIndex: number, imageIndex: number) => void
  onDownloadStoryboardImage: (panelIndex: number, imageIndex: number) => void
  onDeleteStoryboardImage: (panelIndex: number, imageIndex: number) => void
  showStoryboardErrorBanner: boolean
  generationError: string | null
  canResumePartialFailed: boolean
  isResumingPartialFailed: boolean
  resumeBillingRequest: BillingQuoteRequest | null
  onResumePartialFailed: () => void
  failedPanels: StoryboardFailedPanelItem[]
}
