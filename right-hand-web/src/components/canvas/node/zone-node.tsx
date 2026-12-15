import type {NodeProps} from '@xyflow/react'
import type {ZoneNode} from '@/types'

export function ZoneNode({data}: NodeProps<ZoneNode>) {
    return (
        <div className="zone-node" style={{'--zone-color': data.color} as React.CSSProperties}>
            <div className="zone-node__title">{data.title}</div>
            <div className="zone-node__caption">{data.caption}</div>
        </div>
    )
}
