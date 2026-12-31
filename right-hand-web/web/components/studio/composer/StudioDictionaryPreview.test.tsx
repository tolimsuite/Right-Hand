// @vitest-environment jsdom
import { act, createElement, useEffect, type ReactElement } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { renderToStaticMarkup } from 'react-dom/server'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { deriveDictionaryThumbnailUrl, StudioDictionaryPreview } from './StudioDictionaryPreview'

const previewMock = vi.hoisted(() => ({
  mounts: [] as string[],
  renders: [] as Array<{ src: string; hasErrorSlot: boolean }>
}))

vi.mock('@/components/common/ShimmerImage', () => ({
  ShimmerImage: (props: { src?: string; alt?: string; onError?: () => void; errorSlot?: unknown }) => {
    const src = String(props.src ?? '')
    previewMock.renders.push({ src, hasErrorSlot: props.errorSlot != null })
    useEffect(() => {
      previewMock.mounts.push(src)
    }, [src])
    return createElement('img', { src: props.src, alt: props.alt, onError: props.onError })
  }
}));

(globalThis as typeof globalThis & { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true

type Mounted = { root: Root; host: HTMLDivElement }
const mounted: Mounted[] = []
const probeImages: Array<{ src: string; onerror: ((event: Event) => void) | null }> = []

function preview(url: string) {
  return createElement(StudioDictionaryPreview, {
    url,
    label: '预览',
    fallback: createElement('span', null, '暂无预览'),
    errorFallback: createElement('span', null, '预览加载失败')
  })
}

function stubImageProbe() {
  probeImages.length = 0
  class MockProbeImage {
    src = ''
    onerror: ((event: Event) => void) | null = null
    constructor() {
      probeImages.push(this)
    }
  }
  vi.stubGlobal('Image', MockProbeImage)
}

async function mount(element: ReactElement): Promise<Mounted> {
  const host = document.createElement('div')
  document.body.appendChild(host)
  const root = createRoot(host)
  await act(async () => { root.render(element) })
  const entry = { root, host }
  mounted.push(entry)
  return entry
}

async function unmount(entry: Mounted) {
  const index = mounted.indexOf(entry)
  if (index >= 0) mounted.splice(index, 1)
  await act(async () => { entry.root.unmount() })
  entry.host.remove()
}

afterEach(async () => {
  for (const entry of mounted.splice(0)) {
    await act(async () => { entry.root.unmount() })
    entry.host.remove()
  }
  vi.clearAllTimers()
  vi.useRealTimers()
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
  probeImages.length = 0
  previewMock.mounts.length = 0
  previewMock.renders.length = 0
  document.body.innerHTML = ''
})

describe('deriveDictionaryThumbnailUrl', () => {
  it('derives .thumb.jpg for official shot_size png, camera_angle jpg and camera_movement mp4 paths', () => {
    expect(deriveDictionaryThumbnailUrl('/profile/aid/storyboard/img/2026/06/07/全景.png'))
      .toBe('/profile/aid/storyboard/img/2026/06/07/全景.thumb.jpg')
    expect(deriveDictionaryThumbnailUrl('/profile/aid/storyboard/img/2026/06/07/1_03平角度%20:%20眼平.jpg'))
      .toBe('/profile/aid/storyboard/img/2026/06/07/1_03平角度%20:%20眼平.thumb.jpg')
    expect(deriveDictionaryThumbnailUrl('/profile/aid/storyboard/video/2026/06/10/希区柯克变焦.mp4'))
      .toBe('/profile/aid/storyboard/video/2026/06/10/希区柯克变焦.thumb.jpg')
  })

  it('preserves encoded spaces, colons, degree signs, query strings and uppercase extensions', () => {
    expect(deriveDictionaryThumbnailUrl('/profile/aid/storyboard/img/2026/06/07/360°%20横滚.MP4?token=a&v=2'))
      .toBe('/profile/aid/storyboard/img/2026/06/07/360°%20横滚.thumb.jpg?token=a&v=2')
    expect(deriveDictionaryThumbnailUrl('/profile/aid/storyboard/img/2026/06/07/FPV%20%E6%A2%AD%E6%A2%AD%3A%20%E5%89%AA%E5%BD%B1.jpeg#preview'))
      .toBe('/profile/aid/storyboard/img/2026/06/07/FPV%20%E6%A2%AD%E6%A2%AD%3A%20%E5%89%AA%E5%BD%B1.thumb.jpg#preview')
    expect(deriveDictionaryThumbnailUrl('/url/profile/aid/storyboard/img/2026/06/07/8_05%20广角.png?v=1'))
      .toBe('/url/profile/aid/storyboard/img/2026/06/07/8_05%20广角.thumb.jpg?v=1')
  })

  it('only derives for official /profile/aid media paths and never re-derives a thumbnail', () => {
    expect(deriveDictionaryThumbnailUrl('/profile/upload/demo.jpg')).toBe('')
    expect(deriveDictionaryThumbnailUrl('https://cdn.example.com/aid/style/a.jpg')).toBe('')
    expect(deriveDictionaryThumbnailUrl('/aid/storyboard/img/2026/06/07/a.jpg')).toBe('')
    expect(deriveDictionaryThumbnailUrl('/profile/aid/storyboard/img/2026/06/07/a.thumb.jpg')).toBe('')
    expect(deriveDictionaryThumbnailUrl('/profile/aid/storyboard/img/2026/06/07/no-extension')).toBe('')
    expect(deriveDictionaryThumbnailUrl('')).toBe('')
  })
})

describe('StudioDictionaryPreview images', () => {
  it('prefers the .thumb.jpg for official images and silently falls back to the original on thumbnail failure', async () => {
    vi.useFakeTimers()
    const src = '/profile/aid/storyboard/img/2026/06/07/shot-size.png'
    const thumb = '/profile/aid/storyboard/img/2026/06/07/shot-size.thumb.jpg'
    const { host } = await mount(preview(src))
    expect(host.querySelector('img')?.getAttribute('src')).toBe(thumb)
    expect(previewMock.renders.at(-1)).toEqual({ src: thumb, hasErrorSlot: false })

    await act(async () => { host.querySelector('img')!.dispatchEvent(new Event('error')) })
    expect(vi.getTimerCount()).toBe(0)
    expect(host.querySelector('img')?.getAttribute('src')).toBe(src)
    expect(previewMock.renders.at(-1)).toEqual({ src, hasErrorSlot: false })
    expect(host.textContent).not.toContain('预览加载失败')

    await act(async () => { host.querySelector('img')!.dispatchEvent(new Event('error')) })
    expect(vi.getTimerCount()).toBeGreaterThan(0)
    expect(host.textContent).not.toContain('预览加载失败')
    await act(async () => { vi.advanceTimersByTime(350) })
    expect(host.querySelector('img')?.getAttribute('src')).toBe(src)
    expect(previewMock.renders.at(-1)).toEqual({ src, hasErrorSlot: true })
    await act(async () => { host.querySelector('img')!.dispatchEvent(new Event('error')) })
    expect(host.textContent).toContain('预览加载失败')
    expect(host.querySelector('img')).toBeNull()
  })

  it('retries a failed non-official image once before remounting with an error slot', async () => {
    vi.useFakeTimers()
    const url = '/profile/upload/retry-once.jpg'
    const { host } = await mount(preview(url))
    const image = host.querySelector('img')!
    expect(image.getAttribute('src')).toBe(url)
    expect(previewMock.renders.at(-1)?.hasErrorSlot).toBe(false)

    await act(async () => { image.dispatchEvent(new Event('error')) })
    expect(vi.getTimerCount()).toBeGreaterThan(0)
    expect(previewMock.mounts).toEqual([url])
    expect(previewMock.renders.at(-1)?.hasErrorSlot).toBe(false)
    expect(host.textContent).not.toContain('预览加载失败')

    await act(async () => { vi.advanceTimersByTime(350) })
    expect(previewMock.mounts).toEqual([url, url])
    expect(previewMock.renders.at(-1)?.hasErrorSlot).toBe(true)
    expect(host.querySelector('img')).not.toBeNull()
    expect(host.textContent).not.toContain('预览加载失败')
  })

  it('shows the error fallback only after the retry also fails', async () => {
    vi.useFakeTimers()
    const url = '/profile/upload/retry-fails.jpg'
    const { host } = await mount(preview(url))
    await act(async () => { host.querySelector('img')!.dispatchEvent(new Event('error')) })
    expect(host.textContent).not.toContain('预览加载失败')

    await act(async () => { vi.advanceTimersByTime(350) })
    await act(async () => { host.querySelector('img')!.dispatchEvent(new Event('error')) })
    expect(host.textContent).toContain('预览加载失败')
    expect(host.querySelector('img')).toBeNull()
  })

  it('resets failure and cancels a pending retry when the source changes', async () => {
    vi.useFakeTimers()
    const first = '/profile/upload/src-first.jpg'
    const second = '/profile/upload/src-second.jpg'
    const { root, host } = await mount(preview(first))
    await act(async () => { host.querySelector('img')!.dispatchEvent(new Event('error')) })
    expect(previewMock.mounts).toEqual([first])

    await act(async () => { root.render(preview(second)) })
    expect(host.querySelector('img')?.getAttribute('src')).toBe(second)
    expect(previewMock.mounts).toEqual([first, second])

    await act(async () => { vi.advanceTimersByTime(350) })
    expect(previewMock.mounts).toEqual([first, second])
    expect(host.querySelector('img')?.getAttribute('src')).toBe(second)
  })

  it('clears a terminal image failure after switching the source', async () => {
    vi.useFakeTimers()
    const first = '/profile/upload/terminal-first.jpg'
    const second = '/profile/upload/terminal-second.jpg'
    const { root, host } = await mount(preview(first))
    await act(async () => { host.querySelector('img')!.dispatchEvent(new Event('error')) })
    await act(async () => { vi.advanceTimersByTime(350) })
    await act(async () => { host.querySelector('img')!.dispatchEvent(new Event('error')) })
    expect(host.textContent).toContain('预览加载失败')

    await act(async () => { root.render(preview(second)) })
    expect(host.querySelector('img')?.getAttribute('src')).toBe(second)
    expect(host.textContent).not.toContain('预览加载失败')
  })

  it('clears the image retry timer on unmount', async () => {
    vi.useFakeTimers()
    const url = '/profile/upload/unmount-timer.jpg'
    const entry = await mount(preview(url))
    await act(async () => { entry.host.querySelector('img')!.dispatchEvent(new Event('error')) })
    expect(vi.getTimerCount()).toBeGreaterThan(0)

    await unmount(entry)
    expect(vi.getTimerCount()).toBe(0)
  })
})

describe('StudioDictionaryPreview videos', () => {
  it('uses the static .thumb.jpg poster and preload none for official videos', async () => {
    const url = '/profile/aid/storyboard/video/2026/06/10/thumb-priority.MP4?t=1'
    const thumb = '/profile/aid/storyboard/video/2026/06/10/thumb-priority.thumb.jpg?t=1'
    const loadSpy = vi.spyOn(HTMLMediaElement.prototype, 'load')
    const { host } = await mount(preview(url))
    const video = host.querySelector('video')!
    expect(video.getAttribute('src')).toBe(url)
    expect(video.getAttribute('poster')).toBe(thumb)
    expect(video.getAttribute('preload')).toBe('none')
    expect(loadSpy).not.toHaveBeenCalled()
    expect(host.textContent).not.toContain('预览加载失败')
  })

  it('falls back to metadata/canvas capture when the video thumbnail is missing', async () => {
    stubImageProbe()
    const url = '/profile/aid/storyboard/video/2026/06/10/missing-thumb.mp4'
    const thumb = '/profile/aid/storyboard/video/2026/06/10/missing-thumb.thumb.jpg'
    const canvasContext = { drawImage: vi.fn() }
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext')
      .mockReturnValue(canvasContext as unknown as CanvasRenderingContext2D)
    vi.spyOn(HTMLCanvasElement.prototype, 'toDataURL')
      .mockReturnValue('data:image/jpeg;base64,fallback-poster')

    const { host } = await mount(preview(url))
    const video = host.querySelector('video')!
    expect(video.getAttribute('poster')).toBe(thumb)
    expect(video.getAttribute('preload')).toBe('none')
    expect(probeImages.at(-1)?.src).toBe(thumb)

    await act(async () => { probeImages.at(-1)?.onerror?.(new Event('error')) })
    expect(host.querySelector('video')).toBe(video)
    expect(video.getAttribute('poster')).toBeNull()
    expect(video.getAttribute('preload')).toBe('metadata')
    expect(host.textContent).not.toContain('预览加载失败')

    Object.defineProperty(video, 'readyState', { configurable: true, value: 2 })
    Object.defineProperty(video, 'videoWidth', { configurable: true, value: 640 })
    Object.defineProperty(video, 'videoHeight', { configurable: true, value: 360 })
    await act(async () => { video.dispatchEvent(new Event('loadeddata')) })
    expect(canvasContext.drawImage).toHaveBeenCalledWith(video, 0, 0, 360, 203)
    expect(video.getAttribute('poster')).toBe('data:image/jpeg;base64,fallback-poster')
    expect(video.getAttribute('preload')).toBe('none')
  })

  it('caches the first video frame as a poster for non-official videos and reuses it with preload none', async () => {
    const url = '/profile/upload/poster-cache-unique.mp4'
    const canvasContext = { drawImage: vi.fn() }
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext')
      .mockReturnValue(canvasContext as unknown as CanvasRenderingContext2D)
    vi.spyOn(HTMLCanvasElement.prototype, 'toDataURL')
      .mockReturnValue('data:image/jpeg;base64,cached-poster')

    const first = await mount(preview(url))
    const video = first.host.querySelector('video')!
    expect(video.getAttribute('preload')).toBe('metadata')
    expect(video.getAttribute('poster')).toBeNull()
    Object.defineProperty(video, 'readyState', { configurable: true, value: 2 })
    Object.defineProperty(video, 'videoWidth', { configurable: true, value: 640 })
    Object.defineProperty(video, 'videoHeight', { configurable: true, value: 360 })

    await act(async () => { video.dispatchEvent(new Event('loadeddata')) })
    expect(canvasContext.drawImage).toHaveBeenCalledWith(video, 0, 0, 360, 203)
    expect(video.getAttribute('poster')).toBe('data:image/jpeg;base64,cached-poster')
    expect(video.getAttribute('preload')).toBe('none')

    await unmount(first)
    const second = await mount(preview(url))
    const cachedVideo = second.host.querySelector('video')!
    expect(cachedVideo.getAttribute('poster')).toBe('data:image/jpeg;base64,cached-poster')
    expect(cachedVideo.getAttribute('preload')).toBe('none')
  })

  it('retries a failed video once before showing the error fallback', async () => {
    vi.useFakeTimers()
    const url = '/profile/aid/storyboard/video/2026/06/10/retry-video.mp4'
    const { host } = await mount(preview(url))
    const firstVideo = host.querySelector('video')!
    await act(async () => { firstVideo.dispatchEvent(new Event('error')) })
    expect(host.textContent).not.toContain('预览加载失败')

    await act(async () => { vi.advanceTimersByTime(350) })
    const secondVideo = host.querySelector('video')
    expect(secondVideo).not.toBeNull()
    expect(secondVideo).not.toBe(firstVideo)

    await act(async () => { secondVideo!.dispatchEvent(new Event('error')) })
    expect(host.textContent).toContain('预览加载失败')
    expect(host.querySelector('video')).toBeNull()
  })

  it('ignores tainted canvas errors when capturing a video poster', async () => {
    const url = '/profile/upload/tainted-poster.mp4'
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext')
      .mockReturnValue({ drawImage: vi.fn() } as unknown as CanvasRenderingContext2D)
    vi.spyOn(HTMLCanvasElement.prototype, 'toDataURL')
      .mockImplementation(() => { throw new Error('tainted') })

    const { host } = await mount(preview(url))
    const video = host.querySelector('video')!
    Object.defineProperty(video, 'readyState', { configurable: true, value: 2 })
    Object.defineProperty(video, 'videoWidth', { configurable: true, value: 320 })
    Object.defineProperty(video, 'videoHeight', { configurable: true, value: 180 })

    await act(async () => { video.dispatchEvent(new Event('loadeddata')) })
    expect(video.getAttribute('poster')).toBeNull()
    expect(video.getAttribute('preload')).toBe('metadata')
    expect(host.querySelector('video')).toBe(video)
  })
})

describe('StudioDictionaryPreview SSR', () => {
  it('renders official thumbnails statically without browser-only references', () => {
    const html = renderToStaticMarkup(preview('/profile/aid/storyboard/img/2026/06/07/ssr.png'))
    expect(html).toContain('src="/profile/aid/storyboard/img/2026/06/07/ssr.thumb.jpg"')
    expect(renderToStaticMarkup(preview('/profile/upload/plain.jpg')))
      .toContain('src="/profile/upload/plain.jpg"')
    expect(renderToStaticMarkup(preview(''))).toContain('暂无预览')
  })
})
