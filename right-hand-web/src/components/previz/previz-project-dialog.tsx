'use client'

import {Modal, type ModalProps} from 'antd'
import {StudioWorkspaceModalProvider} from '@/components/studio/shell/studio-workspace-modal-provider'
import './previz-project-library-styles'

export function PrevizProjectDialog(props: Omit<ModalProps, 'footer' | 'width' | 'destroyOnHidden'>) {
    return (
        <StudioWorkspaceModalProvider rootClassName="pv-modal pv-project-dialog">
            <Modal {...props} width={920} footer={null} destroyOnHidden />
        </StudioWorkspaceModalProvider>
    )
}
