import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'
import AutoImport from 'unplugin-auto-import/vite'
import Components from 'unplugin-vue-components/vite'
import { ElementPlusResolver } from 'unplugin-vue-components/resolvers'

export default defineConfig(({ command }) => ({
  plugins: [
    vue(),
    // Element Plus 按需自动引入（组件 + 指令 + 样式）——**仅在 build 时启用**。
    //
    // 原因：在 vite dev 开发模式下，按需引入会把原本 1 个预打包整包拆成上百个
    // node_modules 模块请求（实测单次会话 165 个），首进每个页面都要重新拉一批
    // CSS/JS，开发环境明显更卡。生产构建才需要按需来减小包体积。
    // 所以 dev 走 main.js 里的全量 app.use(ElementPlus)（见 main.js 的 DEV 分支）。
    //
    // AutoImport（ElMessage / ElMessageBox / v-loading 等 API）dev 与 build 都开着：
    // 它只是往文件里补 import，dev 下会命中 vite 预打包后的单个 element-plus 依赖，不会产生大量请求。
    AutoImport({
      resolvers: [ElementPlusResolver({ directives: true })],
      imports: ['vue', 'vue-router', 'pinia'],
      dts: 'src/auto-imports.d.ts'
    }),
    ...(command === 'build'
      ? [
          Components({
            resolvers: [ElementPlusResolver({ directives: true })],
            dts: 'src/components.d.ts',
            dirs: []   // 不自动注册本地 components/ 目录，保持各页面显式 import
          })
        ]
      : [])
  ],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  },
  server: {
    port: 5175,
    strictPort: true,
    proxy: {
      '/api': {
        target: 'http://localhost:8088',
        changeOrigin: true
      },
      '/avatars': {
        target: 'http://localhost:8088',
        changeOrigin: true
      }
    }
  },
  build: {
    target: 'es2020',
    chunkSizeWarningLimit: 900,
    rollupOptions: {
      output: {
        // 手动分包：把不常变动的第三方库拆出来，利用浏览器长缓存
        manualChunks(id) {
          if (id.includes('node_modules')) {
            if (id.includes('echarts') || id.includes('zrender')) return 'vendor-echarts'
            if (id.includes('element-plus') || id.includes('@element-plus')) return 'vendor-element'
            if (id.includes('@vue') || id.includes('/vue/') || id.includes('vue-router') || id.includes('pinia')) return 'vendor-vue'
            if (id.includes('axios') || id.includes('dayjs')) return 'vendor-utils'
            return 'vendor'
          }
        }
      }
    }
  }
}))
