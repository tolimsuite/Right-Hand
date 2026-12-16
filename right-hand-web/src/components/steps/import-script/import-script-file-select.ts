import {type Locale, translate as translateGlobal} from '@/locales'
import {message} from 'antd'
import {useCreationStore} from '@/stores/canvas/creation'
import {userScriptUpload} from '@/utils/business-api'
import {plainPureTextCharCount, scriptApiTextToEditorHtml} from '@/utils/html-plain'
import {assertScriptPlainTextFile, SCRIPT_UPLOAD_ACCEPT, validateScriptUploadFile} from '@/utils/script-file-upload'

export interface ImportScriptFilePickerOptions {
    acceptAssetType: 'image' | 'video' | 'media' | 'script' | 'all'
    multiple: boolean
    locale: Locale
    currentScriptMaxChars?: number
    getProjectId: () => string | null
    getImportEpisodeId: () => number
    confirmScriptImportIfNeeded: () => Promise<boolean>
    emitImport: (content: string | any) => Promise<boolean>
    emitImportMultiple: (assets: any[]) => Promise<boolean>
    closeModal: () => void
}

export function openImportScriptFilePicker(opts: ImportScriptFilePickerOptions) {
    const input = document.createElement('input')
    input.type = 'file'
    if (opts.acceptAssetType === 'media') {
        input.accept = 'image/*,video/*'
        input.multiple = true
    } else if (opts.acceptAssetType === 'video') {
        input.accept = 'video/*'
    } else if (opts.acceptAssetType === 'image') {
        input.accept = 'image/*'
        if (opts.multiple) input.multiple = true
    } else {
        input.accept = SCRIPT_UPLOAD_ACCEPT
    }
    input.onchange = (e: any) => {
        const files = e.target.files as FileList | null
        if (!files?.length) return
        void (async () => {
            if (opts.acceptAssetType === 'media') {
                const allFiles = Array.from(files)
                const imageFiles = allFiles.filter((file) => file.type.startsWith('image/'))
                const videoFiles = allFiles.filter((file) => file.type.startsWith('video/'))
                const items: any[] = []
                if (imageFiles.length) {
                    const {uploadImagesToOssWithToast} = await import('@/utils/oss-upload')
                    const urls = await uploadImagesToOssWithToast(imageFiles)
                    if (!urls) return
                    urls.forEach((url, index) => {
                        const file = imageFiles[index]!
                        const name =
                            file.name.replace(/\.[^/.]+$/, '') ||
                            translateGlobal('components.steps.import.script.import.script.file.select.50be2922', {
                                p0: index + 1
                            })
                        items.push({
                            id: `local-img-${Date.now()}-${index}`,
                            type: 'image',
                            url,
                            thumbnail: url,
                            name,
                            title: name,
                            updatedAt: new Date().toISOString()
                        })
                    })
                }
                if (videoFiles.length) {
                    const {uploadVideoToOssWithToast} = await import('@/utils/oss-upload')
                    for (let index = 0; index < videoFiles.length; index += 1) {
                        const file = videoFiles[index]!
                        const url = await uploadVideoToOssWithToast(file)
                        if (!url) continue
                        const name =
                            file.name.replace(/\.[^/.]+$/, '') ||
                            translateGlobal('components.steps.import.script.import.script.file.select.1ad08bf2', {
                                p0: index + 1
                            })
                        items.push({
                            id: `local-video-${Date.now()}-${index}`,
                            type: 'video',
                            url,
                            name,
                            title: name,
                            updatedAt: new Date().toISOString()
                        })
                    }
                }
                if (!items.length) {
                    message.error(translateGlobal('components.steps.import.script.import.script.file.select.f511179b'))
                    return
                }
                if (!(await opts.emitImportMultiple(items))) return
                opts.closeModal()
                message.success(
                    translateGlobal('components.steps.import.script.import.script.file.select.893e1ff2', {
                        p0: items.length ?? ''
                    })
                )
                return
            }
            if (opts.acceptAssetType === 'video') {
                const file = files[0]
                if (!file.type.startsWith('video/')) {
                    message.error(translateGlobal('components.steps.import.script.import.script.file.select.7a7a4b7a'))
                    return
                }
                const {uploadVideoToOssWithToast} = await import('@/utils/oss-upload')
                const url = await uploadVideoToOssWithToast(file)
                if (!url) return
                const name =
                    file.name.replace(/\.[^/.]+$/, '') ||
                    translateGlobal('components.steps.import.script.import.script.file.select.f0387568')
                if (!(await opts.emitImport({type: 'video', url, name, title: name}))) return
                opts.closeModal()
                message.success(translateGlobal('components.steps.import.script.import.script.file.select.6a3af0cb'))
                return
            }
            if (opts.acceptAssetType === 'image') {
                const imageFiles: File[] = []
                for (let i = 0; i < files.length; i++) {
                    const file = files[i]
                    if (!file.type.startsWith('image/')) {
                        message.warning(
                            translateGlobal('components.steps.import.script.import.script.file.select.32ba1dd3', {
                                p0: file.name ?? ''
                            })
                        )
                        continue
                    }
                    imageFiles.push(file)
                }
                if (!imageFiles.length) return
                const {uploadImagesToOssWithToast} = await import('@/utils/oss-upload')
                const urls = await uploadImagesToOssWithToast(imageFiles)
                if (!urls) return
                const now = new Date().toISOString()
                const items: any[] = urls.map((url, i) => {
                    const file = imageFiles[i]!
                    const base =
                        file.name.replace(/\.[^/.]+$/, '') ||
                        translateGlobal('components.steps.import.script.import.script.file.select.50be2922', {
                            p0: i + 1
                        })
                    return {
                        id: `local-img-${Date.now()}-${i}`,
                        type: 'image',
                        url,
                        thumbnail: url,
                        name: base,
                        title: base,
                        updatedAt: now
                    }
                })
                if (opts.multiple) {
                    if (!(await opts.emitImportMultiple(items))) return
                } else {
                    if (!(await opts.emitImport(items[0]))) return
                }
                opts.closeModal()
                message.success(
                    translateGlobal('components.steps.import.script.import.script.file.select.d360e082', {
                        p0: items.length ?? ''
                    })
                )
                return
            }
            const file = files[0]
            const nameLower = (file.name || '').toLowerCase()
            const isScriptFile =
                opts.acceptAssetType === 'script' || opts.acceptAssetType === 'all' || nameLower.endsWith('.txt')
            if (isScriptFile) {
                const formatError = validateScriptUploadFile(file)
                if (formatError) {
                    message.error(formatError)
                    return
                }
                if (!(await opts.confirmScriptImportIfNeeded())) return
                const creationStore = useCreationStore.getState()
                const projectIdRaw =
                    opts.getProjectId() ||
                    (creationStore.currentProjectId ? String(creationStore.currentProjectId) : null)
                const projectId = projectIdRaw ? Number(projectIdRaw) : NaN
                if (Number.isFinite(projectId) && projectId > 0) {
                    try {
                        try {
                            await assertScriptPlainTextFile(file)
                            if (opts.currentScriptMaxChars !== undefined) {
                                if (file.size > 10 * 1024 * 1024)
                                    throw new Error(
                                        translateGlobal(
                                            'components.steps.import.script.import.script.file.select.ac3b3ac5'
                                        )
                                    )
                                const text = new TextDecoder('utf-8', {fatal: true}).decode(await file.arrayBuffer())
                                const charCount = plainPureTextCharCount(text.replace(/<\/?br\s*\/?>/gi, ''))
                                if (charCount > opts.currentScriptMaxChars) {
                                    throw new Error(
                                        translateGlobal('components.steps.import-script-file-select.max-chars', {
                                            p0: opts.currentScriptMaxChars.toLocaleString(opts.locale)
                                        })
                                    )
                                }
                            }
                        } catch (err: unknown) {
                            const errObj = err as {message?: string}
                            message.error(
                                err instanceof TypeError
                                    ? translateGlobal(
                                          'components.steps.import.script.import.script.file.select.33ccb569'
                                      )
                                    : errObj?.message ||
                                          translateGlobal(
                                              'components.steps.import.script.import.script.file.select.2dc1aa8f'
                                          )
                            )
                            return
                        }
                        const importEpisodeId = opts.getImportEpisodeId()
                        const row = await userScriptUpload({
                            file,
                            projectId,
                            episodeId: importEpisodeId > 0 ? importEpisodeId : undefined
                        })
                        const html = scriptApiTextToEditorHtml(String(row.originalText ?? ''))
                        if (!(await opts.emitImport(html))) return
                        opts.closeModal()
                        message.success(
                            translateGlobal('components.steps.import.script.import.script.file.select.36355fba')
                        )
                    } catch (err: unknown) {
                        const errObj = err as {msg?: string; message?: string}
                        message.error(
                            errObj?.msg ||
                                errObj?.message ||
                                translateGlobal('components.steps.import.script.import.script.file.select.97555125')
                        )
                    }
                    return
                }
                const reader = new FileReader()
                reader.onload = (event: any) => {
                    const content = event.target.result
                    void (async () => {
                        if (!(await opts.emitImport(content))) return
                        opts.closeModal()
                        message.success(
                            translateGlobal('components.steps.import.script.import.script.file.select.ff69099d')
                        )
                    })()
                }
                reader.readAsText(file, 'UTF-8')
                return
            }
            const reader = new FileReader()
            reader.onload = (event: any) => {
                const content = event.target.result
                void (async () => {
                    if (!(await opts.emitImport(content))) return
                    opts.closeModal()
                    message.success(
                        translateGlobal('components.steps.import.script.import.script.file.select.ff69099d')
                    )
                })()
            }
            reader.readAsText(file, 'UTF-8')
        })()
    }
    input.click()
}
