import { HttpClient, HttpParams } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { forkJoin } from 'rxjs';
import { AuthService } from '../core/auth.service';

interface IdentityUser { id: string; username: string; email: string; firstName: string; lastName: string; enabled: boolean; }
interface IdentityRole { id: string; name: string; }

@Component({
  selector: 'pz-access-management', standalone: true,
  template: `
    <div class="page-heading"><div><h1>کاربران و نقش‌ها</h1><p>مدیریت حساب‌های ورود و نقش‌های سامانه</p></div></div>
    @if (auth.isAdmin) {
      <section class="panel"><h2>ساخت حساب ورود</h2><form #accountForm class="account-form" (submit)="create(username.value, email.value, firstName.value, lastName.value, password.value, accountForm); $event.preventDefault()">
        <label>نام کاربری<input #username required maxlength="100"></label><label>ایمیل<input #email type="email" required maxlength="320"></label>
        <label>نام<input #firstName required maxlength="100"></label><label>نام خانوادگی<input #lastName required maxlength="100"></label>
        <label>رمز عبور (حداقل ۱۲ نویسه)<input #password type="password" minlength="12" maxlength="128" autocomplete="new-password" required></label>
        <button class="btn btn-primary" [disabled]="busy()">ایجاد حساب</button></form>
      </section>
      <section class="panel"><h2>ساخت نقش</h2><form class="account-form" (submit)="createRole(roleName.value); $event.preventDefault()"><label>نام نقش لاتین<input #roleName required pattern="[A-Za-z][A-Za-z0-9_-]{0,99}"></label><button class="btn btn-primary" [disabled]="busy()">ایجاد نقش</button></form></section>
      <section class="panel"><h2>حساب‌های ورود</h2><div class="choices"><input #search aria-label="جست‌وجوی حساب" placeholder="جست‌وجو"><button class="btn btn-quiet" (click)="query.set(search.value); page.set(0); load()">جست‌وجو</button><label>تعداد در صفحه <select [value]="size()" (change)="size.set(+$any($event.target).value); page.set(0); load()"><option>5</option><option>10</option><option>20</option><option>100</option></select></label></div>
        @if(message()){<p role="status">{{message()}}</p>} @if(error()){<p role="alert">{{error()}}</p>}
        <p aria-live="polite">@if(total() !== null){نمایش {{users().length ? page() * size() + 1 : 0}} تا {{page() * size() + users().length}} از {{total()}} حساب (شامل حساب‌های سرویس)}</p>
        <div class="table-scroll"><table><thead><tr><th>ردیف</th><th>نام کاربری</th><th>نام</th><th>ایمیل</th><th>وضعیت</th><th>عملیات</th></tr></thead><tbody>
          @for(user of users(); track user.id; let index = $index){<tr><td>{{page() * size() + index + 1}}</td><td>{{user.username}}</td><td>{{user.firstName}} {{user.lastName}}</td><td>{{user.email}}</td><td>{{user.enabled ? 'فعال' : 'غیرفعال'}}</td><td>@if (!user.username.startsWith('service-account-')) { <button class="btn btn-quiet" [disabled]="busy()" (click)="editing.set(user)">ویرایش</button><button class="btn btn-quiet" [disabled]="busy()" (click)="select(user)">نقش‌ها</button><button class="btn btn-quiet" [disabled]="busy() || user.id === auth.subject" (click)="setEnabled(user)">{{user.enabled ? 'غیرفعال‌سازی' : 'فعال‌سازی'}}</button> }</td></tr>}
          @empty {<tr><td colspan="6">حسابی یافت نشد.</td></tr>}</tbody></table></div>
        <div class="choices"><button class="btn btn-quiet" [disabled]="page() === 0 || busy()" (click)="page.set(page()-1); load()">قبلی</button><span>صفحه {{page()+1}}</span><button class="btn btn-quiet" [disabled]="busy() || total() === null || (page()+1)*size() >= total()!" (click)="page.set(page()+1); load()">بعدی</button></div>
      </section>
      @if(editing(); as user){<section class="panel"><h2>ویرایش {{user.username}}</h2>
        <form class="account-form" (submit)="update(user, editFirst.value, editLast.value, editEmail.value); $event.preventDefault()">
          <label>نام<input #editFirst [value]="user.firstName" required maxlength="100"></label>
          <label>نام خانوادگی<input #editLast [value]="user.lastName" required maxlength="100"></label>
          <label>ایمیل<input #editEmail type="email" [value]="user.email" required maxlength="320"></label>
          <button class="btn btn-primary" [disabled]="busy()">ذخیره</button><button type="button" class="btn btn-quiet" [disabled]="busy()" (click)="editing.set(null)">انصراف</button>
        </form><p>با تغییر ایمیل، تأیید قبلی آن لغو می‌شود.</p>
      </section>}
      <section class="panel"><h2>بازنشانی رمز کاربر</h2>
        <form #resetForm class="account-form" (submit)="resetPassword(resetUser.value, newPassword.value, confirmation.value, resetForm); $event.preventDefault()">
          <label>کاربر<select #resetUser required><option value="">انتخاب کنید</option>@for(user of users(); track user.id){@if(!user.username.startsWith('service-account-')){<option [value]="user.id">{{user.username}}</option>}}</select></label>
          <label>رمز جدید<input #newPassword type="password" minlength="12" maxlength="128" autocomplete="new-password" required></label>
          <label>تکرار رمز<input #confirmation type="password" minlength="12" maxlength="128" autocomplete="new-password" required></label>
          <button class="btn btn-primary" [disabled]="busy()">بازنشانی رمز و خروج نشست‌ها</button>
        </form>
      </section>
      @if(selected(); as user){<section class="panel"><h2>نقش‌های {{user.username}}</h2><p>برای دسترسی دوره‌ها، نقش COURSES_READ را برای مشاهده یا COURSES_WRITE را برای مشاهده و ویرایش انتخاب کنید. تغییر نقش بعد از ورود مجدد یا نوسازی توکن اعمال می‌شود. سایر بخش‌ها همچنان به نقش ADMIN نیاز دارند.</p>
        @for(role of roles(); track role.id){<label class="role"><input type="checkbox" [checked]="hasRole(role.name)" [disabled]="busy()" (change)="changeRole(user, role, $any($event.target).checked)"> {{role.name}}</label>}
      </section>}
    } @else { <section class="panel"><h2>دسترسی مجاز نیست</h2></section> }
  `,
  styles:[`.panel{margin-bottom:1rem}.account-form{display:flex;flex-wrap:wrap;align-items:end;gap:1rem}.account-form label{display:grid;gap:.4rem}.account-form input,.choices input,.choices select{padding:.6rem;border:1px solid #ccc;border-radius:.5rem}.choices{display:flex;align-items:center;flex-wrap:wrap;gap:.75rem;margin:1rem 0}.role{display:inline-flex;align-items:center;gap:.4rem;margin:.6rem}`]
})
export class AccessManagementComponent {
  readonly auth = inject(AuthService); private readonly http = inject(HttpClient); private readonly endpoint = '/api/v1/admin/identity';
  readonly users = signal<IdentityUser[]>([]); readonly roles = signal<IdentityRole[]>([]); readonly assigned = signal<IdentityRole[]>([]);
  readonly selected = signal<IdentityUser | null>(null); readonly page = signal(0); readonly size = signal(20); readonly query = signal('');
  readonly editing = signal<IdentityUser | null>(null); readonly total = signal<number | null>(null);
  readonly busy = signal(false); readonly error = signal(''); readonly message = signal('');
  constructor() { if (this.auth.isAdmin) this.load(); }
  load(): void {
    this.busy.set(true); this.error.set(''); this.selected.set(null);
    const params = new HttpParams().set('page', this.page()).set('size', this.size()).set('q', this.query());
    forkJoin({users:this.http.get<IdentityUser[]>(this.endpoint + '/users', {params}), total:this.http.get<number>(this.endpoint + '/users/count', {params:new HttpParams().set('q',this.query())})}).subscribe({next: result => {this.users.set(result.users); this.total.set(result.total); this.busy.set(false);}, error: () => {this.users.set([]); this.total.set(null); this.error.set('اتصال مدیریت هویت برقرار نشد. تنظیم حساب سرویس را بررسی کنید.'); this.busy.set(false);}});
  }
  update(user:IdentityUser, firstName:string, lastName:string, email:string):void {
    this.busy.set(true); this.error.set(''); this.message.set('');
    this.http.put(this.endpoint + '/users/' + encodeURIComponent(user.id), {firstName,lastName,email}).subscribe({next: () => {this.editing.set(null); this.message.set('مشخصات کاربر ذخیره شد.'); this.load();}, error: () => {this.error.set('ذخیره ناموفق بود؛ اطلاعات و تکراری نبودن ایمیل را بررسی کنید.'); this.busy.set(false);}});
  }
  create(username:string, email:string, firstName:string, lastName:string, password:string, form:HTMLFormElement):void {
    this.busy.set(true); this.error.set(''); this.message.set('');
    this.http.post(this.endpoint + '/users', {username, email, firstName, lastName, password}).subscribe({next: () => {form.reset(); this.message.set('حساب ساخته شد.'); this.page.set(0); this.load();}, error: () => {this.error.set('ایجاد حساب ناموفق بود؛ اطلاعات و اتصال سرویس را بررسی کنید.'); this.busy.set(false);}});
  }
  createRole(name:string):void {
    this.busy.set(true); this.error.set(''); this.message.set('');
    this.http.post(this.endpoint + '/roles', {name}).subscribe({next: () => {this.message.set('نقش ایجاد شد.'); this.busy.set(false);}, error: () => {this.error.set('ایجاد نقش ناموفق بود.'); this.busy.set(false);}});
  }
  setEnabled(user:IdentityUser):void {
    if (!window.confirm((user.enabled ? 'غیرفعال‌سازی' : 'فعال‌سازی') + ' حساب «' + user.username + '»؟')) return;
    this.busy.set(true); this.error.set('');
    this.http.patch(this.endpoint + '/users/' + encodeURIComponent(user.id) + '/enabled', {enabled:!user.enabled}).subscribe({next: () => this.load(), error: () => {this.error.set('تغییر وضعیت حساب ناموفق بود.'); this.busy.set(false);}});
  }
  select(user:IdentityUser):void {
    this.busy.set(true); this.error.set(''); this.selected.set(null);
    this.http.get<IdentityRole[]>(this.endpoint + '/roles').subscribe({next: roles => {this.roles.set(roles.filter(role => !role.name.startsWith('default-roles-'))); this.http.get<IdentityRole[]>(this.endpoint + '/users/' + encodeURIComponent(user.id) + '/roles').subscribe({next: assigned => {this.assigned.set(assigned); this.selected.set(user); this.busy.set(false);}, error: () => {this.error.set('دریافت نقش‌های کاربر ناموفق بود.'); this.busy.set(false);}});}, error: () => {this.error.set('دریافت نقش‌ها ناموفق بود.'); this.busy.set(false);}});
  }
  hasRole(name:string):boolean { return this.assigned().some(role => role.name === name); }
  resetPassword(id:string, password:string, confirmation:string, form:HTMLFormElement):void {
    if (password !== confirmation) { this.error.set('رمز و تکرار آن یکسان نیستند.'); return; }
    const user = this.users().find(item => item.id === id);
    if (!user || !window.confirm('رمز حساب «' + user.username + '» تغییر کند؟')) return;
    this.busy.set(true); this.error.set(''); this.message.set('');
    this.http.put(this.endpoint + '/users/' + encodeURIComponent(id) + '/password', {password}).subscribe({
      next: () => {form.reset(); this.message.set('رمز تغییر کرد و نشست‌ها بسته شدند.'); this.busy.set(false);},
      error: () => {form.reset(); this.error.set('عملیات کامل نشد؛ ممکن است رمز تغییر کرده باشد. وضعیت حساب را بررسی کنید.'); this.busy.set(false);}
    });
  }
  changeRole(user:IdentityUser, role:IdentityRole, add:boolean):void {
    this.busy.set(true); this.error.set(''); const base = this.endpoint + '/users/' + encodeURIComponent(user.id) + '/roles';
    const request = add ? this.http.post(base, {name:role.name}) : this.http.delete(base + '/' + encodeURIComponent(role.name));
    request.subscribe({next: () => this.select(user), error: () => {this.error.set('تغییر نقش ناموفق بود.'); this.busy.set(false);}});
  }
}
