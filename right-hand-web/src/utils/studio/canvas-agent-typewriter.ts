export const CANVAS_AGENT_TYPEWRITER_PROMPTS = [
  '把这个想法拆成可编辑的镜头分镜',
  '检查当前画布还缺哪些内容',
  '输入 / 选择 Skill，按 Enter 发送'
] as const

export function shouldPlayCanvasAgentTypewriter(input: {
  introDone: boolean
  value: string
  focused: boolean
  enabled: boolean
  reducedMotion: boolean
}) {
  return input.introDone
    && input.enabled
    && !input.focused
    && !input.reducedMotion
    && input.value.trim() === ''
}
