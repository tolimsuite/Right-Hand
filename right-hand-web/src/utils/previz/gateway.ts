import {translate as translateGlobal} from '@/locales'
import {matchLocalizedPattern, matchesLocalizedPattern} from '@/utils/localized-text-match'
import {digestSha256Hex} from '../sha256';
import type {
    PrevizAgentRequest,
    PrevizCandidate,
    PrevizCommand,
    PrevizDeliveryRequest,
    PrevizGateway,
    PrevizProject,
    PrevizSaveRequest,
    PrevizWorkingCopyStore,
} from "@/types/previz";
import {copy, createNode, createScene, resizeDuration, uid, validateScene,} from "./core";

export class PrevizConflictError extends Error {
    constructor() {
        super(translateGlobal('components.supporting.utils.previz.gateway.ec2b7761'));
        this.name = "PrevizConflictError";
    }
}

export const PREVIZ_BACKEND_CONTRACT = {
    status: "PROPOSED_NOT_CONNECTED",
    moduleCode: "PREVIZ",
    contextType: "PREVIZ_PROJECT",
    basePath: "/api/user/previz",
    assistantBasePath: "/api/user/assistant",
    project: [
        "space/current",
        "capabilities",
        "project/create",
        "project/page",
        "project/detail",
        "project/commands",
        "project/version/page",
        "project/version/restore",
        "project/remove",
    ],
    exports: ["export/quote", "export/create", "export/detail"],
    delivery: ["delivery/prepare", "delivery/commit", "delivery/detail"],
} as const;

type StoredProject = PrevizProject & { localAssetPool?: string[] };

function packProject(project: PrevizProject): StoredProject {
    const stored: StoredProject = copy(project),
        pool: string[] = [],
        indices = new Map<string, number>();
    for (const scene of [stored.scene, ...stored.versions.map((v) => v.scene)])
        for (const asset of scene.assets) {
            let index = indices.get(asset.dataUrl);
            if (index === undefined) {
                index = pool.length;
                pool.push(asset.dataUrl);
                indices.set(asset.dataUrl, index);
            }
            asset.dataUrl = `@asset:${index}`;
        }
    stored.localAssetPool = pool;
    return stored;
}

function unpackProject(value: StoredProject): PrevizProject {
    if (!value.localAssetPool) return value;
    for (const scene of [value.scene, ...value.versions.map((v) => v.scene)])
        for (const asset of scene.assets)
            if (asset.dataUrl.startsWith("@asset:")) {
                const source = value.localAssetPool[Number(asset.dataUrl.slice(7))];
                if (!source) throw new Error(translateGlobal('components.supporting.utils.previz.gateway.7d52ad6d'));
                asset.dataUrl = source;
            }
    delete value.localAssetPool;
    return value;
}

function openDb(owner: string): Promise<IDBDatabase> {
    return new Promise((resolve, reject) => {
        const req = indexedDB.open(`right_hand:previz_v3:${owner}`, 1);
        req.onupgradeneeded = () => {
            req.result.createObjectStore("projects", {keyPath: "id"});
            req.result.createObjectStore("receipts", {keyPath: "id"});
        };
        req.onsuccess = () => {
            req.result.onversionchange = () => req.result.close();
            resolve(req.result);
        };
        req.onerror = () =>
            reject(new Error(translateGlobal('components.supporting.utils.previz.gateway.dccb0cbf')));
        req.onblocked = () =>
            reject(new Error(translateGlobal('components.supporting.utils.previz.gateway.4e4c3b88')));
    });
}

async function read<T>(owner: string, store: string, id?: string): Promise<T> {
    const db = await openDb(owner);
    return new Promise((resolve, reject) => {
        const tx = db.transaction(store, "readonly"),
            req = id ? tx.objectStore(store).get(id) : tx.objectStore(store).getAll();
        let result: T;
        req.onsuccess = () => {
            result =
                store === "projects"
                    ? Array.isArray(req.result)
                        ? req.result.map(unpackProject)
                        : req.result
                            ? unpackProject(req.result)
                            : undefined
                    : req.result;
        };
        tx.oncomplete = () => {
            db.close();
            resolve(result);
        };
        tx.onabort = tx.onerror = () => {
            db.close();
            reject(tx.error ?? new Error(translateGlobal('components.supporting.utils.previz.gateway.d9d44893')));
        };
    });
}

