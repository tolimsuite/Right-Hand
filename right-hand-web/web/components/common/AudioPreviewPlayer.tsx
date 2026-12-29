'use client'

import { useRef, useState, type KeyboardEvent, type MouseEvent } from 'react'
import { CaretRightOutlined, PauseOutlined } from '@ant-design/icons'
import { useStudioAudioPeaks } from '@/hooks/studio/useStudioAudioPeaks'
import { resolveMediaPlaybackUrl } from '@/utils/mediaFetch'
import { audioTime } from '@/utils/studio/studioAudioEdit'
import './AudioPreviewPlayer.css'

export interface AudioPreviewPlayerProps {
  url: string
  title?: string
}

/** Lightweight full-screen audio preview playback: waveform/time progress, seek and play/pause. */
export function AudioPreviewPlayer({ url, title }: AudioPreviewPlayerProps) {
  const audioRef = useRef<HTMLAudioElement>(null)
  const trackRef = useRef<HTMLDivElement>(null)
  const [duration, setDuration] = useState(0)
  const [time, setTime] = useState(0)
  const [playing, setPlaying] = useState(false)
  const [failed, setFailed] = useState(false)
  const playbackUrl = resolveMediaPlaybackUrl(url)
  const peaks = useStudioAudioPeaks(playbackUrl, duration, Boolean(playbackUrl))
  const ready = Boolean(playbackUrl) && !failed && duration > 0
  const progress = duration > 0 ? Math.min(Math.max(time / duration, 0), 1) : 0
  const label = title?.trim() || '音频预览'

  function seekTo(nextTime: number) {
    const audio = audioRef.current
    if (!audio || !duration || !Number.isFinite(nextTime)) return
    const next = Math.min(duration, Math.max(0, nextTime))
    audio.currentTime = next
    setTime(next)
  }

  function seekFromPointer(event: MouseEvent<HTMLDivElement>) {
    const rect = event.currentTarget.getBoundingClientRect()
    if (!rect.width || !duration) return
    seekTo(((event.clientX - rect.left) / rect.width) * duration)
  }

  function seekFromKeyboard(event: KeyboardEvent<HTMLDivElement>) {
    if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return
    event.preventDefault()
    seekTo(time + (event.key === 'ArrowRight' ? 1 : -1))
  }

  function togglePlay() {
    const audio = audioRef.current
    if (!audio || !ready) return
    if (playing) {
      audio.pause()
      return
    }
    void audio.play().catch(() => setPlaying(false))
  }

  return (
    <div
      className="audio-preview-player"
      data-audio-preview-url={playbackUrl || undefined}
      data-audio-preview-failed={failed || !playbackUrl ? '' : undefined}
    >
      <audio
        ref={audioRef}
        src={playbackUrl || undefined}
        preload="metadata"
        aria-label={`${label}音频预览`}
        onLoadedMetadata={(event) => {
          const next = event.currentTarget.duration
          if (!Number.isFinite(next) || next <= 0) return
          setDuration(next)
          setFailed(false)
        }}
        onDurationChange={(event) => {
          const next = event.currentTarget.duration
          if (Number.isFinite(next) && next > 0) setDuration(next)
        }}
        onTimeUpdate={(event) => setTime(event.currentTarget.currentTime)}
        onPlay={() => setPlaying(true)}
        onPause={() => setPlaying(false)}
        onEnded={(event) => {
          setPlaying(false)
          const end = event.currentTarget.duration
          setTime(Number.isFinite(end) ? end : 0)
        }}
        onError={() => {
          setFailed(true)
          setPlaying(false)
          setDuration(0)
        }}
      />
      <div className="audio-preview-player__card">
        <div
          ref={trackRef}
          className="audio-preview-player__wave"
          role="slider"
          tabIndex={0}
          aria-label="音频播放进度"
          aria-valuemin={0}
          aria-valuemax={Number.isFinite(duration) ? Number(duration.toFixed(2)) : 0}
          aria-valuenow={Number.isFinite(time) ? Number(time.toFixed(2)) : 0}
          aria-valuetext={`${audioTime(time)} / ${audioTime(duration)}`}
          onClick={seekFromPointer}
          onKeyDown={seekFromKeyboard}
        >
          <svg viewBox="0 0 288 64" preserveAspectRatio="none" aria-label={peaks.length ? '音频波形' : '音频时间轴'}>
            {peaks.length ? (
              peaks.map((peak, index) => (
                <line
                  key={index}
                  x1={index * 3 + 1}
                  x2={index * 3 + 1}
                  y1={32 - Math.max(1, peak * 28)}
                  y2={32 + Math.max(1, peak * 28)}
                />
              ))
            ) : (
              <line x1="0" x2="288" y1="32" y2="32" />
            )}
          </svg>
          <i className="audio-preview-player__playhead" style={{ left: `${progress * 100}%` }} />
        </div>
        <div className="audio-preview-player__transport">
          <button
            type="button"
            className="audio-preview-player__play"
            aria-label={playing ? '暂停音频' : '播放音频'}
            disabled={!ready}
            data-state={playing ? 'pause' : 'play'}
            onClick={togglePlay}
          >
            {playing ? <PauseOutlined /> : <CaretRightOutlined />}
          </button>
          <span className="audio-preview-player__time">
            {failed || !playbackUrl ? '音频地址不可用，请检查源文件与媒体策略' : `${audioTime(time)} / ${audioTime(duration)}`}
          </span>
          <span className="audio-preview-player__status" role="status">
            {failed ? '加载失败' : playing ? '正在播放' : duration > 0 ? '已就绪' : '正在加载'}
          </span>
        </div>
      </div>
    </div>
  )
}

export default AudioPreviewPlayer
