import { createGlobalStyle } from '@/styles/antd-style'
import { registerGlobalStyle } from '@/styles/global-style-registry'

const OwnStyles = createGlobalStyle`
:root {
  --studio-surface-enter-duration: 220ms;
  --studio-surface-exit-duration: 220ms;
  --studio-surface-enter-ease: cubic-bezier(0.23, 1, 0.32, 1);
  --studio-surface-exit-ease: cubic-bezier(0.755, 0.05, 0.855, 0.06);
}
@keyframes studio-canvas-surface-reveal {
  from {
    opacity: 0;
    translate: 0 var(--studio-canvas-surface-offset, 4px);
  }
  to {
    opacity: 1;
    translate: none;
  }
}
@media (prefers-reduced-motion: no-preference) {
  .canvas-workspace--free .canvas :where(
    .context-menu,
    .pane-context-menu__root,
    .pane-context-menu__flyout,
    .studio-pane-context-menu__nested,
    .node-empty-next-steps__rail,
    .selection-toolbar,
    .group-toolbar,
    .grid-storyboard-toolbar,
    .image-edit-dock,
    .video-edit-dock,
    .video-clip-dock,
    .touch-edit-dock
  ) {
    animation: studio-canvas-surface-reveal 170ms var(--studio-surface-enter-ease);
  }
  .canvas-workspace--free .canvas :where(
    .node-empty-next-steps__rail,
    .image-edit-dock--bottom,
    .video-clip-dock
  ) {
    --studio-canvas-surface-offset: -4px;
  }
}
@keyframes studio-canvas-surface-dismiss {
  to {
    opacity: 0;
    translate: 0 var(--studio-canvas-dismiss-offset, 4px);
  }
}
.canvas-workspace--free .canvas [data-canvas-exiting] {
  pointer-events: none !important;
}
@media (prefers-reduced-motion: no-preference) {
  .canvas-workspace--free .canvas [data-canvas-exiting] {
    animation: studio-canvas-surface-dismiss 160ms cubic-bezier(0.4, 0, 0.7, 1) both;
  }
}
.canvas-workspace--free .canvas [data-canvas-exiting][data-placement='bottom'] {
  --studio-canvas-dismiss-offset: -4px;
}
@keyframes studio-surface-expand {
  from {
    opacity: 0;
    transform: scaleY(0.8);
  }
  to {
    opacity: 1;
    transform: scaleY(1);
  }
}
@keyframes studio-surface-collapse {
  from {
    opacity: 1;
    transform: scaleY(1);
  }
  to {
    opacity: 0;
    transform: scaleY(0.8);
  }
}
@keyframes studio-surface-expand-x {
  from {
    opacity: 0;
    transform: scaleX(0.8);
  }
  to {
    opacity: 1;
    transform: scaleX(1);
  }
}
@keyframes studio-surface-presence {
  from,
  to {
    opacity: 1;
  }
}
:is(html[data-canvas-free-theme], .pv-modal) .ant-modal:is(.ant-zoom-enter, .ant-zoom-appear, .ant-zoom-leave) {
  transform: none !important;
  animation: none !important;
}
:is(html[data-canvas-free-theme], .pv-modal) .ant-modal:is(.ant-zoom-enter, .ant-zoom-appear) {
  opacity: 0;
}
:is(html[data-canvas-free-theme], .pv-modal) .ant-modal:is(.ant-zoom-enter-active, .ant-zoom-appear-active, .ant-zoom-leave-active) {
  opacity: 1;
  animation: studio-surface-presence var(--studio-surface-enter-duration) linear both !important;
}
:is(html[data-canvas-free-theme], .pv-modal) .ant-modal:is(.ant-zoom-enter-active, .ant-zoom-appear-active) .ant-modal-container {
  transform-origin: center top;
  animation: studio-surface-expand var(--studio-surface-enter-duration) var(--studio-surface-enter-ease) both;
}
:is(html[data-canvas-free-theme], .pv-modal) .ant-modal.ant-zoom-leave-active .ant-modal-container {
  transform-origin: center top;
  pointer-events: none;
  animation: studio-surface-collapse var(--studio-surface-exit-duration) var(--studio-surface-exit-ease) both;
}
@media (prefers-reduced-motion: reduce) {
  :is(html[data-canvas-free-theme], .pv-modal) .ant-modal:is(.ant-zoom-enter, .ant-zoom-appear, .ant-zoom-leave),
  :is(html[data-canvas-free-theme], .pv-modal) .ant-modal:is(.ant-zoom-enter-active, .ant-zoom-appear-active, .ant-zoom-leave-active),
  :is(html[data-canvas-free-theme], .pv-modal) .ant-modal:is(.ant-zoom-enter, .ant-zoom-appear, .ant-zoom-leave) .ant-modal-container {
    animation: none !important;
    opacity: 1;
  }
}
`

registerGlobalStyle('components/studio/theme/studio-surface-motion-styles', OwnStyles)