async function write<T>(
    owner: string,
    action: (
        projects: IDBObjectStore,
        receipts: IDBObjectStore,
        done: (value: T) => void,
        abort: (error: Error) => void,
    ) => void,
): Promise<T> {
    const db = await openDb(owner);
    return new Promise((resolve, reject) => {
        const tx = db.transaction(["projects", "receipts"], "readwrite");
        let result: T;
        let failure: Error | undefined;
        tx.oncomplete = () => {
            db.close();
            resolve(result);
        };
        tx.onabort = tx.onerror = () => {
            db.close();
            reject(
                failure ??
                tx.error ??
                new Error(translateGlobal('components.supporting.utils.previz.gateway.919cea23')),
            );
        };
        try {
            action(
                tx.objectStore("projects"),
                tx.objectStore("receipts"),
                (value) => {
                    result = value;
                },
                (error) => {
                    failure = error;
                    tx.abort();
                },
            );
        } catch (error) {
            failure = error instanceof Error ? error : new Error(String(error));
            tx.abort();
        }
    });
}

export function createPrevizWorkingCopyStore(owner: string): PrevizWorkingCopyStore {
    return {
        list: async () =>
            (await read<PrevizProject[]>(owner, "projects")).sort((a, b) =>
                b.updatedAt.localeCompare(a.updatedAt),
            ),
        get: (id) => read(owner, "projects", id),
        create: async (project) => {
            validateScene(project.scene);
            return write(owner, (projects, _receipts, done, abort) => {
                const req = projects.get(project.id);
                req.onsuccess = () => {
                    if (req.result) {
                        abort(new Error(translateGlobal('components.supporting.utils.previz.gateway.28c511f3')));
                        return;
                    }
                    projects.add(packProject(project));
                    done(copy(project));
                };
            });
        },
        save: async ({
                         project,
                         expectedRevision,
                         operationId,
                         summary,
                     }: PrevizSaveRequest) => {
            validateScene(project.scene);
            const fingerprint = await digestSha256Hex(
                new TextEncoder().encode(JSON.stringify({project, expectedRevision})),
            );
            return write(owner, (projects, receipts, done, abort) => {
                const receipt = receipts.get(operationId);
                receipt.onsuccess = () => {
                    if (receipt.result) {
                        if (
                            receipt.result.projectId !== project.id ||
                            receipt.result.fingerprint !== fingerprint
                        ) {
                            abort(new Error(translateGlobal('components.supporting.utils.previz.gateway.162ee9ac')));
                            return;
                        }
                        const existing = projects.get(project.id);
                        existing.onsuccess = () => {
                            if (!existing.result) abort(new Error(translateGlobal('components.supporting.utils.previz.gateway.ab0d17ba')));
                            else done(unpackProject(existing.result));
                        };
                        return;
                    }
                    const current = projects.get(project.id);
                    current.onsuccess = () => {
                        if (!current.result) {
                            abort(new Error(translateGlobal('components.supporting.utils.previz.gateway.e05c142a')));
                            return;
                        }
                        if (current.result.revision !== expectedRevision) {
                            abort(new PrevizConflictError());
                            return;
                        }
                        const previous = unpackProject(current.result);
                        const next = copy(project),
                            changed =
                                JSON.stringify(next.scene) !== JSON.stringify(previous.scene);
                        next.revision = expectedRevision + 1;
                        next.updatedAt = new Date().toISOString();
                        next.versionId = changed ? uid() : previous.versionId;
                        next.versions = previous.versions;
                        if (changed)
                            next.versions = [
                                ...next.versions,
                                {
                                    id: previous.versionId,
                                    revision: previous.revision,
                                    createdAt: previous.updatedAt,
                                    summary: summary || translateGlobal('components.supporting.utils.previz.gateway.f935371b'),
                                    scene: previous.scene,
                                },
                            ].slice(-20);
                        projects.put(packProject(next));
                        receipts.put({
                            id: operationId,
                            projectId: project.id,
                            fingerprint,
                            revision: next.revision,
                            createdAt: next.updatedAt,
                        });
                        done(next);
                        const savedReceipts = receipts.getAll();
                        savedReceipts.onsuccess = () => {
                            const rows = savedReceipts.result
                                .filter((r) => typeof r.fingerprint === "string")
                                .sort((a, b) =>
                                    (a.createdAt ?? "").localeCompare(b.createdAt ?? ""),
                                );
                            if (rows.length > 1000)
                                rows
                                    .slice(0, rows.length - 1000)
                                    .forEach((r) => receipts.delete(r.id));
                        };
                    };
                };
            });
        },
        remove: (id, expectedRevision) =>
            write(owner, (projects, _receipts, done, abort) => {
                const req = projects.get(id);
                req.onsuccess = () => {
                    if (req.result && req.result.revision !== expectedRevision) {
                        abort(new PrevizConflictError());
                        return;
                    }
                    projects.delete(id);
                    done(undefined);
                };
            }),
    };
}

