import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';

interface UserProfile {
  id: string;
  email: string;
  displayName: string;
  status: 'ACTIVE' | 'SUSPENDED';
  createdAt: string;
  updatedAt: string;
}

@Component({
  selector: 'pz-my-profile',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <section class="page-heading" dir="rtl">
      <div><span class="eyebrow">حساب کاربری</span><h1>پروفایل من</h1><p>اطلاعات نمایشی حساب خود را مشاهده و به‌روزرسانی کنید.</p></div>
      <button class="btn btn-quiet" type="button" [disabled]="loading()" (click)="load()">بروزرسانی</button>
    </section>
    <section class="panel profile-panel" dir="rtl">
      @if (loading()) { <p role="status">در حال دریافت اطلاعات حساب...</p> }
      @if (error()) { <p class="feedback error" role="alert">{{error()}}</p> }
      @if (message()) { <p class="feedback success" role="status">{{message()}}</p> }
      @if (profile(); as user) {
        <dl class="profile-details">
          <div><dt>شناسه حساب</dt><dd dir="ltr">{{user.id}}</dd></div>
          <div><dt>ایمیل تأییدشده</dt><dd dir="ltr">{{user.email || '—'}}</dd></div>
          <div><dt>وضعیت حساب</dt><dd><span class="status" [class.suspended]="user.status==='SUSPENDED'">{{user.status==='ACTIVE'?'فعال':'تعلیق‌شده'}}</span></dd></div>
          <div><dt>تاریخ عضویت</dt><dd>{{date(user.createdAt)}}</dd></div>
          <div><dt>آخرین بروزرسانی</dt><dd>{{date(user.updatedAt)}}</dd></div>
        </dl>
        <form (ngSubmit)="save()" class="profile-form">
          <label for="display-name">نام نمایشی</label>
          <input id="display-name" name="displayName" [ngModel]="displayName()" (ngModelChange)="displayName.set($event)" maxlength="120" required minlength="2" autocomplete="name" />
          <small>ایمیل از ارائه‌دهنده ورود دریافت می‌شود و از این صفحه قابل تغییر نیست.</small>
          <button class="btn btn-primary" type="submit" [disabled]="saving() || loading() || !displayName().trim()">{{saving()?'در حال ذخیره...':'ذخیره تغییرات'}}</button>
        </form>
      }
    </section>
  `,
  styles: [`
    .profile-panel{padding:1.4rem;max-width:760px}.profile-details{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:1rem;margin:0 0 1.5rem}.profile-details div{padding:.9rem;border:1px solid var(--border,#e2e8f0);border-radius:12px;min-width:0}.profile-details dt{font-size:.82rem;color:var(--muted,#64748b);margin-bottom:.45rem}.profile-details dd{margin:0;overflow-wrap:anywhere}.profile-form{display:grid;gap:.65rem;max-width:480px;border-top:1px solid var(--border,#e2e8f0);padding-top:1.2rem}.profile-form input{padding:.75rem;border:1px solid var(--border,#cbd5e1);border-radius:9px;background:var(--surface,#fff);color:inherit}.profile-form small{color:var(--muted,#64748b);line-height:1.8}.profile-form button{justify-self:start;margin-top:.4rem}.status{display:inline-block;padding:.2rem .65rem;border-radius:20px;background:#dcfce7;color:#166534}.status.suspended{background:#fee2e2;color:#991b1b}.feedback{padding:.7rem 1rem;border-radius:9px}.error{background:#fee2e2;color:#991b1b}.success{background:#dcfce7;color:#166534}@media(max-width:600px){.profile-details{grid-template-columns:1fr}}
  `]
})
export class MyProfileComponent {
  private readonly http = inject(HttpClient);
  readonly profile = signal<UserProfile | null>(null);
  readonly displayName = signal('');
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly error = signal('');
  readonly message = signal('');

  constructor() { void this.load(); }

  async load(): Promise<void> {
    this.loading.set(true);
    this.error.set('');
    this.message.set('');
    try {
      const user = await firstValueFrom(this.http.get<UserProfile>('/api/v1/users/me'));
      this.profile.set(user);
      this.displayName.set(user.displayName ?? '');
    } catch {
      this.error.set('دریافت اطلاعات پروفایل ناموفق بود. ورود و اتصال سرور را بررسی کنید.');
    } finally {
      this.loading.set(false);
    }
  }

  async save(): Promise<void> {
    const value = this.displayName().trim();
    if (value.length < 2 || value.length > 120 || this.saving()) return;
    this.saving.set(true);
    this.error.set('');
    this.message.set('');
    try {
      const updated = await firstValueFrom(this.http.patch<UserProfile>('/api/v1/users/me', { displayName: value }));
      this.profile.set(updated);
      this.displayName.set(updated.displayName ?? value);
      this.message.set('نام نمایشی با موفقیت به‌روزرسانی شد.');
    } catch (error: any) {
      this.error.set(error?.error?.message ?? 'ذخیره تغییرات پروفایل ناموفق بود.');
    } finally {
      this.saving.set(false);
    }
  }

  date(value: string): string {
    if (!value) return '—';
    return new Intl.DateTimeFormat('fa-IR', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value));
  }
}
