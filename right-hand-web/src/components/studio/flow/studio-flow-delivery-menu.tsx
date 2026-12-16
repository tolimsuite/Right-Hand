'use client'

import {useTranslation} from '@/locales'
import {Button, Dropdown, Tooltip} from 'antd'
import {ExportOutlined} from '@ant-design/icons'
import {useStudioFlowPublishExportContext} from './studio-flow-publish-export-provider'

export function StudioFlowDeliveryMenu({compact = false, disabled = false}: {compact?: boolean; disabled?: boolean}) {
    const translate = useTranslation()
    const publishExport = useStudioFlowPublishExportContext()
    if (!publishExport) return null

    const {
        exportMenuOpen,
        onExportMenuOpenChange,
        previewExportBusy,
        onExportFullVideo,
        onExportSegments,
        publishToCasePlazaDisabled,
        publishToCasePlazaTooltip,
        getPublishTooltipPopupContainer,
        onPublishToCasePlaza
    } = publishExport

    const menu = (
        <div
            className="studio-flow-delivery-menu"
            role="menu"
            aria-label={translate('components.studio.flow.studio.flow.delivery.menu.ab005a80')}
        >
            <div className="studio-flow-delivery-menu__title">
                {translate('components.studio.flow.studio.flow.delivery.menu.ab005a80')}
            </div>
            <button
                type="button"
                className="studio-flow-delivery-menu__btn"
                role="menuitem"
                disabled={previewExportBusy}
                onClick={() => void onExportFullVideo()}
            >
                {translate('components.studio.flow.studio.flow.delivery.menu.7b72bde2')}
            </button>
            <button
                type="button"
                className="studio-flow-delivery-menu__btn studio-flow-delivery-menu__btn--secondary"
                role="menuitem"
                disabled={previewExportBusy}
                onClick={() => void onExportSegments()}
            >
                {translate('components.studio.flow.studio.flow.delivery.menu.c4b94fe5')}
            </button>
            {publishToCasePlazaDisabled ? (
                <Tooltip
                    title={publishToCasePlazaTooltip}
                    placement="left"
                    styles={{root: {zIndex: 11000, maxWidth: '280px'}}}
                    getPopupContainer={getPublishTooltipPopupContainer}
                >
                    <span className="studio-flow-delivery-menu__btn-wrap">
                        <button
                            type="button"
                            className="studio-flow-delivery-menu__btn studio-flow-delivery-menu__btn--secondary"
                            role="menuitem"
                            disabled
                        >
                            {translate('components.studio.flow.studio.flow.delivery.menu.9808817b')}
                        </button>
                    </span>
                </Tooltip>
            ) : (
                <button
                    type="button"
                    className="studio-flow-delivery-menu__btn studio-flow-delivery-menu__btn--secondary"
                    role="menuitem"
                    disabled={previewExportBusy}
                    onClick={onPublishToCasePlaza}
                >
                    {translate('components.studio.flow.studio.flow.delivery.menu.9808817b')}
                </button>
            )}
        </div>
    )

    return (
        <Dropdown
            open={exportMenuOpen}
            trigger={['click']}
            placement="bottomRight"
            disabled={disabled}
            classNames={{root: 'studio-flow-delivery-dropdown'}}
            onOpenChange={(open) => void onExportMenuOpenChange(open)}
            popupRender={() => menu}
        >
            <Button
                type={compact ? 'default' : 'primary'}
                size={compact ? 'middle' : 'small'}
                className={compact ? 'studio-flow-delivery-trigger--compact' : 'studio-flow-delivery-trigger'}
                icon={<ExportOutlined />}
                disabled={disabled || previewExportBusy}
                loading={previewExportBusy}
            >
                {compact
                    ? translate('components.studio.flow.studio.flow.delivery.menu.25af97b6')
                    : translate('components.studio.flow.studio.flow.delivery.menu.7618b0e0')}
            </Button>
        </Dropdown>
    )
}