export function createMockPrevizGateway(owner: string): PrevizGateway {
    return {
        ...createPrevizWorkingCopyStore(owner),
        capabilities: {
            mode: "mock",
            models: [{
                code: "mock-previz-v1",
                name: translateGlobal('components.supporting.utils.previz.gateway.e9817d1e')
            }],
            cloudSave: false,
            officialExport: false,
            delivery: false,
            reason: translateGlobal('components.supporting.utils.previz.gateway.f8403c08'),
        },
        generate: mockGenerate,
        deliver: (request: PrevizDeliveryRequest) =>
            write(owner, (projects, receipts, done, abort) => {
                const current = projects.get(request.projectId);
                current.onsuccess = () => {
                    if (
                        !current.result ||
                        current.result.versionId !== request.versionId
                    ) {
                        abort(new Error(translateGlobal('components.supporting.utils.previz.gateway.33a73a2c')));
                        return;
                    }
                    if (
                        request.target.kind === "CANVAS" &&
                        !request.target.workspaceId?.trim()
                    ) {
                        abort(new Error(translateGlobal('components.supporting.utils.previz.gateway.a9902432')));
                        return;
                    }
                    if (
                        request.target.kind === "FLOW" &&
                        (!request.target.projectId?.trim() ||
                            !request.target.episodeId?.trim() ||
                            !request.target.storyboardId?.trim())
                    ) {
                        abort(new Error(translateGlobal('components.supporting.utils.previz.gateway.d5fe1ca3')));
                        return;
                    }
                    const receipt = receipts.get(request.operationId);
                    receipt.onsuccess = () => {
                        const fingerprint = JSON.stringify(request);
                        if (receipt.result) {
                            if (receipt.result.fingerprint !== fingerprint) {
                                abort(new Error(translateGlobal('components.supporting.utils.previz.gateway.b41da26e')));
                                return;
                            }
                            done(receipt.result.result);
                            return;
                        }
                        const result = {id: uid(), status: "SIMULATED" as const};
                        receipts.put({id: request.operationId, fingerprint, result});
                        done(result);
                    };
                };
            }),
    };
}

function delay(ms: number, signal: AbortSignal) {
    return new Promise<void>((resolve, reject) => {
        const abort = () => {
            clearTimeout(timer);
            reject(new DOMException(translateGlobal('components.supporting.utils.previz.gateway.25ede959'), "AbortError"));
        };
        const timer = setTimeout(() => {
            signal.removeEventListener("abort", abort);
            resolve();
        }, ms);
        if (signal.aborted) abort();
        else signal.addEventListener("abort", abort, {once: true});
    });
}

