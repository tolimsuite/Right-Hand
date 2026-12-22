import { redirect } from 'next/navigation'

/** 旧首页已合并到新首页，保留路径跳转避免旧品牌残留。 */
export default function LegacyIndexPage() {
  redirect('/')
}
