import {translate as translateGlobal} from '@/locales'
import type {InputAudioTrack, InputVideoTrack} from 'mediabunny'
import type {LayerSplitRect, VideoClipRange} from '@/types'
import {fetchMediaBlob} from '@/utils/media-fetch'
import {videoCropPixels} from './video-editing'

export class VideoExportCompatibilityError extends Error {}

type Range = {start: number; end: number; duration: number}
const atMicrosecond = (seconds: number) => Math.round(seconds * 1_000_000) / 1_000_000

async function extractWavAudio(
    track: InputAudioTrack,
    name: string,
    range: Range,
    signal: AbortSignal,
    onProgress: (percent: number) => void
) {
    const {AudioSampleSink} = await import('mediabunny')
    const [sampleRate, channels] = await Promise.all([track.getSampleRate(), track.getNumberOfChannels()])
    if (channels < 1 || channels > 2 || sampleRate <= 0 || range.duration > 300) {
        throw new VideoExportCompatibilityError(translateGlobal('components.utils.studio.video.export.e960260a'))
    }

    const frames = Math.round(range.duration * sampleRate)
    const bytesPerFrame = channels * 2
    const buffer = new ArrayBuffer(44 + frames * bytesPerFrame)
    const view = new DataView(buffer)
    const word = (offset: number, value: string) => {
        for (let i = 0; i < value.length; i++) view.setUint8(offset + i, value.charCodeAt(i))
    }
    word(0, 'RIFF')
    view.setUint32(4, buffer.byteLength - 8, true)
    word(8, 'WAVE')
    word(12, 'fmt ')
    view.setUint32(16, 16, true)
    view.setUint16(20, 1, true)
    view.setUint16(22, channels, true)
    view.setUint32(24, sampleRate, true)
    view.setUint32(28, sampleRate * bytesPerFrame, true)
    view.setUint16(32, bytesPerFrame, true)
    view.setUint16(34, 16, true)
    word(36, 'data')
    view.setUint32(40, frames * bytesPerFrame, true)

    const sink = new AudioSampleSink(track)
    let copied = false
    for await (const sample of sink.samples(range.start, range.end)) {
        try {
            signal.throwIfAborted()
            const offset = Math.round((sample.timestamp - range.start) * sampleRate)
            const from = Math.max(0, -offset)
            const to = Math.min(sample.numberOfFrames, frames - offset)
            if (to <= from) continue
            const values = new Int16Array((to - from) * channels)
            sample.copyTo(values, {planeIndex: 0, format: 's16', frameOffset: from, frameCount: to - from})
            const target = 44 + (offset + from) * bytesPerFrame
            for (let i = 0; i < values.length; i++) view.setInt16(target + i * 2, values[i], true)
            copied = true
            onProgress(3 + (20 * (offset + to)) / frames)
        } finally {
            sample.close()
        }
    }
    if (!copied)
        throw new VideoExportCompatibilityError(translateGlobal('components.utils.studio.video.export.412f2482'))
    return new File([buffer], name + translateGlobal('components.utils.studio.video.export.4b7d0868'), {
        type: 'audio/wav'
    })
}

