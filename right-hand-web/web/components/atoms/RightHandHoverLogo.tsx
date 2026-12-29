import './RightHandHoverLogo.css'
import logoMod from '~/assets/img/home/logo.svg'
import { assetUrl } from '~/utils/assetUrl'

const logoUrl = assetUrl(logoMod)

/** RightHand brand icon used in navigation and login surfaces. */
export default function RightHandHoverLogo({ alt = '右手 AI', className }: { alt?: string; className?: string }) {
  return (
    <span className={className ? `right-hand-hover-logo ${className}` : 'right-hand-hover-logo'} role="img" aria-label={alt}>
      <img className="right-hand-hover-logo__svg" src={logoUrl} alt={alt} draggable={false} />
    </span>
  )
}
