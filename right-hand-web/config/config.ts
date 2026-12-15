import { defineConfig } from '@umijs/max';
import path from 'node:path';

import routes from './routes';

const src = path.resolve(__dirname, '../src');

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
    '@ant-design/nextjs-registry': path.resolve(src, 'shims/ant-design-nextjs-registry.tsx'),
  },
  antd: {},
  esbuildMinifyIIFE: true,
  favicons: ['/favicon.svg', '/favicon.ico'],
  hash: true,
  links: [
    { rel: 'apple-touch-icon', href: '/apple-touch-icon.png', sizes: '180x180' },
  ],
  npmClient: 'npm',
  routes,
  tailwindcss: {},
  title: 'Right-Hand',
});
