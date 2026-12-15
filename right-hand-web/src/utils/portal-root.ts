export const APP_PORTAL_ROOT_ID = 'app-portal-root'

export function getPortalRoot(): HTMLElement | null {
    if (typeof document === 'undefined') return null
    let root = document.getElementById(APP_PORTAL_ROOT_ID)
    if (!root) {
        root = document.createElement('div')
        root.id = APP_PORTAL_ROOT_ID
        document.body.appendChild(root)
    }
    return root
}
