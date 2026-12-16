'use client'

import {useTranslation} from '@/locales'
import {DownOutlined, ThunderboltOutlined} from '@ant-design/icons'
import {Button, Input} from 'antd'
import {useEffect, useState} from 'react'
import RichTextEditor from '@/components/share/editor/rich-text-editor'
import {SettingSelectField} from '@/components/steps/setting-select-field'
import {PROMPT_TYPE, resolvePromptSelection, usePromptDictionary} from '@/hooks/use-prompt-dictionary'
import {htmlPlainTextLength} from '@/utils/html-plain'
import './storyboard-left-panel-styles'

type SideSettingKey =
    'composition' | 'shotSize' | 'cameraAngle' | 'focalLength' | 'colorTone' | 'lighting' | 'technique'

type PromptSelection = {key: string; value: string} | null

export function StoryboardLeftPanel() {
    const translate = useTranslation()
    const [activeTab, setActiveTab] = useState<'generate' | 'dialogue' | 'grid'>('generate')
    const [sbPrompt, setSbPrompt] = useState('')
    const sbPromptPlainLen = htmlPlainTextLength(sbPrompt)

    const [settingsExpanded, setSettingsExpanded] = useState(false)
    const [activeSettingKey, setActiveSettingKey] = useState<SideSettingKey | null>(null)
    const [compositionDesc, setCompositionDesc] = useState('')
    const [selectedComposition, setSelectedComposition] = useState<PromptSelection>(null)
    const [selectedShotSize, setSelectedShotSize] = useState<PromptSelection>(null)
    const [selectedCameraAngle, setSelectedCameraAngle] = useState<PromptSelection>(null)
    const [selectedFocalLength, setSelectedFocalLength] = useState<PromptSelection>(null)
    const [selectedColorTone, setSelectedColorTone] = useState<PromptSelection>(null)
    const [selectedLighting, setSelectedLighting] = useState<PromptSelection>(null)
    const [selectedTechnique, setSelectedTechnique] = useState<PromptSelection>(null)

    const {
        ensureLoaded,
        compositionOptions,
        shotSizeOptions,
        cameraAngleOptions,
        focalLengthOptions,
        colorToneOptions,
        lightingOptions,
        techniqueOptions
    } = usePromptDictionary()

    useEffect(() => {
        void ensureLoaded()
    }, [])

    function copyCompositionDesc() {
        const t = compositionDesc?.trim()
        if (!t) return
        void navigator.clipboard.writeText(t)
    }

    function migrate(
        cur: PromptSelection,
        opts: {key: string; value: string; image?: string}[],
        type: string,
        set: (v: PromptSelection) => void
    ) {
        if (!cur) return
        const n = resolvePromptSelection(cur, opts, type)
        if (n && (n.key !== cur.key || n.value !== cur.value)) set(n)
    }

    useEffect(() => {
        migrate(selectedComposition, compositionOptions, PROMPT_TYPE.composition, setSelectedComposition)
    }, [compositionOptions, selectedComposition])
    useEffect(() => {
        migrate(selectedShotSize, shotSizeOptions, PROMPT_TYPE.shot_size, setSelectedShotSize)
    }, [shotSizeOptions, selectedShotSize])
    useEffect(() => {
        migrate(selectedCameraAngle, cameraAngleOptions, PROMPT_TYPE.camera_angle, setSelectedCameraAngle)
    }, [cameraAngleOptions, selectedCameraAngle])
    useEffect(() => {
        migrate(selectedFocalLength, focalLengthOptions, PROMPT_TYPE.focal_length, setSelectedFocalLength)
    }, [focalLengthOptions, selectedFocalLength])
    useEffect(() => {
        migrate(selectedColorTone, colorToneOptions, PROMPT_TYPE.color_tone, setSelectedColorTone)
    }, [colorToneOptions, selectedColorTone])
    useEffect(() => {
        migrate(selectedLighting, lightingOptions, PROMPT_TYPE.lighting, setSelectedLighting)
    }, [lightingOptions, selectedLighting])
    useEffect(() => {
        migrate(selectedTechnique, techniqueOptions, PROMPT_TYPE.exposure_blur, setSelectedTechnique)
    }, [techniqueOptions, selectedTechnique])

    const dictSelects: Array<{
        key: SideSettingKey
        label: string
        placeholder: string
        panelTitle: string
        value: PromptSelection
        options: {key: string; value: string; image?: string}[]
        set: (v: PromptSelection) => void
    }> = [
        {
            key: 'cameraAngle',
            label: translate('components.steps.storyboard.left.panel.d8634fd3'),
            placeholder: translate('components.steps.storyboard.left.panel.2b514581'),
            panelTitle: translate('components.steps.storyboard.left.panel.73b0025a'),
            value: selectedCameraAngle,
            options: cameraAngleOptions,
            set: setSelectedCameraAngle
        },
        {
            key: 'focalLength',
            label: translate('components.steps.storyboard.left.panel.ebb2a33a'),
            placeholder: translate('components.steps.storyboard.left.panel.2a307bf2'),
            panelTitle: translate('components.steps.storyboard.left.panel.fa72fa7f'),
            value: selectedFocalLength,
            options: focalLengthOptions,
            set: setSelectedFocalLength
        },
        {
            key: 'colorTone',
            label: translate('components.steps.storyboard.left.panel.2c75f617'),
            placeholder: translate('components.steps.storyboard.left.panel.c34c371c'),
            panelTitle: translate('components.steps.storyboard.left.panel.ef5e4313'),
            value: selectedColorTone,
            options: colorToneOptions,
            set: setSelectedColorTone
        },
        {
            key: 'lighting',
            label: translate('components.steps.storyboard.left.panel.06f095e9'),
            placeholder: translate('components.steps.storyboard.left.panel.220b91db'),
            panelTitle: translate('components.steps.storyboard.left.panel.79b025e6'),
            value: selectedLighting,
            options: lightingOptions,
            set: setSelectedLighting
        },
        {
            key: 'technique',
            label: translate('components.steps.storyboard.left.panel.aa39191b'),
            placeholder: translate('components.steps.storyboard.left.panel.56daf246'),
            panelTitle: translate('components.steps.storyboard.left.panel.30611e63'),
            value: selectedTechnique,
            options: techniqueOptions,
            set: setSelectedTechnique
        }
    ]

    return (
        <div className="sb-left">
            <div className="sb-left-tabs">
                <button
                    type="button"
                    className={`sb-left-tab${activeTab === 'generate' ? ' active' : ''}`}
                    onClick={() => setActiveTab('generate')}
                >
                    {translate('components.steps.storyboard.left.panel.d445acb5')}
                </button>
                <button
                    type="button"
                    className={`sb-left-tab${activeTab === 'dialogue' ? ' active' : ''}`}
                    onClick={() => setActiveTab('dialogue')}
                >
                    {translate('components.steps.storyboard.left.panel.e0aa7452')}
                </button>
                <button
                    type="button"
                    className={`sb-left-tab${activeTab === 'grid' ? ' active' : ''}`}
                    onClick={() => setActiveTab('grid')}
                >
                    {translate('components.steps.storyboard.left.panel.033303a1')}
                </button>
            </div>

            <div className="sb-left-section">
                <div className="sb-left-header">
                    <div className="sb-left-title">
                        <span className="sb-badge">{translate('components.steps.storyboard.left.panel.6671c9b5')}</span>
                        <span className="sb-name">{translate('components.steps.storyboard.left.panel.e62776b1')}</span>
                    </div>
                    <Button size="small" type="primary" className="sb-generate-prompt" icon={<ThunderboltOutlined />}>
                        {translate('components.steps.storyboard.left.panel.e35725a2')}
                    </Button>
                </div>

                <div className="sb-left-grid">
                    <div className="sb-left-grid-col sb-left-grid-col-labels">
                        <div className="sb-left-label">
                            {translate('components.steps.storyboard.left.panel.9b3f6f21')}
                        </div>
                        <div className="sb-left-label">
                            {translate('components.steps.storyboard.left.panel.f07d3c17')}
                        </div>
                        <div className="sb-left-label">
                            {translate('components.steps.storyboard.left.panel.fc405cb4')}
                        </div>
                        <div className="sb-left-label">
                            {translate('components.steps.storyboard.left.panel.aa90484c')}
                        </div>
                    </div>

                    <div className="sb-left-grid-col">
                        <button type="button" className="sb-import-card">
                            <div className="sb-import-icon">+</div>
                            <div className="sb-import-text">
                                {translate('components.steps.storyboard.left.panel.f0b8b843')}
                            </div>
                        </button>
                        <button type="button" className="sb-import-card">
                            <div className="sb-import-icon">+</div>
                            <div className="sb-import-text">
                                {translate('components.steps.storyboard.left.panel.32869c19')}
                            </div>
                        </button>
                        <button type="button" className="sb-import-card">
                            <div className="sb-import-icon">+</div>
                            <div className="sb-import-text">
                                {translate('components.steps.storyboard.left.panel.f88568e2')}
                            </div>
                        </button>
                        <div className="sb-other-row">
                            <button type="button" className="sb-other-card">
                                <div className="sb-import-icon">+</div>
                                <div className="sb-import-text">
                                    {translate('components.steps.storyboard.left.panel.01e7b4cc')}
                                </div>
                            </button>
                            <button type="button" className="sb-other-card">
                                <div className="sb-import-icon">+</div>
                                <div className="sb-import-text">
                                    {translate('components.steps.storyboard.left.panel.e02bd0d9')}
                                </div>
                            </button>
                            <button type="button" className="sb-other-card">
                                <div className="sb-import-icon">+</div>
                                <div className="sb-import-text">
                                    {translate('components.steps.storyboard.left.panel.4b674b2c')}
                                </div>
                            </button>
                            <button type="button" className="sb-other-card">
                                <div className="sb-import-icon">+</div>
                                <div className="sb-import-text">
                                    {translate('components.steps.storyboard.left.panel.52c4de1c')}
                                </div>
                            </button>
                        </div>
                    </div>

                    <div className="sb-left-grid-col sb-left-side sb-left-side--dict">
                        <div className="sb-select">
                            <div className="sb-select-label">
                                {translate('components.steps.storyboard.left.panel.60b805c4')}
                            </div>
                            <SettingSelectField
                                modelValue={selectedComposition}
                                options={compositionOptions}
                                placeholder={translate('components.steps.storyboard.left.panel.62654206')}
                                panelTitle={translate('components.steps.storyboard.left.panel.14a9f765')}
                                open={activeSettingKey === 'composition'}
                                onOpenChange={(v: boolean) => setActiveSettingKey(v ? 'composition' : null)}
                                onModelValueChange={(v) => setSelectedComposition(v)}
                            />
                            <Input.TextArea
                                value={compositionDesc}
                                onChange={(e) => setCompositionDesc(e.target.value)}
                                autoSize={{minRows: 2, maxRows: 4}}
                                placeholder={translate('components.steps.storyboard.left.panel.730435af')}
                                className="sb-composition-desc"
                            />
                            <div className="sb-select-actions">
                                <Button size="small" type="text" onClick={copyCompositionDesc}>
                                    {translate('components.steps.storyboard.left.panel.16fafb4f')}
                                </Button>
                                <Button size="small" type="text" danger onClick={() => setCompositionDesc('')}>
                                    {translate('components.steps.storyboard.left.panel.274c0925')}
                                </Button>
                            </div>
                        </div>

                        <div className="sb-select">
                            <div className="sb-select-label">
                                {translate('components.steps.storyboard.left.panel.d56da378')}
                            </div>
                            <SettingSelectField
                                modelValue={selectedShotSize}
                                options={shotSizeOptions}
                                placeholder={translate('components.steps.storyboard.left.panel.87646b8d')}
                                panelTitle={translate('components.steps.storyboard.left.panel.fb5e468f')}
                                open={activeSettingKey === 'shotSize'}
                                onOpenChange={(v: boolean) => setActiveSettingKey(v ? 'shotSize' : null)}
                                onModelValueChange={(v) => setSelectedShotSize(v)}
                            />
                        </div>

                        {settingsExpanded
                            ? dictSelects.map((item) => (
                                  <div className="sb-select" key={item.key}>
                                      <div className="sb-select-label">{item.label}</div>
                                      <SettingSelectField
                                          modelValue={item.value}
                                          options={item.options}
                                          placeholder={item.placeholder}
                                          panelTitle={item.panelTitle}
                                          open={activeSettingKey === item.key}
                                          onOpenChange={(v: boolean) => setActiveSettingKey(v ? item.key : null)}
                                          onModelValueChange={(v) => item.set(v)}
                                      />
                                  </div>
                              ))
                            : null}

                        <button type="button" className="sb-expand" onClick={() => setSettingsExpanded((v) => !v)}>
                            <span>
                                {settingsExpanded
                                    ? translate('components.steps.storyboard.left.panel.ca6af83f')
                                    : translate('components.steps.storyboard.left.panel.33193a16')}
                            </span>
                            <DownOutlined className={settingsExpanded ? 'sb-expand-icon--open' : ''} />
                        </button>
                    </div>
                </div>

                <div className="sb-prompt">
                    <RichTextEditor
                        value={sbPrompt}
                        onChange={setSbPrompt}
                        minHeight="160px"
                        maxLength={3000}
                        placeholder={translate('components.steps.storyboard.left.panel.84432b10')}
                    />
                    <div className="sb-char-count">{sbPromptPlainLen}/3000</div>
                </div>

                <div className="sb-bottom">
                    <div className="sb-bottom-row">
                        <div className="sb-pill">{translate('components.steps.storyboard.left.panel.f228ef9a')}</div>
                        <div className="sb-pill">16:9</div>
                        <div className="sb-pill">{translate('components.steps.storyboard.left.panel.c4730794')}</div>
                        <div className="sb-pill">3k</div>
                    </div>
                    <Button type="primary" block className="sb-generate-btn">
                        {translate('components.steps.storyboard.left.panel.e32e0c2c')}
                    </Button>
                </div>
            </div>
        </div>
    )
}

export default StoryboardLeftPanel
