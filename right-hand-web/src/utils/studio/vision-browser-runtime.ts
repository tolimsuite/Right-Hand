type EmscriptenModuleHost = {
    Module?: {
        print?: (...args: unknown[]) => void
        printErr?: (...args: unknown[]) => void
        [key: string]: unknown
    }
    process?: { versions?: { node?: string }; type?: string }
}

function host(): EmscriptenModuleHost {
    return globalThis as EmscriptenModuleHost
}

function writeVisionLog(...args: unknown[]) {
    console.debug(...args)
}

export function prepareVisionBrowserRuntime() {
    if (typeof window === 'undefined') return
    const processLike = host().process
    if (processLike) {
        try {
            processLike.type = 'renderer'
        } catch {
        }
    }
    try {
        const current = host().Module ?? {}
        host().Module = {
            ...current,
            print: current.print ?? writeVisionLog,
            printErr: current.printErr ?? writeVisionLog
        }
    } catch {
    }
}
