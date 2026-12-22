import { notFound } from 'next/navigation'

/** RightHand 已移除邀请/裂变业务，保留旧路由为不可达。 */
export default function InvitePage() {
  notFound()
}
