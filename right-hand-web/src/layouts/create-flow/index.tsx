'use client'


import { HtmlShellClass } from '@/components/app/html-shell-class'
import { usePathname, useSearchParams } from 'next/navigation'
import { Suspense } from 'react'
import CreateFlowShell from '~/components/create/create-flow-shell'
import { PublicProjectPreviewProvider } from '~/components/create/project-preview/public-project-preview-provider'
import { isPublicProjectPreviewQuery } from '~/utils/public-project-preview-navigation'
import './create-layout.css'

export default function CreateLayout({ children }: { children: React.ReactNode }) {
  return (
    <Suspense fallback={null}>
      <CreateLayoutContent>{children}</CreateLayoutContent>
    </Suspense>
  )
}

function CreateLayoutContent({ children }: { children: React.ReactNode }) {
  const pathname = usePathname() ?? ''
  const searchParams = useSearchParams()
  const normalized = pathname.replace(/\/+$/, '') || '/'
  if (normalized === '/create') {
    return <>{children}</>
  }
  if (normalized === '/create/studio') {
    return (
      <>
        <HtmlShellClass classes="app-shell-create layout-create-flow app-shell-studio" />
        {children}
      </>
    )
  }
  if (isPublicProjectPreviewQuery(searchParams)) {
    return (
      <>
        <HtmlShellClass classes="app-shell-create layout-create-flow" />
        <PublicProjectPreviewProvider>
          <CreateFlowShell>{children}</CreateFlowShell>
        </PublicProjectPreviewProvider>
      </>
    )
  }
  return (
    <>
      <HtmlShellClass classes="app-shell-create layout-create-flow" />
      <CreateFlowShell>{children}</CreateFlowShell>
    </>
  )
}
