import { Injectable, signal } from '@angular/core';
import { environment } from '../../environments/environment';

interface Tokens { access_token: string; refresh_token: string; }
interface Claims { sub?: string; exp?: number; realm_access?: { roles?: string[] }; }

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly tokens = signal<Tokens | null>(null);
  private refreshInFlight?: Promise<string | undefined>;
  private readonly storageKey = 'prouzal-session';
  private get base(): string { return environment.oidcUrl.replace(/\/$/, '') + '/realms/' + encodeURIComponent(environment.oidcRealm) + '/protocol/openid-connect'; }
  async init(): Promise<void> {
    try {
      const stored: unknown = JSON.parse(sessionStorage.getItem(this.storageKey) ?? 'null');
      if (stored && typeof stored === 'object' && 'refresh_token' in stored && 'access_token' in stored) {
        const tokens = stored as Tokens;
        if (typeof tokens.access_token === 'string' && typeof tokens.refresh_token === 'string') { this.tokens.set(tokens); await this.token(); }
      }
    } catch { this.clear(); }
  }
  get authenticated(): boolean { return this.tokens() !== null; }
  get subject(): string | undefined { return this.claims()?.sub; }
  get isAdmin(): boolean { return this.claims()?.realm_access?.roles?.includes('ADMIN') === true; }
  hasRole(role: string): boolean { return this.claims()?.realm_access?.roles?.includes(role) === true; }
  get canReadCourses(): boolean { return this.isAdmin || this.hasRole('COURSES_READ') || this.hasRole('COURSES_WRITE'); }
  get canWriteCourses(): boolean { return this.isAdmin || this.hasRole('COURSES_WRITE'); }
  async login(username: string, password: string, otp: string): Promise<void> {
    const body = new URLSearchParams({grant_type:'password', client_id:environment.oidcClientId, username, password});
    if (otp) body.set('totp', otp);
    const response = await fetch(this.base + '/token', {method:'POST', headers:{'Content-Type':'application/x-www-form-urlencoded'}, body});
    if (!response.ok) throw new Error('Login failed');
    this.save(await response.json() as Tokens);
  }
  async logout(): Promise<void> {
    const refreshToken = this.tokens()?.refresh_token; this.clear();
    if (refreshToken) { try { await fetch(this.base + '/logout', {method:'POST', headers:{'Content-Type':'application/x-www-form-urlencoded'}, body:new URLSearchParams({client_id:environment.oidcClientId, refresh_token:refreshToken})}); } catch { return window.location.assign('/login'); } }
    window.location.assign('/login');
  }
  async token(): Promise<string | undefined> {
    const current = this.tokens(); if (!current) return undefined;
    if ((this.claims()?.exp ?? 0) * 1000 > Date.now() + 30000) return current.access_token;
    if (!this.refreshInFlight) this.refreshInFlight = this.refresh(current.refresh_token).finally(() => this.refreshInFlight = undefined);
    return this.refreshInFlight;
  }
  private async refresh(refreshToken: string): Promise<string | undefined> {
    try {
      const response = await fetch(this.base + '/token', {method:'POST', headers:{'Content-Type':'application/x-www-form-urlencoded'}, body:new URLSearchParams({grant_type:'refresh_token', client_id:environment.oidcClientId, refresh_token:refreshToken})});
      if (!response.ok) throw new Error('Refresh failed');
      const result = await response.json() as Tokens;
      if (this.tokens()?.refresh_token !== refreshToken) return undefined;
      this.save(result); return result.access_token;
    } catch { if (this.tokens()?.refresh_token === refreshToken) this.clear(); return undefined; }
  }
  private save(tokens: Tokens): void {
    if (!tokens.access_token || !tokens.refresh_token) throw new Error('Invalid token response');
    this.tokens.set(tokens); try { sessionStorage.setItem(this.storageKey, JSON.stringify(tokens)); } catch { return; }
  }
  private clear(): void { this.tokens.set(null); try { sessionStorage.removeItem(this.storageKey); } catch { return; } }
  private claims(): Claims | undefined {
    try { const payload = this.tokens()?.access_token.split('.')[1]; if (!payload) return undefined; return JSON.parse(atob(payload.replace(/-/g, '+').replace(/_/g, '/'))) as Claims; } catch { return undefined; }
  }
}
