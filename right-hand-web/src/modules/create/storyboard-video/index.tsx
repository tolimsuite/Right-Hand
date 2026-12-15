'use client'


import { Suspense } from 'react'
import { StoryboardVideo } from './components/storyboard-video'
import { useCreateFlowShell } from '~/composables/use-create-flow-shell'
import { useCreationStore } from '~/stores/creation'
import type { StoryboardPanel,StoryboardVideoPanel } from '~/types'
function StoryboardVideoStepClient() {
  const videoPanels = useCreationStore(
    (s) => s.formData.storyboardVideo.panels as StoryboardVideoPanel[]
  )
  const storyboardScriptPanelsForVideo = useCreationStore(
    (s) => s.formData.storyboardScript.panels as StoryboardPanel[]
  )
  const shell = useCreateFlowShell()

  function onPanelsChange(v: StoryboardVideoPanel[]) {
    useCreationStore.setState((s) => ({
      formData: {
        ...s.formData,
        storyboardVideo: { ...s.formData.storyboardVideo, panels: v }
      }
    }))
  }

  return (
    <StoryboardVideo
      value={videoPanels}
      description="将分镜转为动态视频，批量提交出片任务"
      storyboardScriptPanels={storyboardScriptPanelsForVideo}
      onChange={onPanelsChange}
      onGoStep={shell.goToStep}
      onJumpToStoryboardScript={shell.jumpToStoryboardScriptFromVideo}
    />
  )
}

export default function StoryboardVideoStepPage() {
  return (
    <Suspense fallback={null}>
      <StoryboardVideoStepClient />
    </Suspense>
  )
}
