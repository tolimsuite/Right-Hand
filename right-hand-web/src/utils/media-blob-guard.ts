const HTML_OR_JSON_TYPE = /text\/html|application\/json/i
const IMAGE_TYPE_HINT = /^image\//i
const MEDIA_TYPE_HINT = /^(video|audio|image)\//i
const FTYP_MARK = [0x66, 0x74, 0x79, 0x70]

export function isRejectedMediaContentType(contentType: string | null | undefined): boolean {
    return HTML_OR_JSON_TYPE.test(String(contentType || ''))
}

export function hasMediaContentTypeHint(contentType: string | null | undefined): boolean {
    const type = String(contentType || '').trim()
    if (!type) return false
    if (isRejectedMediaContentType(type)) return false
    return MEDIA_TYPE_HINT.test(type) || /application\/octet-stream/i.test(type)
}

export function bufferLooksLikeMp4(header: Uint8Array): boolean {
    if (header.length < 8) return false
    const limit = Math.min(header.length - 4, 64)
    for (let index = 0; index <= limit; index += 1) {
        if (
            header[index] === FTYP_MARK[0] &&
            header[index + 1] === FTYP_MARK[1] &&
            header[index + 2] === FTYP_MARK[2] &&
            header[index + 3] === FTYP_MARK[3]
        ) {
            return true
        }
    }
    return false
}

export async function blobLooksLikeMp4(blob: Blob): Promise<boolean> {
    if (!blob || blob.size < 8) return false
    if (isRejectedMediaContentType(blob.type)) return false
    const header = new Uint8Array(await blob.slice(0, 64).arrayBuffer())
    return bufferLooksLikeMp4(header)
}

export async function isUsableMediaBlob(blob: Blob | null | undefined): Promise<boolean> {
    if (!blob || blob.size <= 0) return false
    if (isRejectedMediaContentType(blob.type)) return false
    if (IMAGE_TYPE_HINT.test(blob.type)) return true
    if (await blobLooksLikeMp4(blob)) return true
    return hasMediaContentTypeHint(blob.type) && blob.size > 1024
}
