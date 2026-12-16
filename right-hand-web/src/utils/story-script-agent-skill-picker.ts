import {translate as translateGlobal} from '@/locales'
import type {UserSkillDefinition} from '@/types/user-skill'

export interface SkillPickerCard {
    skillCode: string
    name: string
    description: string
    iconUrl: string
}

export function toSkillPickerCard(skill: UserSkillDefinition): SkillPickerCard {
    return {
        skillCode: String(skill.skillCode || '').trim(),
        name: String(
            skill.name ||
                skill.skillCode ||
                translateGlobal('components.supporting.utils.story.script.agent.skill.picker.3277ad93')
        ).trim(),
        description: String(skill.description || '').trim(),
        iconUrl: String(skill.iconUrl || '').trim()
    }
}
