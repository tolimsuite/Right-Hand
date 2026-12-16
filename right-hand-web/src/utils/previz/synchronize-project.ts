import {translate as translateGlobal} from '@/locales'
import type {PrevizProject} from '@/types/previz'
import {createPrevizWorkspaceApi} from './remote-workspace'
import {packProjectDocument, type ProjectDocument, unpackProjectDocument} from './project-document'
import {assistantDigest} from '@/utils/assistant/assistant-request-coordinator'

export class PrevizSourceHeadChangedError extends Error {
    constructor(
        readonly projectId: string,
        readonly attemptedSourceVersion: string | null
    ) {
        super(translateGlobal('components.supporting.utils.previz.synchronize.project.48ce4e01'))
    }
}

function containsHistory(history: ProjectDocument['versions'], base: ProjectDocument['versions']) {
    return (
        base.length <= history.length &&
        base.every((entry, index) => assistantDigest(entry) === assistantDigest(history[index]))
    )
}

export async function synchronizeProject(
    snapshot: PrevizProject,
    guard: () => void,
    onProgress: (message: string) => void = () => {}
) {
    const api = createPrevizWorkspaceApi(),
        projectId = snapshot.remoteWorkspaceId
    if (!projectId) throw new Error(translateGlobal('components.supporting.utils.previz.synchronize.project.30b36eac'))
    guard()
    const metadata = await api.detail(projectId, true)
    guard()
    if (metadata.accessRole === 'VIEWER')
        throw new Error(translateGlobal('components.supporting.utils.previz.synchronize.project.a81a1ac1'))
    const current = await api.documentCurrent(projectId)
    guard()
    if (snapshot.remoteSourceVersion !== undefined && snapshot.remoteSourceVersion !== current.currentSourceVersion)
        throw new PrevizSourceHeadChangedError(projectId, snapshot.remoteSourceVersion)
    const document = await packProjectDocument(snapshot, projectId, api, guard, onProgress)
    guard()
    let version = current.documentVersion
    let versions: PrevizProject['versions'] | undefined
    let write = true
    if (version !== (snapshot.remoteDocumentVersion ?? null)) {
        if (!version)
            throw new Error(translateGlobal('components.supporting.utils.previz.synchronize.project.4e079334'))
        const existing = await api.documentRead(projectId, version)
        guard()
        write = assistantDigest(existing.document) !== assistantDigest(document)
        if (write) {
            const conflict = () =>
                new Error(translateGlobal('components.supporting.utils.previz.synchronize.project.93410a15'))
            if (!snapshot.remoteDocumentVersion) throw conflict()
            const linked = await api.documentRead(projectId, snapshot.remoteDocumentVersion)
            guard()
            const head = existing.document as ProjectDocument
            const base = linked.document as ProjectDocument
            const {versions: localHistory, ...localScene} = document
            const {versions: remoteHistory, ...remoteScene} = head
            const {versions: baseHistory, ...baseScene} = base
            const historyOnly =
                existing.sourceVersion === linked.sourceVersion &&
                assistantDigest(remoteScene) === assistantDigest(baseScene) &&
                containsHistory(remoteHistory, baseHistory)
            if (!historyOnly) throw conflict()
            if (!containsHistory(localHistory, remoteHistory)) {
                if (
                    !containsHistory(remoteHistory, localHistory) ||
                    assistantDigest(remoteScene) !== assistantDigest(localScene)
                )
                    throw conflict()
                versions = (await unpackProjectDocument(head, projectId, api, guard, onProgress, snapshot.scene.assets))
                    .versions
                write = false
            }
        }
    }
    if (write) {
        const saved = await api.documentSave(projectId, version, current.currentSourceVersion, document)
        guard()
        version = saved.documentVersion
    }
    return {
        remoteWorkspaceId: projectId,
        remoteRole: metadata.accessRole,
        remoteDocumentVersion: version ?? undefined,
        remoteSourceVersion: current.currentSourceVersion,
        ...(versions ? {versions} : {})
    }
}
