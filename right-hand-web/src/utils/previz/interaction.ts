import {translate as translateGlobal} from '@/locales'
import type {PrevizTrack, Vec3} from "@/types/previz";

export function frameProgress(frame: number, frameCount: number) {
    return Math.max(0, Math.min(1, frame / Math.max(1, frameCount - 1)));
}

export function positionPathKeys(
    points: Vec3[],
    height: number,
    frameCount: number,
    spatial = false,
) {
    if (
        !Number.isInteger(frameCount) ||
        frameCount < 2 ||
        !Number.isFinite(height) ||
        points.some((p) => p.some((v) => !Number.isFinite(v)))
    )
        throw new Error(translateGlobal('components.supporting.utils.previz.interaction.46ad1ef9'));
    const filtered: Vec3[] = [];
    for (const p of points) {
        const previous = filtered.at(-1);
        if (!previous || Math.hypot(p[0] - previous[0], spatial ? p[1] - previous[1] : 0, p[2] - previous[2]) > 0.001)
            filtered.push(p);
    }
    if (filtered.length < 2) throw new Error(translateGlobal('components.supporting.utils.previz.interaction.0853bdfd'));
    const distances = [0];
    for (let i = 1; i < filtered.length; i++)
        distances.push(
            distances[i - 1] +
            Math.hypot(
                filtered[i][0] - filtered[i - 1][0],
                spatial ? filtered[i][1] - filtered[i - 1][1] : 0,
                filtered[i][2] - filtered[i - 1][2],
            ),
        );
    const total = distances.at(-1)!;
    if (total < 0.01) throw new Error(translateGlobal('components.supporting.utils.previz.interaction.728fe96c'));
    const keys = new Map<number, { frame: number; value: Vec3 }>();
    filtered.forEach((p, i) => {
        const frame = Math.round((distances[i] / total) * (frameCount - 1));
        if (frame === 0 && keys.has(0)) return;
        keys.set(frame, {frame, value: [p[0], spatial ? p[1] : height, p[2]]});
    });
    return [...keys.values()];
}

export function moveTrackKey(
    track: PrevizTrack,
    from: number,
    to: number,
    frameCount: number,
): PrevizTrack {
    if (!Number.isInteger(to) || to < 0 || to >= frameCount)
        throw new Error(translateGlobal('components.supporting.utils.previz.interaction.e69e6bed'));
    if (!track.keys.some((k) => k.frame === from))
        throw new Error(translateGlobal('components.supporting.utils.previz.interaction.3b51aade'));
    if (from === to) return track;
    if (track.keys.some((k) => k.frame === to))
        throw new Error(translateGlobal('components.supporting.utils.previz.interaction.80f4c512'));
    return {
        ...track,
        keys: track.keys
            .map((k) => (k.frame === from ? {...k, frame: to} : k))
            .sort((a, b) => a.frame - b.frame),
    };
}
