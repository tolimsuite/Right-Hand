'use client'


import { Suspense } from 'react'
import { StoryboardScript } from './components/storyboard-script'
import { useCreateFlowShell } from '~/composables/use-create-flow-shell'
import { useCreationStore } from '~/stores/creation'
import type { StoryboardPanel } from '~/types'

function StoryboardScriptStepClient() {
  const panels = useCreationStore(
    (s) => s.formData.storyboardScript.panels as StoryboardPanel[]
  )
  const shell = useCreateFlowShell()

  function onPanelsChange(v: StoryboardPanel[]) {
    useCreationStore.setState((s) => ({
      formData: {
        ...s.formData,
        storyboardScript: { ...s.formData.storyboardScript, panels: v }
      }
    }))
  }

  return (
    <StoryboardScript
      value={panels}
      editScriptTooltipTargetIndex={shell.storyboardScriptTooltipTargetIndex}
      editScriptTooltipKey={shell.storyboardScriptTooltipKey}
      onChange={onPanelsChange}
      onGoStep={shell.goToStep}
      onGenerationComplete={shell.syncVideoAndDubbingFromScriptPanels}
    />
  )
}

export default function StoryboardScriptStepPage() {
  return (
    <Suspense fallback={null}>
      <StoryboardScriptStepClient />
    </Suspense>
  )
}
