import './RightHandHoverLogo.css'

/** RightHand wordmark used in navigation and login surfaces. */
export default function RightHandHoverLogo({ alt = '右手 AI', className }: { alt?: string; className?: string }) {
  return (
    <span className={className ? `right-hand-hover-logo ${className}` : 'right-hand-hover-logo'} role="img" aria-label={alt}>
      <span className="right-hand-hover-logo__word">右手</span>
      <span className="right-hand-hover-logo__ai">AI</span>
    </span>
  )
}
