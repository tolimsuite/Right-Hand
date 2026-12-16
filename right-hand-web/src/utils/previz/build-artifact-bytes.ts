import {translate as translateGlobal} from '@/locales'
import type {PrevizBuildArtifact} from './remote-workspace'
import {PREVIZ_GLB_MAX_BYTES} from './limits'
import {digestSha256Hex} from '../sha256'

export async function previzBuildArtifactBytes(artifact: PrevizBuildArtifact): Promise<Uint8Array<ArrayBuffer>> {
    const metadata = artifact.artifact
    if (
        artifact.mimeType !== 'model/gltf-binary' ||
        !metadata ||
        !Number.isSafeInteger(metadata.glbBytes) ||
        metadata.glbBytes < 20 ||
        metadata.glbBytes > PREVIZ_GLB_MAX_BYTES ||
        !/^[a-f0-9]{64}$/.test(metadata.sha256) ||
        typeof artifact.contentBase64 !== 'string' ||
        artifact.contentBase64.length > Math.ceil(PREVIZ_GLB_MAX_BYTES / 3) * 4 + 4
    )
        throw new Error(translateGlobal('components.supporting.utils.previz.build.artifact.bytes.3894b783'))
    const bytes = Uint8Array.from(atob(artifact.contentBase64), (character) => character.charCodeAt(0))
    if (bytes.byteLength !== metadata.glbBytes)
        throw new Error(translateGlobal('components.supporting.utils.previz.build.artifact.bytes.ed417f8b'))
    const header = new DataView(bytes.buffer)
    if (
        header.getUint32(0, true) !== 0x46546c67 ||
        header.getUint32(4, true) !== 2 ||
        header.getUint32(8, true) !== bytes.byteLength
    )
        throw new Error(translateGlobal('components.supporting.utils.previz.build.artifact.bytes.0905fa17'))
    const digest = await digestSha256Hex(bytes)
    if (digest !== metadata.sha256)
        throw new Error(translateGlobal('components.supporting.utils.previz.build.artifact.bytes.5c5adc83'))
    return bytes
}
