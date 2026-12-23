import { after } from 'node:test'
import { createServer } from 'vite'
const vite = await createServer({
  server: { hmr: false, ws: false, middlewareMode: true, watch: null },
  appType: 'custom',
  optimizeDeps: { noDiscovery: true },
})
after(() => vite.close())
export const load = (path) => vite.ssrLoadModule('/src/' + path + (path.endsWith('.tsx') ? '' : '.ts'))
