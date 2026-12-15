"use client";
import {useTranslation} from '@/locales'
import {RightOutlined} from "@ant-design/icons";
import {type ReactNode, useMemo} from "react";

import type {PrevizCommand, PrevizNode, PrevizScene, Vec3,} from '@/types/previz';
import {copy, nodeAt, PREVIZ_KINDS, setKey, uid} from '@/utils/previz/core';
import {Choice, NumberField} from "./previz-controls";
import {PrevizGlbObjectInspector} from "./previz-glb-object-inspector";
import {PrevizKeyframeAction} from './previz-keyframe-action';
import './previz-inspector-styles';
import {cameraChoices, nativeCameraOwner} from '@/utils/previz/native-cameras';
import {Euler, Matrix4, Quaternion, Vector3} from "three";

function PropertyGroup({title, children, open = false}: { title: string; children: ReactNode; open?: boolean }) {
    useTranslation()
    return <details className="pv-property-group" open={open}>
        <summary><span className="pv-property-group__title">{title}</span><span className="pv-property-group__toggle"
                                                                                aria-hidden="true"><RightOutlined/></span>
        </summary>
        <div className="pv-property-group__body">{children}</div>
    </details>;
}

function worldPosition(scene: PrevizScene, id: string, frame: number) {
    const matrix = new Matrix4();
    const chain: PrevizNode[] = [];
    let current = scene.nodes.find((n) => n.id === id);
    while (current) {
        chain.unshift(current);
        current = scene.nodes.find((n) => n.id === current!.parentId);
    }
    for (const node of chain) {
        const t = nodeAt(scene, node, frame).localTransform;
        matrix.multiply(
            new Matrix4().compose(
                new Vector3(...t.position),
                new Quaternion().setFromEuler(new Euler(...t.rotation)),
                new Vector3(...t.scale),
            ),
        );
    }
    return new Vector3().setFromMatrixPosition(matrix);
}

