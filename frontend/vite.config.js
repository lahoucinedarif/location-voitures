import {defineConfig, loadEnv} from 'vite'
import tailwind from '@tailwindcss/vite'

export default defineConfig(({mode}) => {
  const {API_PROXY} = loadEnv(mode, process.cwd(), 'API_')
  return {
    plugins: [tailwind()],
    server: {proxy: {'/api': API_PROXY || 'http://localhost:8080'}}
  }
})
