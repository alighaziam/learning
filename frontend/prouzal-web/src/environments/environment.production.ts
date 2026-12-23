export const environment = {
  production: true,
  // API endpoints already include /api/v1; use the same-origin path without duplicating /api.
  apiBaseUrl: '',
  oidcUrl: '/auth',
  oidcRealm: 'prouzal',
  oidcClientId: 'prouzal-web'
} as const;
