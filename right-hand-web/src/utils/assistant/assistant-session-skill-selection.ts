type SessionSkillSnapshot = {
    sessionId: string
    activeRun?: {selectedSkillCode?: string | null} | null
}

export function restoredAssistantSessionSkill(
    previousSessionId: string | undefined,
    snapshot: SessionSkillSnapshot
): string | undefined {
    if (!snapshot.sessionId || previousSessionId === snapshot.sessionId) return undefined
    if (snapshot.activeRun) return snapshot.activeRun.selectedSkillCode || ''
    return previousSessionId ? '' : undefined
}
