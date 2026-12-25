import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { AuthService } from '../core/auth.service';

interface GuardianLink {
  id: string; guardianSubject: string; learnerSubject: string; status: string;
  createdAt: string; guardianConsentAt: string | null; learnerConsentAt: string | null;
  revokedAt: string | null;
}
interface GuardianChild {
  linkId: string; learnerSubject: string; linkedAt: string;
  guardianConsentAt: string; learnerConsentAt: string;
}

@Component({
  selector: 'pz-family-links',
  standalone: true,
  imports: [DatePipe],
  template: `
    <section class="panel" dir="rtl">
      <header><h1>👨‍👩‍👧 ارتباط والد و هنرجو</h1>
        <p>دسترسی فقط پس از تأیید حساب والد و رضایت حساب هنرجو فعال می‌شود.</p>
      </header>
      @if(error()){<p class="error" role="alert">{{error()}}</p>}
      @if(success()){<p class="success" role="status">{{success()}}</p>}
      @if(auth.isAdmin){
        <section class="subpanel">
          <h2>ایجاد درخواست ارتباط توسط مدیر</h2>
          <p>شناسه حساب والد و هنرجو را وارد کنید. ایجاد درخواست به‌تنهایی هیچ دسترسی آموزشی ایجاد نمی‌کند.</p>
          <div class="fields">
            <label>شناسه حساب والد<input [value]="guardianSubject()" (input)="guardianSubject.set($any($event.target).value)" autocomplete="off"></label>
            <label>شناسه حساب هنرجو<input [value]="learnerSubject()" (input)="learnerSubject.set($any($event.target).value)" autocomplete="off"></label>
          </div>
          <button class="btn btn-primary" [disabled]="busy() || !guardianSubject().trim() || !learnerSubject().trim()" (click)="create()">ایجاد درخواست تأیید</button>
        </section>
      }
      @if(auth.hasRole('LEARNER')){
        <section class="subpanel">
          <h2>درخواست‌های مرتبط با حساب من</h2>
          @for(link of learnerLinks();track link.id){
            <article class="link-row">
              <div><strong>حساب والد: {{link.guardianSubject}}</strong><small>وضعیت: {{statusLabel(link.status)}} · ایجاد: {{link.createdAt | date:'yyyy/MM/dd'}}</small></div>
              <div class="actions">
                @if(link.status !== 'REVOKED' && !link.learnerConsentAt){<button class="btn btn-primary" [disabled]="busy()" (click)="consent(link.id)">تأیید رضایت من</button>}
                @if(link.status !== 'REVOKED'){<button class="btn btn-quiet" [disabled]="busy()" (click)="revoke(link.id)">لغو ارتباط</button>}
              </div>
            </article>
          } @empty {<p class="empty">درخواستی برای حساب شما ثبت نشده است.</p>}
        </section>
      }
      <section class="subpanel">
        <h2>درخواست‌های ارسال‌شده به حساب والد</h2>
        @for(link of pendingLinks();track link.id){
          <article class="link-row">
            <div><strong>هنرجو: {{link.learnerSubject}}</strong><small>وضعیت: {{statusLabel(link.status)}} · ایجاد: {{link.createdAt | date:'yyyy/MM/dd'}}</small></div>
            <div class="actions">
              @if(link.status === 'PENDING_GUARDIAN'){<button class="btn btn-primary" [disabled]="busy()" (click)="accept(link.id)">تأیید ارتباط</button>}
              <button class="btn btn-quiet" [disabled]="busy()" (click)="revoke(link.id)">رد یا لغو درخواست</button>
            </div>
          </article>
        } @empty {<p class="empty">درخواست تأییدنشده‌ای برای حساب شما وجود ندارد.</p>}
      </section>
      <section class="subpanel">
        <h2>هنرجویان متصل به حساب والد</h2>
        @for(child of children();track child.linkId){
          <article class="link-row">
            <div><strong>{{child.learnerSubject}}</strong><small>ارتباط فعال از {{child.linkedAt | date:'yyyy/MM/dd'}}</small></div>
            <button class="btn btn-quiet" [disabled]="busy()" (click)="revoke(child.linkId)">لغو دسترسی</button>
          </article>
        } @empty {<p class="empty">هنرجوی دارای ارتباط فعال وجود ندارد.</p>}
      </section>
      @if(auth.isAdmin){
        <section class="subpanel">
          <h2>مدیریت همه ارتباط‌ها</h2>
          @for(link of adminLinks();track link.id){
            <article class="link-row">
              <div><strong>{{link.guardianSubject}} ← {{link.learnerSubject}}</strong><small>{{statusLabel(link.status)}} · {{link.createdAt | date:'yyyy/MM/dd'}}</small></div>
              @if(link.status !== 'REVOKED'){<button class="btn btn-quiet" [disabled]="busy()" (click)="revokeAdmin(link.id)">لغو توسط مدیر</button>}
            </article>
          } @empty {<p class="empty">هنوز ارتباطی ثبت نشده است.</p>}
        </section>
      }
      <footer><button class="btn btn-quiet" [disabled]="busy()" (click)="load()">بروزرسانی</button></footer>
    </section>
  `,
  styles: [`
    header h1{margin-bottom:.35rem}header p,.subpanel>p{color:#64748b}
    .subpanel{border:1px solid #dce5eb;border-radius:14px;padding:1rem;margin:1rem 0}
    .subpanel h2{font-size:1.05rem;margin:0 0 .8rem}
    .fields{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:.8rem;margin:.8rem 0}
    label{display:grid;gap:.35rem;font-size:.9rem}input{width:100%;padding:.7rem;border:1px solid #cbd5e1;border-radius:9px;background:transparent;color:inherit}
    .link-row{display:flex;justify-content:space-between;align-items:center;gap:1rem;padding:.8rem 0;border-top:1px solid #e5edf2}
    .link-row>div:first-child{display:grid;gap:.3rem;min-width:0;overflow-wrap:anywhere}
    small{color:#64748b}.actions{display:flex;gap:.5rem;flex-wrap:wrap}.empty{color:#64748b;padding:.5rem 0}
    .error{color:#b42318}.success{color:#067647}footer{display:flex;justify-content:flex-start}
    @media(max-width:650px){.fields{grid-template-columns:1fr}.link-row{align-items:flex-start;flex-direction:column}.actions{width:100%}}
  `]
})
export class FamilyLinksComponent {
  readonly auth = inject(AuthService);
  private readonly http = inject(HttpClient);
  readonly guardianSubject = signal('');
  readonly learnerSubject = signal('');
  readonly learnerLinks = signal<GuardianLink[]>([]);
  readonly pendingLinks = signal<GuardianLink[]>([]);
  readonly adminLinks = signal<GuardianLink[]>([]);
  readonly children = signal<GuardianChild[]>([]);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly success = signal('');

