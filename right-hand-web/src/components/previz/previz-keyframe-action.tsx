'use client'
import {useTranslation} from '@/locales'
import {PlusOutlined} from '@ant-design/icons'
import {CanvasTooltip} from '@/components/canvas/chrome/canvas-tooltip'

export function PrevizKeyframeAction({
    label,
    disabled,
    onClick
}: {
    label: string
    disabled?: boolean
    onClick: () => void
}) {
    const translate = useTranslation()
    return (
        <CanvasTooltip
            title={
                disabled
                    ? translate('components.previz.previz.keyframe.action.8b6e7a4a')
                    : translate('components.previz.previz.keyframe.action.0edfe4c5', {p0: label ?? ''})
            }
        >
            <button
                type="button"
                className="pv-add-keyframe"
                aria-label={translate('components.previz.previz.keyframe.action.68d13b3b', {p0: label ?? ''})}
                disabled={disabled}
                onClick={onClick}
            >
                <PlusOutlined aria-hidden />
                {translate('components.previz.previz.keyframe.action.235f28ab')}
            </button>
        </CanvasTooltip>
    )
}
