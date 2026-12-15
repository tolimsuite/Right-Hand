'use client'

import Link from 'next/link'
import { useRouter } from 'next/navigation'
import { useEffect } from 'react'

export default function LegacyUserPage() {
  const router = useRouter()
  useEffect(() => { router.replace('/') }, [router])
  return <Link href="/">返回首页</Link>
}
