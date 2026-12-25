const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const outputDir = path.resolve(__dirname, '../dist/prouzal-web/browser');
const indexPath = path.join(outputDir, 'index.html');

test('production build contains the Angular application shell', () => {
  assert.ok(fs.existsSync(indexPath), `Missing production entry point: ${indexPath}`);
  const html = fs.readFileSync(indexPath, 'utf8');
  assert.match(html, /<pz-root(?:\\s|>)/i, 'Angular root element is missing');
  assert.match(html, /<base href="\\/">/i, 'Application base URL must be root-relative');
});

test('all local JavaScript and stylesheet references resolve inside the build', () => {
  const html = fs.readFileSync(indexPath, 'utf8');
  const references = [...html.matchAll(/(?:src|href)="([^"]+\\.(?:js|css)(?:\\?[^"]*)?)"/g)]
    .map(match => match[1].split('?')[0])
    .filter(reference => !/^(?:https?:)?\\/\\//i.test(reference));

  assert.ok(references.some(reference => reference.endsWith('.js')), 'No JavaScript bundle is referenced');
  assert.ok(references.some(reference => reference.endsWith('.css')), 'No stylesheet is referenced');

  for (const reference of references) {
    const resolved = path.resolve(outputDir, reference.replace(/^\\//, ''));
    assert.ok(resolved.startsWith(outputDir + path.sep), `Asset escapes the build directory: ${reference}`);
    assert.ok(fs.existsSync(resolved), `Referenced build asset does not exist: ${reference}`);
  }
});

test('silent OIDC callback page is included in the production assets', () => {
  assert.ok(fs.existsSync(path.join(outputDir, 'silent-check-sso.html')));
});

test('production bundles do not contain local development API or OIDC endpoints', () => {
  const bundles = fs.readdirSync(outputDir)
    .filter(file => file.endsWith('.js'))
    .map(file => fs.readFileSync(path.join(outputDir, file), 'utf8'));
  assert.ok(bundles.length > 0, 'No JavaScript bundles were emitted');
  const javascript = bundles.join('\\n');
  assert.doesNotMatch(javascript, /http:\\/\\/localhost:8080|http:\\/\\/localhost:8081/);
});
