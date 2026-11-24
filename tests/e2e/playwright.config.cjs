const { defineConfig } = require('@playwright/test')

module.exports = defineConfig({
  testMatch: 'practice.spec.cjs',
  workers: 1,
  timeout: 360_000,
  use: {
    baseURL: 'http://localhost:5173',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
})
