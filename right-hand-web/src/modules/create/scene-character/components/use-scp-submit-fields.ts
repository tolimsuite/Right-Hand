'use client'

import { userModelList,userModelListByFunc } from '~/utils/business-api'
import { resolveFormImageModelCodeForTab } from '~/utils/extract-agent-biz'
import {
FORM_GENERATE_SCENE_CODE_BY_TYPE,
FORM_IMAGE_SCENE_CODE_BY_TYPE,
resolveProjectGenImageSubmitFields,
resolveProjectGenLlmSubmitFields
} from '~/utils/project-gen-config'
import type { ScpCtx,TabKey } from './types'

export function normalizeImageResolution(raw: string | undefined | null): string | undefined {
  const s = String(raw || '').trim()
  if (!s) return undefined
  const lower = s.toLowerCase()
  if (lower === '1k') return '1K'
  if (lower === '2k') return '2K'
  if (lower === '4k') return '4K'
  return s
}

export interface ScpSubmitFieldsApi {
  resolveStoredExtractImageModelCode: (tab: TabKey) => string | undefined
  resolveSubmitImageModelCode: (tab: TabKey, explicitFromModal?: string) => Promise<string | undefined>
  resolveFormTextSubmitFields: (tab: TabKey) => Promise<{ agentCode: string; modelCode?: string }>
  resolveFormImageApiSubmitFields: (
    tab: TabKey,
    opts?: { modelFromModal?: string; resolutionFromModal?: string; agentFromModal?: string }
  ) => Promise<{ agentCode: string; modelCode?: string; resolution?: string; aspectRatio?: string }>
  ensureDefaultTextModelCode: () => Promise<string>
}

export function useScpSubmitFields(ctx: ScpCtx): ScpSubmitFieldsApi {
  function resolveStoredExtractImageModelCode(tab: TabKey): string | undefined {
    const code = String(ctx.store().extractImageModelCodes[tab] || '').trim()
    return code || undefined
  }

  async function resolveSubmitImageModelCode(
    tab: TabKey,
    explicitFromModal?: string
  ): Promise<string | undefined> {
    const raw =
      String(explicitFromModal || '').trim() || resolveStoredExtractImageModelCode(tab) || ''
    return resolveFormImageModelCodeForTab(tab, raw, userModelListByFunc)
  }

  async function resolveFormTextSubmitFields(tab: TabKey) {
    const projectId = ctx.resolveCurrentProjectId()
    const sceneCode = FORM_GENERATE_SCENE_CODE_BY_TYPE[tab]
    const fields = await resolveProjectGenLlmSubmitFields(projectId, sceneCode)
    const agentCode = fields.agentCode
    if (!agentCode) {
      const label = tab === 'scene' ? '场景' : tab === 'character' ? '角色' : '道具'
      throw new Error(`请先在「生成配置」中为「${label}形态」配置智能体`)
    }
    return {
      agentCode,
      ...(fields.modelCode ? { modelCode: fields.modelCode } : {})
    }
  }

  async function resolveFormImageApiSubmitFields(
    tab: TabKey,
    opts?: { modelFromModal?: string; resolutionFromModal?: string; agentFromModal?: string }
  ) {
    const projectId = ctx.resolveCurrentProjectId()
    const sceneCode = FORM_IMAGE_SCENE_CODE_BY_TYPE[tab]
    const manualModel = String(opts?.modelFromModal || '').trim()
    const validatedModel = manualModel
      ? await resolveSubmitImageModelCode(tab, manualModel)
      : undefined
    const fields = await resolveProjectGenImageSubmitFields(projectId, sceneCode, {
      ...(validatedModel ? { modelCode: validatedModel } : {}),
      ...(opts?.resolutionFromModal
        ? { resolution: normalizeImageResolution(opts.resolutionFromModal) }
        : {})
    })
    let agentCode = fields.agentCode
    if (!agentCode) {
      agentCode = String(opts?.agentFromModal || '').trim()
    }
    if (!agentCode) {
      const label = tab === 'scene' ? '场景' : tab === 'character' ? '角色' : '道具'
      throw new Error(`请先在「生成配置」中为「${label}图」配置智能体`)
    }
    return {
      agentCode,
      ...(fields.modelCode ? { modelCode: fields.modelCode } : {}),
      ...(fields.resolution ? { resolution: fields.resolution } : {}),
      ...(fields.aspectRatio ? { aspectRatio: fields.aspectRatio } : {})
    }
  }

  async function ensureDefaultTextModelCode(): Promise<string> {
    if (ctx.defaultTextModelCode.get()) return ctx.defaultTextModelCode.get()
    const list = await userModelList({ modelType: 'text' })
    const first = list[0]
    if (!first?.modelCode) {
      throw new Error('未获取到可用文本模型，请先在模型管理中配置 text 模型')
    }
    ctx.defaultTextModelCode.set(first.modelCode)
    return ctx.defaultTextModelCode.get()
  }

  return {
    resolveStoredExtractImageModelCode,
    resolveSubmitImageModelCode,
    resolveFormTextSubmitFields,
    resolveFormImageApiSubmitFields,
    ensureDefaultTextModelCode
  }
}
