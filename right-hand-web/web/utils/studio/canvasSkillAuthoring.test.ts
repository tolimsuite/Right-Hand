import { readFileSync } from 'node:fs'
import { describe, expect, it } from 'vitest'
import { readSkillAuthoringFiles } from './canvasSkillAuthoring'

const LEGACY_MANIFEST_FILE = ['aid', 'skill'].join('-') + '.json'

function targetFile(path: string, content: string): File {
  const name = path.split('/').pop() || path
  const file = new File([content], name, { type: 'text/plain' })
  Object.defineProperty(file, 'webkitRelativePath', { value: path })
  return file
}

describe('Skill authoring folder import', () => {
  it('excludes right-hand-skill.json from the reference material', async () => {
    const manifest = '{"generated":"must-not-be-imported"}'
    const material = await readSkillAuthoringFiles([
      targetFile('demo/SKILL.md', '# Main skill'),
      targetFile('demo/system_prompt.md', 'system prompt'),
      targetFile('demo/references/method.md', 'method reference'),
      targetFile('demo/right-hand-skill.json', manifest)
    ])

    expect(material).toContain('文件：SKILL.md')
    expect(material).toContain('文件：system_prompt.md')
    expect(material).toContain('文件：references/method.md')
    expect(material).not.toContain('right-hand-skill.json')
    expect(material).not.toContain(manifest)
  })

  it('keeps the legacy manifest excluded for old directories', async () => {
    const material = await readSkillAuthoringFiles([
      targetFile('legacy/SKILL.md', '# Legacy skill'),
      targetFile(`legacy/${LEGACY_MANIFEST_FILE}`, '{"legacy":true}')
    ])

    expect(material).toContain('文件：SKILL.md')
    expect(material).not.toContain(LEGACY_MANIFEST_FILE)
    expect(material).not.toContain('{"legacy":true}')
  })

  it('does not count a generated manifest against the 66-reference-file limit', async () => {
    const files = [targetFile('limit/SKILL.md', '# Limit skill')]
    for (let index = 0; index < 65; index += 1) {
      files.push(targetFile(`limit/references/ref-${index}.md`, `reference-${index}`))
    }
    files.push(targetFile('limit/right-hand-skill.json', '{"generated":true}'))

    const material = await readSkillAuthoringFiles(files)
    expect(material).toContain('文件：references/ref-64.md')
    expect(material).not.toContain('right-hand-skill.json')
  })

  it('uses the RightHand manifest name in the editor guidance', () => {
    const source = readFileSync(new URL('../../components/studio/skills/StudioSkillDraftEditor.tsx', import.meta.url), 'utf8')
    expect(source).toContain('right-hand-skill.json 在发布时自动生成')
    expect(source).not.toContain(`${LEGACY_MANIFEST_FILE} 在发布时自动生成`)
  })
})