export function PrevizInspector({
                                    scene,
                                    selectedId,
                                    selectedObjectId,
                                    onSelectObject,
                                    selectedShotId,
                                    frame,
                                    execute,
                                    onSelect,
                                    onShot,
                                    onCreateCamera,
                                    onEnterCamera,
                                    getCameraSnapshot,
                                    followCameraControl,
                                }: {
    scene: PrevizScene;
    selectedId: string;
    selectedObjectId?: string;
    onSelectObject?: (id?: string) => void;
    selectedShotId: string;
    frame: number;
    execute: (commands: PrevizCommand[]) => void;
    onSelect: (id: string) => void;
    onShot: (id: string) => void;
    onCreateCamera: (shotId: string) => void;
    onEnterCamera: (cameraId: string) => void;
    followCameraControl?: ReactNode;
    getCameraSnapshot: (
        id: string,
    ) => Pick<PrevizNode, "localTransform" | "camera"> | undefined;
}) {
    const translate = useTranslation()
    const node = scene.nodes.find((n) => n.id === selectedId),
        shot = scene.shots.find((s) => s.id === selectedShotId);
    const followSubjects = useMemo(() => {
        const byId = new Map(scene.nodes.map((n) => [n.id, n]));
        return scene.nodes.filter((n) => {
            if (["CAMERA", "LIGHT", "PLANE"].includes(n.kind)) return false;
            let ancestor: PrevizNode | undefined = n;
            while (ancestor) {
                if (ancestor.id === selectedId) return false;
                ancestor = ancestor.parentId ? byId.get(ancestor.parentId) : undefined;
            }
            return true;
        });
    }, [scene.nodes, selectedId]);
    const update = (patch: Partial<Omit<PrevizNode, "id">>) => {
        if (!node) return;
        const commands: PrevizCommand[] = [
            {type: "node.update", id: node.id, patch},
        ];
        if (
            node.camera &&
            patch.localTransform &&
            scene.timeline.tracks.some(
                (t) => t.nodeId === node.id && t.channel === "position",
            )
        )
            commands.push(
                setKey(
                    scene,
                    node.id,
                    "position",
                    frame,
                    patch.localTransform.position,
                ),
            );
        execute(commands);
    };
    const updateShot = (patch: Partial<typeof shot>) => {
        if (!shot) return;
        execute([
            {
                type: "timeline.replace",
                timeline: scene.timeline,
                shots: scene.shots.map((s) =>
                    s.id === shot.id ? {...s, ...patch} : s,
                ),
            },
        ]);
    };
    const changeBoundary = (value: number) => {
        if (!shot) return;
        const index = scene.shots.indexOf(shot),
            next = scene.shots[index + 1];
        if (!next) return;
        const end = Math.round(value * 30);
        if (end <= shot.startFrame || end >= next.endFrameExclusive) return;
        const shots = copy(scene.shots);
        shots[index].endFrameExclusive = end;
        shots[index + 1].startFrame = end;
        execute([{type: "timeline.replace", timeline: scene.timeline, shots}]);
    };
    const vector = (
        channel: "position" | "rotation" | "scale" | "target",
        label: string,
    ) => {
        if (!node) return null;
        const evaluated = nodeAt(scene, node, frame),
            value =
                channel === "target"
                    ? evaluated.camera!.target
                    : evaluated.localTransform[channel];
        const animated = scene.timeline.tracks.some(
            (t) => t.nodeId === node.id && !t.objectId && t.channel === channel,
        );
        if (node.camera?.followPosition && channel === "position") return null;
        if (node.camera && (channel === "rotation" || channel === "scale"))
            return null;
        return (
            <div className="pv-property">
                <div className="pv-property-label">
          <span>
            {label}
              {animated ? translate('components.previz.previz.inspector.b99f2b55') : ""}
          </span>
                    <PrevizKeyframeAction label={label}
                                          disabled={node.locked}
                                          onClick={() =>
                                              execute([setKey(scene, node.id, channel, frame, value)])
                                          }
                    />
                </div>
                <div className="pv-vector">
                    {(["X", "Y", "Z"] as const).map((axis, i) => (
                        <NumberField
                            key={axis}
                            label={`${label} ${axis}`}
                            value={
                                channel === "rotation" ? (value[i] * 180) / Math.PI : value[i]
                            }
                            min={channel === "scale" ? 0.01 : -1000}
                            max={channel === "scale" ? 100 : 1000}
                            step={channel === "rotation" ? 1 : 0.1}
                            onChange={(v) => {
                                const next = [...value] as Vec3;
                                next[i] = channel === "rotation" ? (v * Math.PI) / 180 : v;
                                if (animated)
                                    execute([setKey(scene, node.id, channel, frame, next)]);
                                else if (channel === "target")
                                    update({camera: {...node.camera!, target: next}});
                                else
                                    update({
                                        localTransform: {...node.localTransform, [channel]: next},
                                    });
                            }}
                        />
                    ))}
                </div>
            </div>
        );
    };
    return (
        <div className="pv-inspector">
            {node ? (
                <>
                    <div className="pv-section-heading">
                        <span>{translate('components.previz.previz.inspector.282de479')}</span>
                        <small>{PREVIZ_KINDS[node.kind]}</small>
                    </div>
                    <label className="pv-field">
                        {selectedObjectId ? translate('components.previz.previz.inspector.aff375b5') : translate('components.previz.previz.inspector.3831768b')}
                        <input
                            aria-label={translate('components.previz.previz.inspector.b4ceb6bc')}
                            maxLength={120}
                            value={node.name}
                            disabled={node.locked || Boolean(selectedObjectId)}
                            onChange={(e) => update({name: e.target.value})}
                        />
                    </label>
                    {followCameraControl}
                    <fieldset disabled={node.locked}>
                        <legend
                            className="pv-sr-only">{translate('components.previz.previz.inspector.81ce43d8')}</legend>
                        {node.kind === "GLB" ? <PrevizGlbObjectInspector key={node.id} node={node}
                                                                         asset={scene.assets.find(asset => asset.id === node.assetId)}
                                                                         update={update} selectedId={selectedObjectId}
                                                                         onSelect={onSelectObject} scene={scene}
                                                                         frame={frame} execute={execute}/> : null}
                        <PropertyGroup key={`transform:${node.id}:${selectedObjectId || ""}`}
                                       title={selectedObjectId ? translate('components.previz.previz.inspector.c16cad50') : translate('components.previz.previz.inspector.14bf480b')}
                                       open={!selectedObjectId}>
                            {vector("position", translate('components.previz.previz.inspector.5df35eaf'))}
                            {node.kind !== "CAMERA" ? vector("rotation", translate('components.previz.previz.inspector.574513bc')) : null}
                            {node.kind !== "CAMERA" && node.kind !== "LIGHT"
                                ? vector("scale", translate('components.previz.previz.inspector.36701c52'))
                                : null}
                        </PropertyGroup>
                        <PropertyGroup key={`appearance:${node.id}`}
                                       title={node.kind === "ACTOR" ? translate('components.previz.previz.inspector.fe5eceaf') : translate('components.previz.previz.inspector.d886262b')}>
                            <label className="pv-color-field">
                                {translate('components.previz.previz.inspector.f4c782f2')}<input
                                type="color"
                                aria-label={translate('components.previz.previz.inspector.f4c782f2')}
                                value={node.color}
                                onChange={(e) => update({color: e.target.value})}
                            />
                            </label>
                            {node.kind === "ACTOR" ? (
                                <>
                                    <div className="pv-property">

                                        <Choice showLabel
                                                label={translate('components.previz.previz.inspector.af1a3069')}
                                                value={node.action ?? "idle"}
                                                items={[
                                                    {
                                                        key: "idle",
                                                        label: translate('components.previz.previz.inspector.62ef7b38')
                                                    },
                                                    {
                                                        key: "walk",
                                                        label: translate('components.previz.previz.inspector.8cbfa18c')
                                                    },
                                                    {
                                                        key: "run",
                                                        label: translate('components.previz.previz.inspector.52c24a5f')
                                                    },
                                                    {
                                                        key: "wave",
                                                        label: translate('components.previz.previz.inspector.f54cafe9')
                                                    },
                                                    {
                                                        key: "sit",
                                                        label: translate('components.previz.previz.inspector.36058464')
                                                    },
                                                ]}
                                                onChange={(action) =>
                                                    update({action: action as PrevizNode["action"]})
                                                }
                                        />
                                    </div>
                                    <button
                                        className="pv-secondary pv-wide"
                                        onClick={() => {
                                            const p = [...node.localTransform.position] as Vec3,
                                                end = [...p] as Vec3;
                                            end[0] += Math.sin(node.localTransform.rotation[1]) * 3;
                                            end[2] += Math.cos(node.localTransform.rotation[1]) * 3;
                                            const timeline = copy(scene.timeline);
                                            timeline.tracks = timeline.tracks.filter(
                                                (t) =>
                                                    !(t.nodeId === node.id && t.channel === "position"),
                                            );
                                            timeline.tracks.push({
                                                id: uid(),
                                                nodeId: node.id,
                                                channel: "position",
                                                interpolation: "linear",
                                                keys: [
                                                    {frame: 0, value: p},
                                                    {frame: scene.timeline.frameCount - 1, value: end},
                                                ],
                                            });
                                            execute([
                                                {
                                                    type: "node.update",
                                                    id: node.id,
                                                    patch: {action: "walk"},
                                                },
                                                {
                                                    type: "timeline.replace",
                                                    timeline,
                                                    shots: scene.shots,
                                                },
                                            ]);
                                        }}
                                    >
                                        {translate('components.previz.previz.inspector.5ca686b1')}</button>
                                    <Choice showLabel
                                            label={translate('components.previz.previz.inspector.569240d6')}
                                            value={node.motionFacing ?? "path"}
                                            items={[
                                                {
                                                    key: "path",
                                                    label: translate('components.previz.previz.inspector.5ee40ba5')
                                                },
                                                {
                                                    key: "manual",
                                                    label: translate('components.previz.previz.inspector.d8234216')
                                                },
                                            ]}
                                            onChange={(value) =>
                                                update({motionFacing: value as "path" | "manual"})
                                            }
                                    />
                                    <p className="pv-help">
                                        {translate('components.previz.previz.inspector.fd4bbc02')}</p>
                                </>
                            ) : null}
                        </PropertyGroup>
                        {node.camera ? (
                            <PropertyGroup key={`camera:${node.id}`}
                                           title={translate('components.previz.previz.inspector.4b0f1932')} open>
                                {node.camera.projection === "orthographic" ?
                                    <NumberField label={translate('components.previz.previz.inspector.be34dd47')}
                                                 value={node.camera.orthoHeight!} min={0.01} max={1000000} step={0.1}
                                                 onChange={orthoHeight => update({
                                                     camera: {
                                                         ...node.camera!,
                                                         orthoHeight
                                                     }
                                                 })}/> : <NumberField
                                        label={translate('components.previz.previz.inspector.4138bae7')}
                                        value={node.camera.fov}
                                        min={1}
                                        max={179}
                                        step={1}
                                        onChange={(fov) =>
                                            update({camera: {...node.camera!, fov}})
                                        }
                                    />}
                                <NumberField label={translate('components.previz.previz.inspector.6833b833')}
                                             value={(node.camera.roll || 0) * 180 / Math.PI} min={-180} max={180}
                                             step={1}
                                             onChange={roll => update({
                                                 camera: {
                                                     ...node.camera!,
                                                     roll: roll * Math.PI / 180
                                                 }
                                             })}/>
                                <Choice showLabel
                                        label={translate('components.previz.previz.inspector.935657c4')}
                                        value={node.camera.followNodeId ?? "fixed"}
                                        items={[
                                            {
                                                key: "fixed",
                                                label: translate('components.previz.previz.inspector.094d8fb2')
                                            },
                                            ...followSubjects.map((n) => ({
                                                key: n.id,
                                                label: translate('components.previz.previz.inspector.1766936d', {p0: (n.name) ?? ''}),
                                            })),
                                        ]}
                                        onChange={(id) => {
                                            const snapshot = getCameraSnapshot(node.id);
                                            update({
                                                localTransform:
                                                    snapshot?.localTransform ?? node.localTransform,
                                                camera: {
                                                    ...node.camera!,
                                                    target: snapshot?.camera?.target ?? node.camera!.target,
                                                    followNodeId: id === "fixed" ? undefined : id,
                                                    followPosition: false,
                                                    followOffset: undefined,
                                                },
                                            });
                                        }}
                                />
                                {node.camera.followNodeId ? (
                                    <>
                                        <label className="pv-checkbox">
                                            <input
                                                type="checkbox"
                                                aria-label={translate('components.previz.previz.inspector.9dd2bbd8')}
                                                checked={Boolean(node.camera.followPosition)}
                                                onChange={(e) => {
                                                    const offset = worldPosition(
                                                        scene,
                                                        node.id,
                                                        frame,
                                                    ).sub(
                                                        worldPosition(
                                                            scene,
                                                            node.camera!.followNodeId!,
                                                            frame,
                                                        ),
                                                    );
                                                    const snapshot = !e.target.checked
                                                        ? getCameraSnapshot(node.id)
                                                        : undefined;
                                                    update({
                                                        ...(snapshot
                                                            ? {localTransform: snapshot.localTransform}
                                                            : {}),
                                                        camera: {
                                                            ...node.camera!,
                                                            followPosition: e.target.checked,
                                                            followOffset: e.target.checked
                                                                ? (offset.toArray() as Vec3)
                                                                : undefined,
                                                        },
                                                    });
                                                }}
                                            />{' '}{translate('components.previz.previz.inspector.fa450aa5')}</label>
                                        {node.camera.followPosition && node.camera.followOffset ? (
                                            <div className="pv-property">
                                                <div className="pv-property-label">
                                                    {translate('components.previz.previz.inspector.b2647df6')}</div>
                                                <div className="pv-vector">
                                                    {(["X", "Y", "Z"] as const).map((axis, i) => (
                                                        <NumberField
                                                            key={axis}
                                                            label={translate('components.previz.previz.inspector.798f238a', {p0: (axis) ?? ''})}
                                                            value={node.camera!.followOffset![i]}
                                                            min={-1000}
                                                            max={1000}
                                                            step={0.1}
                                                            onChange={(v) => {
                                                                const offset = [
                                                                    ...node.camera!.followOffset!,
                                                                ] as Vec3;
                                                                offset[i] = v;
                                                                update({
                                                                    camera: {
                                                                        ...node.camera!,
                                                                        followOffset: offset,
                                                                    },
                                                                });
                                                            }}
                                                        />
                                                    ))}
                                                </div>
                                            </div>
                                        ) : null}
                                        <p className="pv-help">
                                            {translate('components.previz.previz.inspector.a4a0ba6b')}</p>
                                    </>
                                ) : (
                                    vector("target", translate('components.previz.previz.inspector.45a7aaaf'))
                                )}
                                <button
                                    className="pv-secondary pv-wide"
                                    onClick={() => onEnterCamera(node.id)}
                                >
                                    {translate('components.previz.previz.inspector.1474071a')}</button>
                            </PropertyGroup>
                        ) : null}
                        {node.light ? (
                            <>
                                <Choice showLabel
                                        label={translate('components.previz.previz.inspector.91e9b303')}
                                        value={node.light.kind}
                                        items={[
                                            {
                                                key: "directional",
                                                label: translate('components.previz.previz.inspector.2d79b804')
                                            },
                                            {
                                                key: "point",
                                                label: translate('components.previz.previz.inspector.be548c6d')
                                            },
                                            {
                                                key: "spot",
                                                label: translate('components.previz.previz.inspector.fa611210')
                                            },
                                        ]}
                                        onChange={(kind) =>
                                            update({
                                                light: {
                                                    ...node.light!,
                                                    kind: kind as "directional" | "point" | "spot",
                                                },
                                            })
                                        }
                                />
                                <NumberField
                                    label={translate('components.previz.previz.inspector.690bf687')}
                                    value={node.light.intensity}
                                    min={0}
                                    max={20}
                                    onChange={(intensity) =>
                                        update({light: {...node.light!, intensity}})
                                    }
                                />
                            </>
                        ) : null}
                        <PropertyGroup key={`hierarchy:${node.id}`}
                                       title={translate('components.previz.previz.inspector.a522d513')}>
                            <div className="pv-field">
                                <Choice showLabel
                                        label={translate('components.previz.previz.inspector.7793cfc7')}
                                        value={node.parentId ?? "root"}
                                        items={[
                                            {
                                                key: "root",
                                                label: translate('components.previz.previz.inspector.6bc87665')
                                            },
                                            ...scene.nodes
                                                .filter(
                                                    (n) =>
                                                        n.id !== node.id &&
                                                        !["CAMERA", "LIGHT"].includes(n.kind),
                                                )
                                                .map((n) => ({key: n.id, label: n.name})),
                                        ]}
                                        onChange={(parentId) =>
                                            update({parentId: parentId === "root" ? null : parentId})
                                        }
                                />
                            </div>
                        </PropertyGroup>
                    </fieldset>
                    {node.locked ? (
                        <p className="pv-help">{translate('components.previz.previz.inspector.fe9ea51c')}</p>
                    ) : null}
                    {scene.timeline.tracks
                        .filter((t) => t.nodeId === node.id && t.objectId === selectedObjectId)
                        .map((t) => (
                            <div className="pv-track-property" key={t.id}>
                                <div className="pv-property-label">
                  <span>
                    {translate('components.previz.previz.inspector.1ead50b2', {
                        p0: ({
                            position: translate('components.previz.previz.inspector.5df35eaf'),
                            rotation: translate('components.previz.previz.inspector.574513bc'),
                            scale: translate('components.previz.previz.inspector.36701c52'),
                            target: translate('components.previz.previz.inspector.45a7aaaf'),
                        }[t.channel]) ?? '', p1: (t.keys.length) ?? ''
                    })}</span>
                                    <button
                                        disabled={node.locked}
                                        onClick={() =>
                                            execute([
                                                {
                                                    type: "timeline.replace",
                                                    timeline: {
                                                        ...scene.timeline,
                                                        tracks: scene.timeline.tracks.filter(
                                                            (track) => track.id !== t.id,
                                                        ),
                                                    },
                                                    shots: scene.shots,
                                                },
                                            ])
                                        }
                                    >
                                        {translate('components.previz.previz.inspector.41fa8255')}</button>
                                </div>
                                <Choice showLabel
                                        label={translate('components.previz.previz.inspector.f037324f')}
                                        value={t.interpolation}
                                        items={[
                                            {
                                                key: "linear",
                                                label: translate('components.previz.previz.inspector.8ce9701b')
                                            },
                                            {
                                                key: "step",
                                                label: translate('components.previz.previz.inspector.aa41a20c')
                                            },
                                        ]}
                                        disabled={node.locked}
                                        onChange={(interpolation) =>
                                            execute([
                                                {
                                                    type: "timeline.replace",
                                                    timeline: {
                                                        ...scene.timeline,
                                                        tracks: scene.timeline.tracks.map((track) =>
                                                            track.id === t.id
                                                                ? {
                                                                    ...track,
                                                                    interpolation: interpolation as
                                                                        | "linear"
                                                                        | "step",
                                                                }
                                                                : track,
                                                        ),
                                                    },
                                                    shots: scene.shots,
                                                },
                                            ])
                                        }
                                />
                                <div className="pv-key-list">
                                    {t.keys.map((k) => (
                                        <button
                                            key={k.frame}
                                            disabled={node.locked}
                                            aria-label={translate('components.previz.previz.inspector.e290b32e', {
                                                p0: (t.channel) ?? '',
                                                p1: (k.frame) ?? ''
                                            })}
                                            onClick={() => {
                                                const tracks = scene.timeline.tracks
                                                    .map((track) =>
                                                        track.id === t.id
                                                            ? {
                                                                ...track,
                                                                keys: track.keys.filter(
                                                                    (key) => key.frame !== k.frame,
                                                                ),
                                                            }
                                                            : track,
                                                    )
                                                    .filter((track) => track.keys.length);
                                                execute([
                                                    {
                                                        type: "timeline.replace",
                                                        timeline: {...scene.timeline, tracks},
                                                        shots: scene.shots,
                                                    },
                                                ]);
                                            }}
                                        >
                                            {translate('components.previz.previz.inspector.frame-size', {p0: k.frame})}
                                        </button>
                                    ))}
                                </div>
                            </div>
                        ))}
                </>
            ) : (
                <div className="pv-property-empty">
                    <span>{translate('components.previz.previz.inspector.15582f0f')}</span>
                    <p>{translate('components.previz.previz.inspector.4cc830b3')}</p>
                </div>
            )}
            {!node && shot ? (
                <PropertyGroup key={`shot:${shot.id}:${Boolean(node)}`}
                               title={translate('components.previz.previz.inspector.535a928f')} open={!node}>
                    <label className="pv-field">
                        {translate('components.previz.previz.inspector.cd7e8e8c')}<input
                        aria-label={translate('components.previz.previz.inspector.cd7e8e8c')}
                        value={shot.name}
                        maxLength={120}
                        onChange={(e) => updateShot({name: e.target.value})}
                    />
                    </label>
                    <Choice showLabel
                            label={translate('components.previz.previz.inspector.2243dadf')}
                            value={shot.cameraId}
                            items={cameraChoices(scene)
                                .map((n) => ({key: n.id, label: n.name}))}
                            onChange={(cameraId) => updateShot({cameraId})}
                    />
                    <button
                        className="pv-text-button"
                        onClick={() => nativeCameraOwner(shot.cameraId) ? onCreateCamera(shot.id) : onSelect(shot.cameraId)}
                    >
                        {nativeCameraOwner(shot.cameraId) ? translate('components.previz.previz.inspector.69e47546') : translate('components.previz.previz.inspector.db9fc6ea')}
                    </button>
                    <p className="pv-help">
                        {translate('components.previz.previz.inspector.f216c62b', {
                            p0: ((shot.startFrame / 30).toFixed(2)) ?? '',
                            p1: ((shot.endFrameExclusive / 30).toFixed(2)) ?? '',
                            p2: (shot.endFrameExclusive - shot.startFrame)
                        })}</p>
                    {scene.shots.indexOf(shot) < scene.shots.length - 1 ? (
                        <NumberField
                            label={translate('components.previz.previz.inspector.05efb283')}
                            value={shot.endFrameExclusive / 30}
                            min={(shot.startFrame + 1) / 30}
                            max={
                                (scene.shots[scene.shots.indexOf(shot) + 1].endFrameExclusive -
                                    1) /
                                30
                            }
                            step={1 / 30}
                            onChange={changeBoundary}
                        />
                    ) : null}
                    <div className="pv-row">
                        <button
                            className="pv-secondary"
                            disabled={shot.endFrameExclusive - shot.startFrame < 2}
                            onClick={() => {
                                const middle = Math.floor(
                                        (shot.startFrame + shot.endFrameExclusive) / 2,
                                    ),
                                    next = {
                                        ...shot,
                                        id: uid(),
                                        name: translate('components.previz.previz.inspector.e47a6902', {p0: (shot.name) ?? ''}),
                                        startFrame: middle,
                                    };
                                const shots = scene.shots.flatMap((s) =>
                                    s.id === shot.id
                                        ? [{...s, endFrameExclusive: middle}, next]
                                        : [s],
                                );
                                execute([
                                    {type: "timeline.replace", timeline: scene.timeline, shots},
                                ]);
                                onShot(next.id);
                            }}
                        >
                            {translate('components.previz.previz.inspector.516b0409')}</button>
                        <button
                            className="pv-secondary"
                            disabled={scene.shots.length === 1}
                            onClick={() => {
                                const shots = copy(scene.shots),
                                    index = shots.findIndex((s) => s.id === shot.id);
                                if (index > 0)
                                    shots[index - 1].endFrameExclusive = shot.endFrameExclusive;
                                else shots[1].startFrame = 0;
                                shots.splice(index, 1);
                                execute([
                                    {type: "timeline.replace", timeline: scene.timeline, shots},
                                ]);
                                onShot(shots[Math.max(0, index - 1)].id);
                            }}
                        >
                            {translate('components.previz.previz.inspector.5f343673')}</button>
                    </div>
                    <div className="pv-row">
                        <button
                            className="pv-secondary"
                            disabled={scene.shots.indexOf(shot) === 0}
                            onClick={() => {
                                const shots = copy(scene.shots),
                                    i = shots.findIndex((s) => s.id === shot.id),
                                    a = shots[i - 1],
                                    b = shots[i],
                                    durationA = a.endFrameExclusive - a.startFrame,
                                    durationB = b.endFrameExclusive - b.startFrame,
                                    start = a.startFrame;
                                shots[i - 1] = {
                                    ...b,
                                    startFrame: start,
                                    endFrameExclusive: start + durationB,
                                };
                                shots[i] = {
                                    ...a,
                                    startFrame: start + durationB,
                                    endFrameExclusive: start + durationB + durationA,
                                };
                                execute([
                                    {type: "timeline.replace", timeline: scene.timeline, shots},
                                ]);
                            }}
                        >
                            {translate('components.previz.previz.inspector.6fd4742b')}</button>
                        <button
                            className="pv-secondary"
                            onClick={() => onCreateCamera(shot.id)}
                        >
                            {translate('components.previz.previz.inspector.84b853f6')}</button>
                    </div>
                </PropertyGroup>
            ) : null}
        </div>
    );
}