async function finishMp4(buffer: ArrayBuffer, duration: number, signal: AbortSignal) {
    const {
        BlobSource,
        BufferTarget,
        EncodedAudioPacketSource,
        EncodedPacketSink,
        EncodedVideoPacketSource,
        Input,
        MP4,
        Mp4OutputFormat,
        Output
    } = await import('mediabunny')
    const input = new Input({formats: [MP4], source: new BlobSource(new Blob([buffer]))})
    try {
        const video = await input.getPrimaryVideoTrack()
        const audio = await input.getPrimaryAudioTrack()
        if (!video) throw new Error(translateGlobal('components.utils.studio.video.export.a83e530a'))
        const videoEnd = await video.computeDuration()
        const audioEnd = audio ? await audio.computeDuration() : 0
        if (atMicrosecond(Math.max(videoEnd, audioEnd)) === duration && atMicrosecond(videoEnd) === duration)
            return buffer

        const target = new BufferTarget()
        const output = new Output({format: new Mp4OutputFormat({fastStart: 'in-memory'}), target})
        const videoSource = new EncodedVideoPacketSource('avc')
        const audioSource = audio ? new EncodedAudioPacketSource('aac') : null
        output.addVideoTrack(videoSource, {rotation: await video.getRotation()})
        if (audioSource) output.addAudioTrack(audioSource)
        const sampleRate = audio ? await audio.getSampleRate() : 0
        const audioLimit = sampleRate > 0 ? Math.floor(duration * sampleRate) / sampleRate : 0

        async function copyTrack(track: InputVideoTrack | InputAudioTrack, limit: number) {
            const sink = new EncodedPacketSink(track)
            const decoderConfig = await track.getDecoderConfig()
            if (!decoderConfig) throw new Error(translateGlobal('components.utils.studio.video.export.4ef944fd'))
            const isVideo = track.isVideoTrack()
            const lastFrame = isVideo && videoEnd < limit ? await sink.getPacket(videoEnd - 0.000001) : null
            for await (const packet of sink.packets()) {
                signal.throwIfAborted()
                if (packet.timestamp >= limit) continue
                const end =
                    packet.timestamp === lastFrame?.timestamp
                        ? limit
                        : Math.min(limit, packet.timestamp + packet.duration)
                const clipped = packet.clone({duration: end - packet.timestamp})
                if (isVideo) await videoSource.add(clipped, {decoderConfig: decoderConfig as VideoDecoderConfig})
                else await audioSource!.add(clipped, {decoderConfig: decoderConfig as AudioDecoderConfig})
            }
        }

        const cancel = () => {
            void output.cancel().catch(() => undefined)
        }
        signal.addEventListener('abort', cancel, {once: true})
        try {
            signal.throwIfAborted()
            await output.start()
            await Promise.all([
                copyTrack(video, duration).then(() => videoSource.close()),
                audio && audioSource ? copyTrack(audio, audioLimit).then(() => audioSource.close()) : Promise.resolve()
            ])
            await output.finalize()
            signal.throwIfAborted()
            if (!target.buffer?.byteLength)
                throw new Error(translateGlobal('components.utils.studio.video.export.c7777d1a'))
            const result = new Input({formats: [MP4], source: new BlobSource(new Blob([target.buffer]))})
            try {
                if (Math.abs((await result.computeDuration()) - duration) > 0.00001)
                    throw new Error(translateGlobal('components.utils.studio.video.export.a8a0945a'))
            } finally {
                result.dispose()
            }
            return target.buffer
        } catch (error) {
            await output.cancel().catch(() => undefined)
            throw error
        } finally {
            signal.removeEventListener('abort', cancel)
        }
    } finally {
        input.dispose()
    }
}

