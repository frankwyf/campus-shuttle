import { defineConfig } from '@playwright/test'
import { readFileSync } from 'node:fs'
const version = JSON.parse(readFileSync(new URL('../project-versions.json', import.meta.url), 'utf8')).development as string
export default defineConfig({
  testDir: './e2e',
  testMatch: '**/*.e2e.ts',
  workers: 1,
  timeout: 60000,
  use: {
    baseURL: 'http://127.0.0.1:5173',
    launchOptions: process.env.PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH
      ? { executablePath: process.env.PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH } : {}
  },
  webServer: [
    {
      command: `java -jar ../server/target/campus-shuttle-api-${version}.jar`,
      url: 'http://127.0.0.1:8080/api/ready',
      env: { SPRING_PROFILES_ACTIVE: 'demo', SHUTTLE_DEMO_PASSWORD: 'synthetic-browser-password', SHUTTLE_WEB_ORIGIN: 'http://127.0.0.1:5173' },
      timeout: 90000, reuseExistingServer: false
    },
    { command: 'npm run dev', url: 'http://127.0.0.1:5173', timeout: 30000, reuseExistingServer: false }
  ]
})
