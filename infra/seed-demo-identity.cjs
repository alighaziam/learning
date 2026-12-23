const fs = require('node:fs/promises');
const path = require('node:path');

async function main() {
  const users = JSON.parse(await fs.readFile(path.join(__dirname, 'demo-identity-users.json'), 'utf8'));
  if (!Array.isArray(users) || users.length > 100 || users.some(user => !/^demo-student-\d{2}$/.test(user.username))) {
    throw new Error('Invalid demo identity data');
  }
  if (!process.argv.includes('--apply')) {
    console.log(`Dry run: ${users.length} local demo accounts; no credentials or roles will be assigned.`);
    return;
  }
  const clientId = process.env.KEYCLOAK_SERVICE_CLIENT_ID;
  const secret = process.env.KEYCLOAK_SERVICE_CLIENT_SECRET;
  if (!clientId || !secret) throw new Error('Set KEYCLOAK_SERVICE_CLIENT_ID and KEYCLOAK_SERVICE_CLIENT_SECRET.');
  const base = 'http://127.0.0.1:8081';
  const realm = 'prouzal';
  const tokenResponse = await fetch(`${base}/realms/${realm}/protocol/openid-connect/token`, {
    method: 'POST', headers: {'Content-Type': 'application/x-www-form-urlencoded'},
    body: new URLSearchParams({grant_type: 'client_credentials', client_id: clientId, client_secret: secret})
  });
  if (!tokenResponse.ok) throw new Error(`Identity authentication failed (${tokenResponse.status}).`);
  const token = (await tokenResponse.json()).access_token;
  const headers = {'Authorization': `Bearer ${token}`, 'Content-Type': 'application/json'};
  let created = 0;
  let existing = 0;
  for (const user of users) {
    const query = new URLSearchParams({username: user.username, exact: 'true'});
    const search = await fetch(`${base}/admin/realms/${realm}/users?${query}`, {headers});
    if (!search.ok) throw new Error(`User lookup failed (${search.status}). Created so far: ${created}.`);
    if ((await search.json()).some(item => item.username === user.username)) { existing++; continue; }
    const result = await fetch(`${base}/admin/realms/${realm}/users`, {
      method: 'POST', headers,
      body: JSON.stringify({username: user.username, firstName: user.firstName, lastName: user.lastName, email: user.email, enabled: true, emailVerified: false})
    });
    if (!result.ok) throw new Error(`User creation failed (${result.status}). Created so far: ${created}.`);
    created++;
  }
  console.log(`Created ${created} demo accounts; skipped ${existing} existing accounts.`);
}

main().catch(error => { console.error(error.message); process.exitCode = 1; });
