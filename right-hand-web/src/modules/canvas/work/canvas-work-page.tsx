import { Suspense } from 'react'
import { CaseDetailLoading } from '@/components/case/case-detail-layout'
import { CanvasPublicationPage } from './components/canvas-publication-page'

export default function CanvasWorkPage() {
  return (
    <Suspense fallback={<CaseDetailLoading />}>
      <CanvasPublicationPage />
    </Suspense>
  )
}
