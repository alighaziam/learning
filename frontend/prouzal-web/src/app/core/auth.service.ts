import { Injectable } from '@angular/core';
import Keycloak from 'keycloak-js';
import { environment } from '../../environments/environment';

interface Claims {
  sub?: string;
  realm_access?: { roles?: string[] };
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly keycloak = new Keycloak({
    url: environment.oidcUrl.replace(/\/$/, ''),
    realm: environment.oidcRealm,
    clientId: environment.oidcClientId
  });
  private initialized = false;

  async init(): Promise<void> {
    try {
      sessionStorage.removeItem('prouzal-session');
    } catch {
      // Ignore storage restrictions; the new adapter never persists application tokens.
    }
    try {
      await this.keycloak.init({
        onLoad: 'check-sso',
        pkceMethod: 'S256',
        silentCheckSsoRedirectUri: `${window.location.origin}/silent-check-sso.html`,
        checkLoginIframe: false
      });
      this.initialized = true;
    } catch {
      this.keycloak.clearToken();
      this.initialized = false;
    }
  }

  get authenticated(): boolean {
    return this.initialized && this.keycloak.authenticated === true;
  }

  get subject(): string | undefined {
    return this.claims()?.sub;
  }

  get isAdmin(): boolean {
    return this.hasRole('ADMIN');
  }

  hasRole(role: string): boolean {
    return this.claims()?.realm_access?.roles?.includes(role) === true;
  }

  get canReadCourses(): boolean {
    return this.isAdmin || this.hasRole('COURSES_READ') || this.hasRole('COURSES_WRITE');
  }

  get canWriteCourses(): boolean {
    return this.isAdmin || this.hasRole('COURSES_WRITE');
  }

  async login(returnUrl = '/'): Promise<void> {
    const safePath = returnUrl.startsWith('/') && !returnUrl.startsWith('//') && !returnUrl.startsWith('/\\')
      ? returnUrl
      : '/';
    const redirectUri = new URL(safePath, window.location.origin).toString();
    await this.keycloak.login({ redirectUri });
  }

  async logout(): Promise<void> {
    await this.keycloak.logout({
      redirectUri: new URL('/login?loggedOut=1', window.location.origin).toString()
    });
  }

  async token(): Promise<string | undefined> {
    if (!this.authenticated) return undefined;
    try {
      await this.keycloak.updateToken(30);
      return this.keycloak.token ?? undefined;
    } catch {
      this.keycloak.clearToken();
      return undefined;
    }
  }

  private claims(): Claims | undefined {
    return this.keycloak.tokenParsed as Claims | undefined;
  }
}
