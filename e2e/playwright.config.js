const { defineConfig } = require('@playwright/test');

// The tests need a running server: docker run --rm -p 8080:8080 java_trumpcards
module.exports = defineConfig({
  testDir: '.',
  timeout: 30000,
  forbidOnly: !!process.env.CI,
  retries: 0,
  reporter: 'list',
  use: {
    baseURL: process.env.BASE_URL || 'http://127.0.0.1:8080/',
    viewport: { width: 375, height: 667 },
    trace: 'retain-on-failure',
  },
  projects: [
    { name: 'chromium', use: { browserName: 'chromium' } },
    { name: 'webkit', use: { browserName: 'webkit' } },
  ],
});
