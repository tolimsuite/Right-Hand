export interface RouteLikeLocation {
    path: string
    query: Record<string, string | null | Array<string | null> | undefined>
}

export interface RouteLikeNavigator {
    replace: (to: { path: string; query: Record<string, string> }) => void | Promise<void>
}