export async function exportVideo(input: {
    url: string
    name: string
    range?: VideoClipRange
    cropRect?: LayerSplitRect
    splitAudio?: boolean
    signal: AbortSignal
    onProgress: (percent: number) => void
}) {
    const {signal, onProgress} = input
    signal.throwIfAborted()
    if (!globalThis.VideoEncoder || !globalThis.VideoDecoder || !globalThis.OffscreenCanvas) {
        throw new VideoExportCompatibilityError(translateGlobal('components.utils.studio.video.export.f903f55e'))
    }
    const {BlobSource, BufferTarget, Conversion, Input, MP4, QTFF, WEBM, Mp4OutputFormat, Output} =
        await import('mediabunny')
    try {
        onProgress(2)
        const blob = await fetchMediaBlob(input.url, signal)
        signal.throwIfAborted()
        if (!blob || blob.size > 256 * 1024 * 1024) {
            throw new VideoExportCompatibilityError(translateGlobal('components.utils.studio.video.export.b2cad782'))
        }
        const source = new Input({formats: [MP4, QTFF, WEBM], source: new BlobSource(blob)})
        try {
            const video = await source.getPrimaryVideoTrack()
            if (!video) throw new Error(translateGlobal('components.utils.studio.video.export.acfeb063'))
            const audio = await source.getPrimaryAudioTrack()
            const [width, height, sourceEnd] = await Promise.all([
                video.getDisplayWidth(),
                video.getDisplayHeight(),
                source.computeDuration(audio ? [video, audio] : [video])
            ])
            const start = atMicrosecond(input.range?.startSeconds ?? 0)
            const end = Math.min(atMicrosecond(sourceEnd), atMicrosecond(input.range?.endSeconds ?? sourceEnd))
            const duration = atMicrosecond(end - start)
            if (
                !Number.isFinite(duration) ||
                start < 0 ||
                !Number.isFinite(start) ||
                duration <= 0 ||
                width < 2 ||
                height < 2
            ) {
                throw new Error(translateGlobal('components.utils.studio.video.export.54dee370'))
            }
            if (input.splitAudio && !audio)
                throw new VideoExportCompatibilityError(
                    translateGlobal('components.utils.studio.video.export.bb70506e')
                )
            const audioFile =
                input.splitAudio && audio
                    ? await extractWavAudio(audio, input.name, {start, end, duration}, signal, onProgress)
                    : undefined
            const crop = videoCropPixels(input.cropRect ?? {x: 0, y: 0, w: 1, h: 1}, width, height)
            const target = new BufferTarget()
            const output = new Output({format: new Mp4OutputFormat({fastStart: 'in-memory'}), target})
            const conversion = await Conversion.init({
                input: source,
                output,
                trim: {start, end},
                video: (track) =>
                    track.id === video.id
                        ? {
                              codec: 'avc',
                              forceTranscode: true,
                              crop: {left: crop.x, top: crop.y, width: crop.width, height: crop.height},
                              bitrate: Math.min(20_000_000, Math.max(2_000_000, crop.width * crop.height * 4))
                          }
                        : {discard: true},
                audio: (track) =>
                    track.id === audio?.id && !input.splitAudio
                        ? {codec: 'aac', forceTranscode: true, numberOfChannels: 2, sampleRate: 48_000}
                        : {discard: true}
            })
            if (
                !conversion.isValid ||
                !conversion.utilizedTracks.some((track) => track.id === video.id) ||
                (audio && !input.splitAudio && !conversion.utilizedTracks.some((track) => track.id === audio.id))
            ) {
                throw new Error(translateGlobal('components.utils.studio.video.export.ef3b10f0'))
            }
            const cancel = () => {
                void conversion.cancel().catch(() => undefined)
            }
            const minimum = audioFile ? 25 : 5
            conversion.onProgress = (fraction) =>
                onProgress(minimum + Math.min(1, Math.max(0, fraction)) * (96 - minimum))
            signal.addEventListener('abort', cancel, {once: true})
            try {
                signal.throwIfAborted()
                await conversion.execute()
                signal.throwIfAborted()
                if (!target.buffer?.byteLength)
                    throw new Error(translateGlobal('components.utils.studio.video.export.c7777d1a'))
                const buffer = await finishMp4(target.buffer, duration, signal)
                onProgress(100)
                return {
                    file: new File([buffer], input.name + '.mp4', {type: 'video/mp4'}),
                    audioFile,
                    width: crop.width,
                    height: crop.height
                }
            } finally {
                signal.removeEventListener('abort', cancel)
            }
        } finally {
            source.dispose()
        }
    } catch (error) {
        signal.throwIfAborted()
        if (error instanceof VideoExportCompatibilityError) throw error
        throw new VideoExportCompatibilityError(translateGlobal('components.utils.studio.video.export.978800a1'), {
            cause: error
        })
    }
}
