'use client'

import {GlobalOutlined} from '@ant-design/icons'
import {Button} from 'antd'
import {useLocale, useLocaleSwitcher, useTranslation} from '@/locales'
import {createStyles} from '@/styles/antd-style'

const useStyles = createStyles(({token}) => ({
    switchButton: {
        position: 'fixed',
        right: token.paddingXL,
        bottom: token.paddingXL,
        zIndex: 10
    }
}))

export function LocaleSwitch() {
    const translate = useTranslation()
    const locale = useLocale()
    const switchLocale = useLocaleSwitcher()
    const {styles} = useStyles()
    const nextLocale = locale === 'zh-CN' ? 'en-US' : 'zh-CN'

    return (
        <Button
            className={styles.switchButton}
            icon={<GlobalOutlined/>}
            shape="round"
            aria-label={translate('locale.aria.switch')}
            title={translate(
                nextLocale === 'zh-CN' ? 'locale.action.switch_to_zh' : 'locale.action.switch_to_en'
            )}
            onClick={() => {
                void switchLocale(nextLocale)
            }}
        >
            {translate(nextLocale === 'zh-CN' ? 'locale.label.zh_cn' : 'locale.label.en_us')}
        </Button>
    )
}
