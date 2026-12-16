import {useTranslation} from '@/locales'
import {CanvasTooltip as StudioCanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'

export function StudioComposerReferenceMentionButton({title, onInsert}: {title: string; onInsert: () => void}) {
    const translate = useTranslation()
    return (
        <StudioCanvasTooltip
            title={translate('components.studio.composer.studio.composer.reference.mention.button.9abc1507')}
            placement="bottom"
            anchorToChild
            trigger={['hover', 'focus']}
        >
            <button
                type="button"
                className="studio-composer-reference-mention nodrag nopan"
                aria-label={translate('components.studio.composer.studio.composer.reference.mention.button.1da227ac', {
                    p0: title ?? ''
                })}
                onPointerDown={(event) => event.stopPropagation()}
                onMouseDown={(event) => event.preventDefault()}
                onClick={(event) => {
                    event.stopPropagation()
                    onInsert()
                }}
                onDoubleClick={(event) => event.stopPropagation()}
            >
                @
            </button>
        </StudioCanvasTooltip>
    )
}
