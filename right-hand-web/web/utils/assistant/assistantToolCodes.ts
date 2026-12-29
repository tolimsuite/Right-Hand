/** Exact, prototype-safe label lookup for current RightHand tool codes. */
export function assistantToolLabel(labels: Record<string, string>, toolCode?: string | null): string | undefined {
  const code = String(toolCode || '')
  if (!code) return undefined
  return Object.prototype.hasOwnProperty.call(labels, code) ? labels[code] : undefined
}

const SKILL_DRAFT_PROPOSAL_TOOL_CODES = ['right-hand.skill.propose-draft', 'right-hand.skill.propose-draft-v2']

export function isSkillDraftProposalToolCode(toolCode?: string | null): boolean {
  return SKILL_DRAFT_PROPOSAL_TOOL_CODES.includes(String(toolCode || ''))
}