  constructor() { void this.load(); }

  async load(): Promise<void> {
    this.busy.set(true); this.error.set('');
    const jobs: Promise<void>[] = [
      firstValueFrom(this.http.get<GuardianLink[]>('/api/v1/guardian/links/pending'))
        .then(value => this.pendingLinks.set(value)).catch(() => this.pendingLinks.set([])),
      firstValueFrom(this.http.get<GuardianChild[]>('/api/v1/guardian/children'))
        .then(value => this.children.set(value)).catch(() => this.children.set([]))
    ];
    if (this.auth.hasRole('LEARNER')) jobs.push(
      firstValueFrom(this.http.get<GuardianLink[]>('/api/v1/me/guardian-links'))
        .then(value => this.learnerLinks.set(value)).catch(() => this.learnerLinks.set([]))
    );
    if (this.auth.isAdmin) jobs.push(
      firstValueFrom(this.http.get<GuardianLink[]>('/api/v1/admin/guardian-links'))
        .then(value => this.adminLinks.set(value)).catch(() => this.adminLinks.set([]))
    );
    await Promise.all(jobs);
    this.busy.set(false);
  }

  async create(): Promise<void> {
    this.busy.set(true); this.error.set(''); this.success.set('');
    try {
      await firstValueFrom(this.http.post('/api/v1/admin/guardian-links', {
        guardianSubject: this.guardianSubject().trim(), learnerSubject: this.learnerSubject().trim()
      }));
      this.guardianSubject.set(''); this.learnerSubject.set('');
      this.success.set('درخواست ثبت شد؛ فعال‌سازی به تأیید والد و هنرجو نیاز دارد.');
      await this.load();
    } catch { this.error.set('ثبت درخواست ناموفق بود. شناسه‌ها و درخواست‌های تکراری را بررسی کنید.'); }
    finally { this.busy.set(false); }
  }

  async accept(id: string): Promise<void> { await this.mutate('POST', '/api/v1/guardian/links/' + id + '/accept', 'تأیید والد ثبت شد.'); }
  async consent(id: string): Promise<void> { await this.mutate('POST', '/api/v1/me/guardian-links/' + id + '/consent', 'رضایت هنرجو ثبت شد.'); }
  async revoke(id: string): Promise<void> { await this.mutate('DELETE', '/api/v1/guardian/links/' + id, 'ارتباط لغو شد.'); }
  async revokeAdmin(id: string): Promise<void> { await this.mutate('DELETE', '/api/v1/admin/guardian-links/' + id, 'ارتباط توسط مدیر لغو شد.'); }

  statusLabel(status: string): string {
    return ({PENDING_GUARDIAN:'در انتظار تأیید والد', PENDING_LEARNER:'در انتظار رضایت هنرجو',
      ACTIVE:'فعال', REVOKED:'لغوشده'} as Record<string,string>)[status] ?? status;
  }

  private async mutate(method: string, url: string, message: string): Promise<void> {
    this.busy.set(true); this.error.set(''); this.success.set('');
    try {
      await firstValueFrom(this.http.request(method, url));
      this.success.set(message);
      await this.load();
    } catch { this.error.set('عملیات انجام نشد؛ ممکن است درخواست لغو شده یا دسترسی کافی نداشته باشید.'); }
    finally { this.busy.set(false); }
  }
}
