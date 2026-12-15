'use client'

import {useTranslation} from '@/locales'
import {useState} from 'react'
import {message, Modal, Upload} from 'antd'
import {PlusOutlined} from '@ant-design/icons'
import {useStackedModalZIndex} from '@/hooks/use-stacked-modal-z-index'
import './import-reference-image-modal-styles'

export interface ImportReferenceImageModalProps {
    open: boolean
    onOpenChange: (open: boolean) => void
    onImport: (file: File) => void
}

export function ImportReferenceImageModal({
                                              open,
                                              onOpenChange,
                                              onImport
                                          }: ImportReferenceImageModalProps) {
    const translate = useTranslation()
    const [fileList, setFileList] = useState<any[]>([])
    const modalZIndex = useStackedModalZIndex(open)

    const beforeUpload = (file: File) => {
        const isImage = file.type.startsWith('image/')
        if (!isImage) {
            message.error(translate('components.steps.import.reference.image.modal.6d143080'))
            return false
        }
        const isLt10M = file.size / 1024 / 1024 < 10
        if (!isLt10M) {
            message.error(translate('components.steps.import.reference.image.modal.07298e13'))
            return false
        }
        setFileList([file])
        return false
    }

    const handleConfirm = () => {
        if (fileList.length === 0) {
            message.warning(translate('components.steps.import.reference.image.modal.4d375661'))
            return
        }
        onImport(fileList[0].originFileObj || fileList[0])
        onOpenChange(false)
        setFileList([])
    }

    const handleCancel = () => {
        onOpenChange(false)
        setFileList([])
    }

    return (
        <Modal
            open={open}
            title={translate('components.steps.import.reference.image.modal.3a7b7e08')}
            width={600}
            zIndex={modalZIndex}
            wrapClassName="create-flow-modal"
            onOk={handleConfirm}
            onCancel={handleCancel}
        >
            <div className="import-reference-content">
                <Upload
                    fileList={fileList}
                    beforeUpload={beforeUpload}
                    listType="picture-card"
                    maxCount={1}
                    accept="image/*"
                >
                    {fileList.length < 1 ? (
                        <div>
                            <PlusOutlined/>
                            <div
                                style={{marginTop: 8}}>{translate('components.steps.import.reference.image.modal.8394d9a1')}</div>
                        </div>
                    ) : null}
                </Upload>
                <p className="upload-tip">{translate('components.steps.import.reference.image.modal.c6e21b79')}</p>
            </div>
        </Modal>
    )
}

export default ImportReferenceImageModal
