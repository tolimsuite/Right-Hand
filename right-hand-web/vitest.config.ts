import { fileURLToPath } from 'node:url';
import { defineConfig } from 'vitest/config';

export default defineConfig({
  resolve: {
    alias: [
      {
        find: /^~\/(?!composables\/)/,
        replacement: `${fileURLToPath(new URL('./src', import.meta.url))}/`,
      },
      {
        find: /^~\/composables\//,
        replacement: `${fileURLToPath(new URL('./src/hooks', import.meta.url))}/`,
      },
      {
        find: /^@\//,
        replacement: `${fileURLToPath(new URL('./src', import.meta.url))}/`,
      },
      {
        find: /^next$/,
        replacement: fileURLToPath(new URL('./src/shims/next.ts', import.meta.url)),
      },
      {
        find: /^next\/dynamic$/,
        replacement: fileURLToPath(new URL('./src/shims/next-dynamic.tsx', import.meta.url)),
      },
      {
        find: /^next\/navigation$/,
        replacement: fileURLToPath(new URL('./src/shims/next-navigation.ts', import.meta.url)),
      },
      {
        find: /^next\/link$/,
        replacement: fileURLToPath(new URL('./src/shims/next-link.tsx', import.meta.url)),
      },
      {
        find: /^next\/image$/,
        replacement: fileURLToPath(new URL('./src/shims/next-image.tsx', import.meta.url)),
      },
      {
        find: /^@ant-design\/nextjs-registry$/,
        replacement: fileURLToPath(
          new URL('./src/shims/ant-design-nextjs-registry.tsx', import.meta.url),
        ),
      },
    ],
  },
  test: {
    environment: 'jsdom',
    include: ['src/**/*.test.ts', 'src/**/*.test.tsx'],
  },
});
