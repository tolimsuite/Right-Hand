import {useTranslation} from '@/locales'
import {memo} from 'react'
import type {NodeProps} from '@xyflow/react'
import type {GroupNode} from '@/types'
import {GroupResizeHandles} from './group-resize-handles'
import {useUiStore} from '@/stores/canvas/ui'

function GroupCardComponent({id, data, selected}: NodeProps<GroupNode>) {
    const translate = useTranslation()
    const readOnly = useUiStore((state) => state.readOnly)
    const title =
        data.title || translate('components.canvas.group.group.card.b3380db8', {p0: data.childIds.length ?? ''})
    const color = data.colorTag || null

    return (
        <section
            className={`group-card${selected ? ' is-selected' : ''}${color ? ' has-color' : ''}`}
            style={color ? {background: `${color}33`, borderColor: `${color}99`} : undefined}
        >
            <span>{title}</span>
            {selected && !readOnly ? <GroupResizeHandles groupId={id} /> : null}
        </section>
    )
}

export const GroupCard = memo(GroupCardComponent)
