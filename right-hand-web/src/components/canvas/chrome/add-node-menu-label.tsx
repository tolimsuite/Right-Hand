import {STUDIO_NODE_META} from '@/utils/studio/catalog'
import type {NodeKind} from '@/types'
import {NodeIcon} from '../node/node-icon'

export function AddNodeMenuLabel({kind}: {kind: NodeKind}) {
    const {label, description} = STUDIO_NODE_META[kind]
    return (
        <span className="add-menu__item">
            <i aria-hidden="true">
                <NodeIcon kind={kind} />
            </i>
            <span>
                <strong>{label}</strong>
                <small>{description}</small>
            </span>
        </span>
    )
}
