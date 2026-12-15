export type ImportModalCallback<T> = (
    payload: T
) => void | boolean | Promise<void | boolean>

export interface ImportModalCallbackResult {
    accepted: boolean
    error?: unknown
}

export async function invokeImportModalCallback<T>(
    callback: ImportModalCallback<T> | undefined,
    payload: T
): Promise<ImportModalCallbackResult> {
    if (!callback) return {accepted: false}
    try {
        return {accepted: (await callback(payload)) !== false}
    } catch (error: unknown) {
        return {accepted: false, error}
    }
}
