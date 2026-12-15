export async function payQrToImageSrc(qr: string | null | undefined): Promise<string> {
    if (qr == null) return ''
    const t = String(qr).trim()
    if (!t) return ''
    if (t.startsWith('data:image')) return t

    const looksLikeHttp = /^https?:\/\//i.test(t)
    const looksLikeImageUrl = /\.(png|jpe?g|gif|webp)(\?|$)/i.test(t)
    if (looksLikeHttp && looksLikeImageUrl) return t

    if ((typeof window === 'undefined')) return ''

    const {default: QRCode} = await import('qrcode')
    return QRCode.toDataURL(t, {
        width: 220,
        margin: 2,
        color: {dark: '#000000', light: '#ffffff'}
    })
}
