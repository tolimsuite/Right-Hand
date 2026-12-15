import {createInstance} from 'antd-style'

declare module 'antd-style' {
    interface CustomToken {
        rightHandBrandBlue: string
        rightHandBrandViolet: string
        rightHandBrandYellow: string
    }
}

export const rightHandBrand = {
    rightHandBrandBlue: '#3842ff',
    rightHandBrandViolet: '#757cff',
    rightHandBrandYellow: '#fff191'
} as const

export const rightHandStyle = createInstance({
    key: 'right-hand',
    prefixCls: 'ant',
    speedy: true,
    customToken: rightHandBrand
})

export const {
    ThemeProvider,
    StyleProvider,
    createStyles,
    createGlobalStyle,
    createStaticStyles,
    css,
    cx,
    keyframes,
    styleManager,
    useTheme,
    cssVar,
    responsive
} = rightHandStyle
