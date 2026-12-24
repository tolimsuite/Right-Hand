import './app-loading-indicator.css'

export function AppLoadingIndicator({ label, brand, inline = false }: { label: string; brand?: string; inline?: boolean }) {
  return <div className={`right-hand-loading-indicator${inline ? ' right-hand-loading-indicator--inline' : ''}`}>
    <div className="right-hand-loading-indicator__copy">
      {brand ? <span className="right-hand-loading-indicator__brand">{brand}</span> : null}
      <span className="right-hand-loading-indicator__label">{label}</span>
    </div>
    <div className="right-hand-loading-indicator__bar" aria-hidden="true"><i /></div>
  </div>
}
