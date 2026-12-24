import path from 'node:path'
import { fileURLToPath } from 'node:url'
const here = path.dirname(fileURLToPath(import.meta.url))
const repo = path.resolve(here, '..', '..').replace(/\\/g, '/')
const root = repo + '/right-hand-web/web/'
const frontTest = (here + '/front-matrix.test.ts').replace(/\\/g, '/')
export default {
  resolve: { alias: [
    { find: /^~\/composables\/(.*)$/, replacement: root + 'hooks/$1' },
    { find: /^~\/(.*)$/, replacement: root + '$1' },
    { find: /^@\/(.*)$/, replacement: root + '$1' }
  ] },
  test: { root, include: [frontTest], testTimeout: 600000 }
}
