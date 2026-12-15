import type {CSSProperties, ImgHTMLAttributes} from 'react'

interface NextImageProps extends Omit<ImgHTMLAttributes<HTMLImageElement>, 'src' | 'width' | 'height'> {
    src: string | { src: string }
    alt: string
    width?: number | string
    height?: number | string
    fill?: boolean
    priority?: boolean
    unoptimized?: boolean
    quality?: number
    loader?: unknown
    sizes?: string
    placeholder?: string
    blurDataURL?: string
}

export default function Image({
                                  src,
                                  alt,
                                  width,
                                  height,
                                  fill,
                                  priority: _priority,
                                  unoptimized: _unoptimized,
                                  quality: _quality,
                                  loader: _loader,
                                  sizes: _sizes,
                                  placeholder: _placeholder,
                                  blurDataURL: _blurDataURL,
                                  style,
                                  ...props
                              }: NextImageProps) {
    const fillStyle: CSSProperties | undefined = fill
        ? {position: 'absolute', inset: 0, width: '100%', height: '100%', objectFit: 'cover', ...style}
        : style
    return <img src={typeof src === 'string' ? src : src.src} alt={alt} width={width} height={height}
                style={fillStyle} {...props} />
}
