import {translate as translateGlobal} from '@/locales'
import type {PrevizProject} from '@/types/previz';
import {createPrevizWorkspaceApi} from './remote-workspace';
import {createProject} from './core';
import {packProjectDocument, unpackProjectDocument} from './project-document';
import {assistantDigest} from '@/utils/assistant/assistant-request-coordinator';

export async function createServerProject(project: PrevizProject, guard: () => void): Promise<PrevizProject> {
    const api = createPrevizWorkspaceApi();
    guard();
    const metadata = await api.create(project.title, `previz-local-${project.id}`);
    guard();
    const document = await packProjectDocument(project, metadata.id, api, guard, () => {
    });
    guard();
    const current = await api.documentCurrent(metadata.id);
    guard();
    let version = current.documentVersion;
    if (version) {
        const existing = await api.documentRead(metadata.id, version);
        guard();
        if (assistantDigest(existing.document) !== assistantDigest(document)) throw new Error(translateGlobal('components.supporting.utils.previz.create.server.project.83a57e23'));
    } else {
        if (current.currentSourceVersion) throw new Error(translateGlobal('components.supporting.utils.previz.create.server.project.46895593'));
        const saved = await api.documentSave(metadata.id, null, null, document);
        guard();
        version = saved.documentVersion;
    }
    return {
        ...project,
        remoteWorkspaceId: metadata.id,
        remoteDocumentVersion: version,
        remoteSourceVersion: current.currentSourceVersion,
        remoteRole: metadata.accessRole ?? 'OWNER'
    };
}

export async function readServerProject(projectId: string, guard: () => void): Promise<PrevizProject> {
    const api = createPrevizWorkspaceApi();
    const metadata = await api.detail(projectId);
    guard();
    const head = await api.documentCurrent(projectId);
    guard();
    let project = createProject(metadata.title);
    if (head.documentVersion) {
        const result = await api.documentRead(projectId, head.documentVersion);
        guard();
        const content = await unpackProjectDocument(result.document, projectId, api, guard, () => {
        });
        guard();
        project = {
            ...project, ...content,
            remoteDocumentVersion: result.documentVersion,
            remoteSourceVersion: result.sourceVersion
        };
    }
    return {...project, remoteWorkspaceId: projectId, remoteRole: metadata.accessRole};
}