export async function mockGenerate(
    request: PrevizAgentRequest,
    signal: AbortSignal,
    stage: (stage: string) => void,
): Promise<PrevizCandidate> {
    const prompt = request.prompt.trim();
    if (!prompt || prompt.length > 4000) throw new Error(translateGlobal('components.supporting.utils.previz.gateway.fe73126c'));
    validateScene(request.scene);
    for (const text of [
        translateGlobal('components.supporting.utils.previz.gateway.1a7070c3'),
        translateGlobal('components.supporting.utils.previz.gateway.6e5c9a60'),
        translateGlobal('components.supporting.utils.previz.gateway.ae6bacf7'),
    ]) {
        stage(text);
        await delay(420, signal);
    }
    if (matchesLocalizedPattern(prompt, 'components.utils.match.previz.simulate_failure', 'i'))
        throw new Error(translateGlobal('components.supporting.utils.previz.gateway.d1d32ecb'));
    const commands: PrevizCommand[] = [],
        scene = request.scene;
    const selected = scene.nodes.filter(
        (n) => request.selectedObjectIds.includes(n.id) && !n.locked,
    );
    const target =
        selected[0] ?? scene.nodes.find((n) => n.kind === "ACTOR" && !n.locked);
    let summary = "";
    if (
        matchesLocalizedPattern(prompt, 'components.utils.match.previz.create_scene', 'i') ||
        scene.nodes.every((n) => ["PLANE", "CAMERA", "LIGHT"].includes(n.kind))
    ) {
        const next = createScene(
            matchesLocalizedPattern(prompt, 'components.utils.match.previz.chase', 'i')
                ? "chase"
                : matchesLocalizedPattern(prompt, 'components.utils.match.previz.street', 'i')
                    ? "street"
                    : "meeting",
        );
        next.aspectRatio = scene.aspectRatio;
        next.assets = copy(scene.assets);
        const seconds = matchLocalizedPattern(prompt, 'components.utils.match.previz.seconds', 'i');
        if (seconds)
            commands.push(
                resizeDuration(
                    next,
                    Math.min(1800, Math.max(30, Number(seconds[1]) * 30)),
                ),
            );
        else commands.push({type: "scene.replace", scene: next});
        summary =
            translateGlobal('components.supporting.utils.previz.gateway.1770fc1f');
    } else if (matchesLocalizedPattern(prompt, 'components.utils.match.previz.environment', 'i')) {
        const preset = matchesLocalizedPattern(prompt, 'components.utils.match.previz.night', 'i') ? "night" : "day";
        commands.push({
            type: "scene.settings",
            patch: {
                environment: {
                    ...scene.environment,
                    presetCode: preset,
                    background: preset === "night" ? "#17202e" : "#56616b",
                    exposure: preset === "night" ? 0.7 : 1.3,
                },
            },
        });
        summary = translateGlobal('components.supporting.utils.previz.gateway.9809ab50');
    } else if (matchesLocalizedPattern(prompt, 'components.utils.match.previz.duration', 'i')) {
        const seconds = matchLocalizedPattern(prompt, 'components.utils.match.previz.seconds', 'i');
        if (!seconds)
            throw new Error(translateGlobal('components.supporting.utils.previz.gateway.1bedd86c'));
        if (+seconds[1] < 1 || +seconds[1] > 60)
            throw new Error(translateGlobal('components.supporting.utils.previz.gateway.5236153f'));
        commands.push(resizeDuration(scene, +seconds[1] * 30));
        summary = translateGlobal('components.supporting.utils.previz.gateway.4def6803');
    } else if (matchesLocalizedPattern(prompt, 'components.utils.match.previz.add', 'i')) {
        const kind = matchesLocalizedPattern(prompt, 'components.utils.match.previz.chair', 'i')
            ? "CHAIR"
            : matchesLocalizedPattern(prompt, 'components.utils.match.previz.tree', 'i')
                ? "TREE"
                : matchesLocalizedPattern(prompt, 'components.utils.match.previz.actor', 'i')
                    ? "ACTOR"
                    : matchesLocalizedPattern(prompt, 'components.utils.match.previz.camera', 'i')
                        ? "CAMERA"
                        : "TABLE";
        const node = createNode(kind);
        if (kind === "CAMERA") {
            const source =
                selected.find((n) => n.kind === "CAMERA") ??
                scene.nodes.find(
                    (n) =>
                        n.id ===
                        (
                            scene.shots.find((s) => request.selectedShotIds.includes(s.id)) ??
                            scene.shots[0]
                        ).cameraId,
                )!;
            node.localTransform = copy(source.localTransform);
            node.camera = copy(source.camera);
            node.parentId = source.parentId;
        } else
            node.localTransform.position[0] +=
                scene.nodes.filter((n) => n.kind === kind).length * 1.5;
        commands.push({type: "node.add", node});
        summary = translateGlobal('components.supporting.utils.previz.gateway.5f02f5c9', {p0: (node.name) ?? ''});
    } else if (matchesLocalizedPattern(prompt, 'components.utils.match.previz.delete', 'i')) {
        if (!selected.length) throw new Error(translateGlobal('components.supporting.utils.previz.gateway.c20e05ce'));
        selected.forEach((n) => commands.push({type: "node.remove", id: n.id}));
        summary = translateGlobal('components.supporting.utils.previz.gateway.dda519dc');
    } else if (matchesLocalizedPattern(prompt, 'components.utils.match.previz.camera_focus', 'i')) {
        const camera =
            selected.find((n) => n.kind === "CAMERA") ??
            scene.nodes.find(
                (n) =>
                    n.id ===
                    scene.shots.find((s) => request.selectedShotIds.includes(s.id))
                        ?.cameraId,
            ) ??
            scene.nodes.find((n) => n.kind === "CAMERA")!;
        commands.push({
            type: "node.update",
            id: camera.id,
            patch: {
                camera: {...camera.camera!, fov: matchesLocalizedPattern(prompt, 'components.utils.match.previz.wide', 'i') ? 65 : 30},
            },
        });
        summary = translateGlobal('components.supporting.utils.previz.gateway.81dd8fc1', {p0: (camera.name) ?? ''});
    } else if (
        target &&
        matchesLocalizedPattern(prompt, 'components.utils.match.previz.action_any', 'i')
    ) {
        if (matchesLocalizedPattern(prompt, 'components.utils.match.previz.action', 'i'))
            commands.push({
                type: "node.update",
                id: target.id,
                patch: {
                    action: matchesLocalizedPattern(prompt, 'components.utils.match.previz.run', 'i')
                        ? "run"
                        : matchesLocalizedPattern(prompt, 'components.utils.match.previz.wave', 'i')
                            ? "wave"
                            : matchesLocalizedPattern(prompt, 'components.utils.match.previz.sit', 'i')
                                ? "sit"
                                : matchesLocalizedPattern(prompt, 'components.utils.match.previz.stop', 'i')
                                    ? "idle"
                                    : "walk",
                },
            });
        if (matchesLocalizedPattern(prompt, 'components.utils.match.previz.move_any', 'i')) {
            const position = [...target.localTransform.position] as [
                    number,
                    number,
                    number,
                ],
                amount = Number(matchLocalizedPattern(prompt, 'components.utils.match.previz.meters', 'i')?.[1] ?? 1);
            if (matchesLocalizedPattern(prompt, 'components.utils.match.previz.left', 'i')) position[0] -= amount;
            if (matchesLocalizedPattern(prompt, 'components.utils.match.previz.right', 'i')) position[0] += amount;
            if (matchesLocalizedPattern(prompt, 'components.utils.match.previz.forward', 'i')) position[2] += amount;
            if (matchesLocalizedPattern(prompt, 'components.utils.match.previz.back', 'i')) position[2] -= amount;
            commands.push({
                type: "node.update",
                id: target.id,
                patch: {localTransform: {...target.localTransform, position}},
            });
            const timeline = copy(scene.timeline),
                old = target.localTransform.position;
            for (const track of timeline.tracks.filter(
                (t) => t.nodeId === target.id && t.channel === "position",
            ))
                track.keys.forEach((k) => {
                    k.value = k.value.map((v, i) => v + position[i] - old[i]) as [
                        number,
                        number,
                        number,
                    ];
                });
            commands.push({type: "timeline.replace", timeline, shots: scene.shots});
        }
        if (matchesLocalizedPattern(prompt, 'components.utils.match.previz.color', 'i'))
            commands.push({
                type: "node.update",
                id: target.id,
                patch: {
                    color: matchesLocalizedPattern(prompt, 'components.utils.match.previz.red', 'i')
                        ? "#d89d91"
                        : matchesLocalizedPattern(prompt, 'components.utils.match.previz.blue', 'i')
                            ? "#8baac4"
                            : "#d5c5a1",
                },
            });
        summary = translateGlobal('components.supporting.utils.previz.gateway.53802683', {p0: (target.name) ?? ''});
    } else
        throw new Error(
            translateGlobal('components.supporting.utils.previz.gateway.5d575dec'),
        );
    return {
        id: request.clientRequestId,
        baseVersionId: request.baseVersionId,
        commands,
        summary,
    };
}
