import path from 'node:path'
import {defineConfig} from '@umijs/max'

const src = path.resolve(__dirname, '../src')
const emotionVisionRuntime = path.resolve(src, 'assets/studio/emotion/vision')

export default defineConfig({
    alias: {
        '@': src,
        '~/composables': path.resolve(src, 'hooks'),
        '~': src,
        'next/dynamic': path.resolve(src, 'shims/next-dynamic.tsx'),
        'next/navigation': path.resolve(src, 'shims/next-navigation.ts'),
        'next/link': path.resolve(src, 'shims/next-link.tsx'),
        'next/image': path.resolve(src, 'shims/next-image.tsx'),
        next: path.resolve(src, 'shims/next.ts'),
        '@ant-design/nextjs-registry': path.resolve(src, 'shims/ant-design-nextjs-registry.tsx')
    },
    npmClient: 'npm',
    routes: [],
    chainWebpack(config) {
        config.module
            .rule('emotion-vision-runtime')
            .test(/\.js$/)
            .include.add(emotionVisionRuntime)
            .end()
            .type('asset/resource')
    },
    title: 'Right-Hand'
})
