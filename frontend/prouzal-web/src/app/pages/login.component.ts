import { Component, inject, OnInit, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { AuthService } from '../core/auth.service';

@Component({
  selector: 'pz-login',
  standalone: true,
  template: `
    <main class="login" dir="rtl">
      <section>
        <span class="mark">پ</span>
        <h1>ورود امن به پروزال</h1>
        @if (loggedOut()) {
          <p>با موفقیت از سامانه خارج شدید.</p>
          <button type="button" [disabled]="busy()" (click)="beginLogin()">
            {{ busy() ? 'در حال انتقال...' : 'ورود به سامانه' }}
          </button>
        } @else {
          <p>در حال انتقال به درگاه امن احراز هویت...</p>
          @if (error()) {
            <p role="alert" class="error">{{ error() }}</p>
            <button type="button" [disabled]="busy()" (click)="beginLogin()">تلاش دوباره</button>
          }
        }
      </section>
    </main>
  `,
  styles: [`
    .login{min-height:100vh;display:grid;place-items:center;padding:1rem;background:linear-gradient(135deg,#e4f7ff,#eee8ff)}
    section{background:white;border-radius:24px;padding:2.5rem;width:min(100%,440px);box-shadow:0 16px 50px #30408022;text-align:center;color:#252545}
    .mark{display:inline-grid;place-items:center;width:64px;height:64px;border-radius:20px;background:#6558dc;color:white;font-size:2rem}
    p{line-height:2}
    button{border:0;border-radius:10px;padding:1rem;background:#6558dc;color:white;cursor:pointer;font:inherit}
    button:disabled{opacity:.6;cursor:wait}
    .error{color:#b42318}
  `]
})
export class LoginComponent implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly route = inject(ActivatedRoute);
  readonly busy = signal(false);
  readonly error = signal('');
  readonly loggedOut = signal(false);

  ngOnInit(): void {
    this.loggedOut.set(this.route.snapshot.queryParamMap.get('loggedOut') === '1');
    if (!this.loggedOut()) void this.beginLogin();
  }

  async beginLogin(): Promise<void> {
    if (this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    const returnUrl = this.route.snapshot.queryParamMap.get('returnUrl') ?? '/';
    try {
      await this.auth.login(returnUrl);
    } catch {
      this.error.set('اتصال به سرویس احراز هویت برقرار نشد. لطفاً دوباره تلاش کنید.');
      this.busy.set(false);
    }
  }
}
