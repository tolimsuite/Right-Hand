import {useTranslation} from '@/locales'

export function StudioModelMenuState({
    loading,
    error,
    hasModels,
    hasMatches,
    retry
}: {
    loading: boolean
    error: string
    hasModels: boolean
    hasMatches: boolean
    retry?: () => void
}) {
    const translate = useTranslation()
    if (loading)
        return (
            <p className="studio-model-menu__state" role="status">
                {translate('components.studio.composer.studio.model.menu.state.8a023b38')}
            </p>
        )
    if (error)
        return (
            <div className="studio-model-menu__state is-error" role="alert">
                <span>{error}</span>
                {retry ? (
                    <button type="button" onClick={retry}>
                        {translate('components.studio.composer.studio.model.menu.state.6da6187b')}
                    </button>
                ) : null}
            </div>
        )
    if (!hasModels)
        return (
            <p className="studio-model-menu__state" role="status">
                {translate('components.studio.composer.studio.model.menu.state.2f8b3769')}
            </p>
        )
    if (!hasMatches)
        return (
            <p className="studio-model-menu__state" role="status">
                {translate('components.studio.composer.studio.model.menu.state.d2b4df6c')}
            </p>
        )
    return null
}
