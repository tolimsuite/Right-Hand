import { StarFilled } from '@ant-design/icons'

export const LOCAL_STUDIO_CREDITS = 120

export function StudioCreditMenuPanel({ balance }: { balance: number }) {
  return (
    <section className="studio-credit-menu" aria-label="积分">
      <header className="studio-credit-menu__header">
        <span>本地积分</span>
        <small>本地体验额度</small>
      </header>
      <div className="studio-credit-menu__balance">
        <span className="studio-credit-menu__coin" aria-hidden>
          <StarFilled />
        </span>
        <strong>{balance.toLocaleString('zh-CN')}</strong>
        <small>可用</small>
      </div>
      <p className="studio-credit-menu__note">仅用于本地画布体验，不产生真实扣费。</p>
    </section>
  )
}
