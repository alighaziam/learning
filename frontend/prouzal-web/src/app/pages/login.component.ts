import { Component, inject, signal } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService } from '../core/auth.service';

@Component({
  selector: 'pz-login', standalone: true,
  template: `<main class="login" dir="rtl"><section><span class="mark">پ</span><h1>به پروزال خوش آمدید</h1><p>برای ورود به مدرسه هوشمند اطلاعات حساب خود را وارد کنید.</p><form (submit)="submit(username.value, password.value, otp.value); $event.preventDefault()"><label>نام کاربری<input #username autocomplete="username" required></label><label>رمز عبور<input #password type="password" autocomplete="current-password" required></label><label>کد یک‌بارمصرف (اگر فعال است)<input #otp inputmode="numeric" autocomplete="one-time-code" maxlength="16"></label>@if(error()){<p role="alert" class="error">{{error()}}</p>}<button [disabled]="busy()">{{busy() ? 'در حال ورود...' : 'ورود به سامانه'}}</button></form></section></main>`,
  styles: [`.login{min-height:100vh;display:grid;place-items:center;padding:1rem;background:linear-gradient(135deg,#e4f7ff,#eee8ff)}section{background:white;border-radius:24px;padding:2.5rem;width:min(100%,440px);box-shadow:0 16px 50px #30408022;text-align:center;color:#252545}.mark{display:inline-grid;place-items:center;width:64px;height:64px;border-radius:20px;background:#6558dc;color:white;font-size:2rem}p{line-height:2}form{display:grid;gap:1rem;text-align:right;margin-top:2rem}label{display:grid;gap:.5rem}input{border:1px solid #d6d8e5;border-radius:10px;padding:.8rem;font:inherit}button{border:0;border-radius:10px;padding:1rem;background:#6558dc;color:white;cursor:pointer;font:inherit}.error{color:#b42318}`]
})
export class LoginComponent {
  private readonly auth = inject(AuthService); private readonly router = inject(Router); private readonly route = inject(ActivatedRoute);
  readonly busy = signal(false); readonly error = signal('');
  async submit(username: string, password: string, otp: string): Promise<void> {
    if (this.busy()) return; this.busy.set(true); this.error.set('');
    try { await this.auth.login(username.trim(), password, otp.trim()); const target = this.route.snapshot.queryParamMap.get('returnUrl'); await this.router.navigateByUrl(target?.startsWith('/') && !target.startsWith('//') ? target : '/'); }
    catch { this.error.set('ورود ناموفق بود. اطلاعات حساب یا اتصال به سرویس را بررسی کنید.'); }
    finally { this.busy.set(false); }
  }
}
