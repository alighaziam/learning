const { test } = require('node:test');
const assert = require('node:assert/strict');

const apiUrl = process.env.API_BASE_URL || 'http://localhost:8080';
const webUrl = process.env.WEB_BASE_URL || 'http://localhost:4200';

test('backend health endpoint reports UP', async () => {
  const response = await fetch(new URL('/actuator/health', apiUrl), { signal: AbortSignal.timeout(10000) });
  assert.equal(response.status, 200);
  assert.equal((await response.json()).status, 'UP');
});

test('administrative API rejects anonymous access', async () => {
  const response = await fetch(new URL('/api/v1/admin/users', apiUrl), { signal: AbortSignal.timeout(10000) });
  assert.ok([401, 403].includes(response.status), `Unexpected HTTP status ${response.status}`);
});

test('frontend serves its application shell', async () => {
  const response = await fetch(webUrl, { signal: AbortSignal.timeout(10000) });
  assert.equal(response.status, 200);
  assert.match(await response.text(), /<pz-root[\s>]/i);
});
