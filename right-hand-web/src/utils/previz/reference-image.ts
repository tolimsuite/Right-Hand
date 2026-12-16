import {translate as translateGlobal} from '@/locales'
import {fileDataUrl} from './export'

export async function preparePrevizReferenceImage(file: File) {
    if (file.size > 5 * 1024 * 1024 || !['image/png', 'image/jpeg', 'image/webp'].includes(file.type))
        throw new Error(translateGlobal('components.supporting.utils.previz.reference.image.c5d88e58'))
    let source: Blob = file
    if (file.type === 'image/webp') {
        const bitmap = await createImageBitmap(file)
        try {
            if (bitmap.width > 8192 || bitmap.height > 8192 || bitmap.width * bitmap.height > 16777216)
                throw new Error(translateGlobal('components.supporting.utils.previz.reference.image.312e4edf'))
            const canvas = document.createElement('canvas')
            canvas.width = bitmap.width
            canvas.height = bitmap.height
            const context = canvas.getContext('2d')
            if (!context)
                throw new Error(translateGlobal('components.supporting.utils.previz.reference.image.301ea35c'))
            context.drawImage(bitmap, 0, 0)
            source = await new Promise<Blob>((resolve, reject) =>
                canvas.toBlob(
                    (blob) =>
                        blob
                            ? resolve(blob)
                            : reject(
                                  new Error(
                                      translateGlobal('components.supporting.utils.previz.reference.image.dc2570b9')
                                  )
                              ),
                    'image/png'
                )
            )
        } finally {
            bitmap.close()
        }
    }
    if (source.size > 5 * 1024 * 1024)
        throw new Error(translateGlobal('components.supporting.utils.previz.reference.image.b5d58d78'))
    const data = await fileDataUrl(source)
    return data.slice(data.indexOf(',') + 1)
}
