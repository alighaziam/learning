const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const { Builder, By, until } = require('selenium-webdriver');
const chrome = require('selenium-webdriver/chrome');

const baseUrl = process.env.WEB_BASE_URL || 'http://localhost:4200';
const username = process.env.SELENIUM_USERNAME;
const password = process.env.SELENIUM_PASSWORD;
let driver;

before(async () => {
  const options = new chrome.Options().addArguments('--headless=new', '--no-sandbox', '--disable-dev-shm-usage', '--window-size=1440,900');
  driver = await new Builder().forBrowser('chrome').setChromeOptions(options).build();
}, { timeout: 60000 });

after(async () => {
  if (driver) await driver.quit();
});

test('dashboard navigation opens the courses page and creation dialog', async () => {
  assert.ok(username && password, 'Set SELENIUM_USERNAME and SELENIUM_PASSWORD for the local test account');
  await driver.get(baseUrl);
  const usernameField = await driver.wait(until.elementLocated(By.id('username')), 15000);
  await usernameField.sendKeys(username);
  await driver.findElement(By.id('password')).sendKeys(password);
  await driver.findElement(By.id('kc-login')).click();
  await driver.wait(until.elementLocated(By.css('nav a[href="/courses"]')), 15000);
  await driver.findElement(By.css('nav a[href="/courses"]')).click();
  await driver.wait(until.urlContains('/courses'), 10000);
  const heading = await driver.wait(until.elementLocated(By.css('h1')), 10000);
  assert.match(await heading.getText(), /دوره/);
  await driver.findElement(By.css('.heading-actions button.btn-primary')).click();
  const dialog = await driver.wait(until.elementLocated(By.css('[role="dialog"]')), 10000);
  assert.equal(await dialog.isDisplayed(), true);
  assert.ok((await dialog.findElements(By.css('input[required]'))).length >= 2);
  await dialog.findElement(By.css('button[aria-label="بستن"]')).click();
  await driver.wait(async () => (await driver.findElements(By.css('[role="dialog"]'))).length === 0, 10000);
});

test('unknown routes return to the dashboard', async () => {
  await driver.get(new URL('/unknown-page', baseUrl).href);
  await driver.wait(async () => new URL(await driver.getCurrentUrl()).pathname === '/', 10000);
  assert.ok(await driver.findElement(By.css('pz-dashboard')).isDisplayed());
});
