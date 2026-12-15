import { translate as translateGlobal } from '@/locales'
import type { StoryboardPanel } from '@/types/creation'
import type { StoryboardGenerateScriptRequest } from '@/types/business-api'
import type { RouteLikeLocation } from '@/types/route-like'
import {
  STORYBOARD_GEN_CONFIG_SCENE_CODES,
  resolveStoryboardGenConfigLlmFields
} from '@/utils/project-gen-config'
import { hasPersistedStoryboards } from '@/utils/storyboard-script-batch-track'
import { resolveStoryScriptSaveContext } from '@/utils/story-script-save-context'

type StoryboardScriptCreationStore = Parameters<typeof resolveStoryScriptSaveContext>[0] & {
  storyboardGenerateSettings: {
    agentId?: string
    modelCode?: string
    shotDensity?: string
  }
}

interface BuildStoryboardScriptSubmitBodyOptions {
  store: StoryboardScriptCreationStore
  route: RouteLikeLocation
  currentPanels?: StoryboardPanel[]
  sceneIds?: number[]
  manualAgentModelPick?: boolean
  overwrite?: boolean
}

export async function buildStoryboardScriptSubmitBody(
  options: BuildStoryboardScriptSubmitBodyOptions
): Promise<StoryboardGenerateScriptRequest | null> {
  const context = await resolveStoryScriptSaveContext(options.store, options.route)
  if (!context) return null

  const sceneIds = (options.sceneIds ?? []).filter(
    (id) => Number.isFinite(id) && id > 0
  )
  const selective = sceneIds.length > 0
  const settings = options.store.storyboardGenerateSettings
  const llmFields = await resolveStoryboardGenConfigLlmFields(
    context.projectId,
    STORYBOARD_GEN_CONFIG_SCENE_CODES.script,
    options.manualAgentModelPick === true,
    String(settings.agentId || '').trim(),
    String(settings.modelCode || '').trim()
  )
  const mode = String(settings.shotDensity || translateGlobal('components.supporting.utils.storyboard.script.submit.body.f31bc268')).trim()
  const overwrite =
    options.overwrite ??
    (selective ? true : hasPersistedStoryboards(options.currentPanels ?? []))

  return {
    projectId: context.projectId,
    episodeId: context.episodeId,
    ...(selective ? { sceneIds } : {}),
    ...llmFields,
    ...(mode ? { mode } : {}),
    overwrite
  }
}
