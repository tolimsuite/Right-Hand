import {translate as translateGlobal} from '@/locales'

export type HomeComposerActionKind = 'movie' | 'series' | 'studio' | 'tutorial'

export interface HomeComposerActionCardDef {
    kind: HomeComposerActionKind
    title: string
    imageFile: 'moive.png' | 'series.png' | 'studio.png' | 'study.png'
    comingSoon?: boolean
    comingSoonLabel?: string
    onboardingId?: string
}

export function homeComposerActionClickTarget(kind: HomeComposerActionKind): HomeComposerActionKind {
    return kind
}

function actionCard(card: Omit<HomeComposerActionCardDef, 'title'>, titleKey: string): HomeComposerActionCardDef {
    return {
        ...card,
        get title() {
            return translateGlobal(titleKey)
        }
    }
}

export const HOME_COMPOSER_ACTION_CARDS: readonly HomeComposerActionCardDef[] = [
    actionCard({kind: 'movie', imageFile: 'moive.png'}, 'components.supporting.home.composer.action.movie'),
    actionCard({kind: 'series', imageFile: 'series.png'}, 'components.supporting.home.composer.action.series'),
    actionCard(
        {
            kind: 'tutorial',
            imageFile: 'study.png',
            onboardingId: 'nav-tutorial'
        },
        'components.supporting.home.composer.action.tutorial'
    ),
    actionCard(
        {
            kind: 'studio',
            imageFile: 'studio.png'
        },
        'components.supporting.home.composer.action.studio'
    )
]
