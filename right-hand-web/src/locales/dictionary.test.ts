import fs from 'node:fs'
import path from 'node:path'
import {fileURLToPath} from 'node:url'
import ts from 'typescript'
import {describe, expect, it} from 'vitest'
import enUS from './en-US/en-US'
import zhCN from './zh-CN/zh-CN'

const PLACEHOLDER_PATTERN = /\{([^{}]+)\}/g
const MESSAGE_KEY_PATTERN = /^(?:app|common|components|locale)\.[A-Za-z0-9._-]+$/
const CJK_PATTERN = /[\u3400-\u9fff\uf900-\ufaff]/
const sourceRoot = path.resolve(
    path.dirname(fileURLToPath(import.meta.url)),
    '..'
)
const DYNAMIC_KEY_SOURCES = [
    {
        relativePath: 'utils/studio/canvas-shortcuts.ts',
        prefix: 'components.utils.studio.canvas.shortcuts.',
        callName: 'copy'
    },
    {
        relativePath: 'utils/studio/empty-presets.ts',
        prefix: 'components.utils.studio.empty.presets.',
        callName: 'copy'
    }
] as const

function parseSource(filePath: string): ts.SourceFile {
    const text = fs.readFileSync(filePath, 'utf8')
    return ts.createSourceFile(
        filePath,
        text,
        ts.ScriptTarget.Latest,
        false,
        filePath.endsWith('.tsx') ? ts.ScriptKind.TSX : ts.ScriptKind.TS
    )
}

function sourceFiles(directory: string): string[] {
    return fs.readdirSync(directory, {withFileTypes: true}).flatMap((entry) => {
        const target = path.join(directory, entry.name)
        if (entry.isDirectory()) {
            return entry.name === 'locales' ? [] : sourceFiles(target)
        }
        return /\.tsx?$/.test(entry.name) && !/\.test\.tsx?$/.test(entry.name)
            ? [target]
            : []
    })
}

function collectReferencedKeys(): Map<string, string[]> {
    const references = new Map<string, string[]>()
    for (const filePath of sourceFiles(sourceRoot)) {
        const sourceFile = parseSource(filePath)
        const relative = path.relative(sourceRoot, filePath)
        const visit = (node: ts.Node) => {
            if (
                (ts.isStringLiteral(node) || ts.isNoSubstitutionTemplateLiteral(node)) &&
                MESSAGE_KEY_PATTERN.test(node.text)
            ) {
                const files = references.get(node.text) ?? []
                files.push(relative)
                references.set(node.text, files)
            }
            ts.forEachChild(node, visit)
        }
        visit(sourceFile)
    }
    for (const {relativePath, prefix, callName} of DYNAMIC_KEY_SOURCES) {
        const filePath = path.join(sourceRoot, relativePath)
        const sourceFile = parseSource(filePath)
        const visit = (node: ts.Node) => {
            if (
                ts.isCallExpression(node) &&
                ts.isIdentifier(node.expression) &&
                node.expression.text === callName &&
                node.arguments.length > 0 &&
                (ts.isStringLiteral(node.arguments[0]) ||
                    ts.isNoSubstitutionTemplateLiteral(node.arguments[0]))
            ) {
                const key = `${prefix}${node.arguments[0].text}`
                const files = references.get(key) ?? []
                files.push(relativePath)
                references.set(key, files)
            }
            ts.forEachChild(node, visit)
        }
        visit(sourceFile)
    }
    return references
}

function placeholderSequence(value: string): string[] {
    return Array.from(value.matchAll(PLACEHOLDER_PATTERN), (match) => match[1])
}

describe('generated locale dictionaries', () => {
    it('keeps Chinese and English keys and placeholders aligned', () => {
        const chineseKeys = Object.keys(zhCN).sort()
        const englishKeys = Object.keys(enUS).sort()

        expect(englishKeys).toEqual(chineseKeys)
        for (const key of chineseKeys) {
            const chinese = zhCN[key as keyof typeof zhCN]
            const english = enUS[key as keyof typeof enUS]

            expect(chinese.trim(), `${key} has an empty Chinese message`).not.toBe('')
            expect(english.trim(), `${key} has an empty English message`).not.toBe('')
            expect(
                placeholderSequence(english),
                `${key} changes placeholder order or count`
            ).toEqual(placeholderSequence(chinese))
            expect(CJK_PATTERN.test(english), `${key} still contains Chinese`).toBe(false)
        }
    })

    it('defines every literal message key used by source modules', () => {
        const zhKeys = new Set(Object.keys(zhCN))
        const enKeys = new Set(Object.keys(enUS))
        const missing = Array.from(collectReferencedKeys())
            .filter(([key]) => !zhKeys.has(key) || !enKeys.has(key))
            .map(([key, files]) => `${key} (${Array.from(new Set(files)).join(', ')})`)
            .sort()

        expect(missing).toEqual([])
    })
})
