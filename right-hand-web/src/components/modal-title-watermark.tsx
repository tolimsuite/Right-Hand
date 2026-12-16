'use client'

import {createStaticStyles, cx} from '@/styles/antd-style'

const styles = createStaticStyles(({css}) => ({
    root: css`
        position: relative;
        display: flex;
        align-items: center;
        justify-content: center;
        min-height: 2.25rem;
        margin: var(--ant-margin-sm) 0 var(--ant-margin);

        .modal-title-watermark__bg {
            position: absolute;
            top: 50%;
            left: 50%;
            color: var(--v10-brand, var(--ant-color-primary));
            background: linear-gradient(
                270deg,
                var(--v10-brand, var(--ant-color-primary)),
                var(--v10-text, var(--ant-color-text))
            );
            background-clip: text;
            font-family: AlimamaShuHeiTi-Bold, system-ui, sans-serif;
            font-size: 3rem;
            letter-spacing: 0.25rem;
            line-height: 1;
            text-transform: uppercase;
            white-space: nowrap;
            opacity: 0.2;
            transform: translate(-50%, -50%);
            pointer-events: none;
            user-select: none;
            -webkit-background-clip: text;
            -webkit-text-fill-color: transparent;
        }

        .modal-title-watermark__text {
            position: relative;
            z-index: 1;
            margin-top: var(--ant-margin-sm);
            color: var(--v10-text, var(--ant-color-text));
            font-family: AlimamaShuHeiTi-Bold, system-ui, sans-serif;
            font-size: var(--ant-font-size-heading-3);
            font-weight: 700;
            line-height: 1.25;
        }
    `
}))

export interface ModalTitleWatermarkProps {
    title: string
    watermark?: string
}

export function ModalTitleWatermark({title, watermark = 'CHOICE'}: ModalTitleWatermarkProps) {
    return (
        <div className={cx('modal-title-watermark', styles.root)}>
            <span className="modal-title-watermark__bg" aria-hidden="true">
                {watermark}
            </span>
            <span className="modal-title-watermark__text">{title}</span>
        </div>
    )
}

export default ModalTitleWatermark
