import { Component, HostListener, inject, signal } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../core/auth.service';

@Component({
  selector:'pz-app-shell',standalone:true,imports:[RouterLink,RouterLinkActive],
  template:`
    <div class="app-frame">
      <aside id="primary-sidebar" class="sidebar" [class.sidebar-open]="menuOpen()">
        <a class="brand" routerLink="/" (click)="menuOpen.set(false)"><span class="brand-mark">پ</span><span><strong>پروزال</strong><small>مدرسه هوشمند مجازی</small></span></a>
        <div class="workspace-label">فضای مدیریت</div>
        <nav class="nav-list" aria-label="منوی اصلی">
          <a routerLink="/" [routerLinkActiveOptions]="{exact:true}" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">⌂</span><span>داشبورد</span></a>
          <div class="nav-caption">آموزش</div><a routerLink="/catalog" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">▤</span><span>فهرست دوره‌ها</span></a><div class="nav-caption">مدیریت آموزش</div>
          @if(auth.canReadCourses){<a routerLink="/courses" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">▤</span><span>مدیریت دوره‌ها</span></a>}
          <a routerLink="/lessons" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">▧</span><span>محتوای آموزشی</span></a>
          <a routerLink="/enrollments" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">♧</span><span>ثبت‌نام‌ها</span></a>
          <a routerLink="/assessments" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">✓</span><span>آزمون‌ها</span></a>
          <a routerLink="/games" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">🎮</span><span>شهر بازی</span></a>
          <a routerLink="/my-lessons" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">📚</span><span>درس‌های من</span></a>
            <a routerLink="/my-assessments" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">📝</span><span>آزمون‌های من</span></a>
            @if(auth.hasRole('LEARNER')){<a routerLink="/my-gradebook" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">📊</span><span>کارنامه من</span></a><a routerLink="/my-progress" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">📈</span><span>پیشرفت یادگیری من</span></a><a routerLink="/my-certificates" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">🏅</span><span>گواهی‌های من</span></a><a routerLink="/calendar" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">🗓</span><span>تقویم آموزشی</span></a><a routerLink="/my-attendance" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">🗓</span><span>حضور و غیاب من</span></a>}
            <a routerLink="/homework" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">📚</span><span>تکلیف‌ها</span></a>
          @if(auth.hasRole('TEACHER') || auth.hasRole('LEARNER')){<a routerLink="/online-class" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">🎥</span><span>کلاس آنلاین</span></a>}
          <a routerLink="/tutor" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">✦</span><span>یار تمرین ریاضی</span></a>
          @if(auth.isAdmin){<div class="nav-caption">مدیریت مدرسه</div><a routerLink="/academic" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">🏫</span><span>سال تحصیلی و کلاس‌ها</span></a>}
          @if(auth.hasRole('TEACHER')){<div class="nav-caption">فضای معلم</div><a routerLink="/teacher/homework" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">🧑‍🏫</span><span>کلاس‌ها و تصحیح تکالیف</span></a><a routerLink="/teacher/attendance" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">📋</span><span>حضور و غیاب کلاس‌ها</span></a><a routerLink="/teacher/schedule" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">🗓</span><span>برنامه هفتگی من</span></a><a routerLink="/calendar" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">🗓</span><span>تقویم آموزشی</span></a>}
          <a routerLink="/family-links" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">👨‍👩‍👧</span><span>ارتباط والد و هنرجو</span></a><a routerLink="/guardian-portal" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">📊</span><span>پنل والدین</span></a><div class="nav-caption">حساب کاربری</div><a routerLink="/my-profile" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">♙</span><span>پروفایل من</span></a><div class="nav-caption">مدیریت کاربران</div>
          <a routerLink="/learners" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">♙</span><span>هنرجویان</span></a>
          @if(auth.isAdmin){<a routerLink="/access" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">⚿</span><span>کاربران و دسترسی‌ها</span></a>}
          <a routerLink="/my-notifications" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">♧</span><span>اعلان‌های من</span></a>
          @if(auth.isAdmin){<a routerLink="/notifications" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">⚙</span><span>مدیریت اعلان‌ها</span></a>}
          <div class="nav-caption">عملکرد کسب‌وکار</div>
          <a routerLink="/billing" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">◈</span><span>امور مالی</span></a>
          @if(auth.isAdmin){<a routerLink="/analytics" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">▥</span><span>گزارش‌ها و آمار</span></a>}
        </nav>
        <div class="sidebar-bottom"><div class="profile-row"><div class="avatar">مد</div><div class="profile-meta"><strong>مدیر سیستم</strong><small>فضای مدیریت پروزال</small></div><button type="button" class="profile-logout" aria-label="خروج از حساب" title="خروج از حساب" (click)="logout()">↪</button></div></div>
      </aside>
      <main class="main-area">
        <header class="topbar"><div class="topbar-start"><button class="mobile-menu" type="button" (click)="menuOpen.set(!menuOpen())" [attr.aria-expanded]="menuOpen()" aria-controls="primary-sidebar" [attr.aria-label]="menuOpen() ? 'بستن منو' : 'باز کردن منو'">☰</button><div class="breadcrumb"><span>پروزال</span><b>/</b><strong>فضای مدیریت</strong></div></div><div class="topbar-actions"><details class="appearance-menu"><summary aria-label="تنظیم ظاهر و اندازه نوشته">◐ <span>ظاهر</span></summary><div class="appearance-panel"><strong>رنگ محیط</strong><div class="theme-options">@for(option of themes;track option.value){<button type="button" [class.selected]="theme()===option.value" [attr.aria-pressed]="theme()===option.value" (click)="setTheme(option.value)"><span class="theme-swatch" [class]="'theme-swatch '+option.value" aria-hidden="true"><i></i></span>{{option.label}}</button>}</div><label class="font-control">اندازه نمایش <select [value]="fontSize()" (change)="setFontSize($any($event.target).value)"><option value="small">کوچک</option><option value="medium">متوسط</option><option value="large">بزرگ</option></select></label></div></details><a class="icon-button" routerLink="/my-notifications" aria-label="رفتن به اعلان‌های من">♧</a><div class="top-avatar">مد</div></div></header>
        <section class="page-content"><ng-content /></section><footer class="app-footer"><span>© ۱۴۰۵ پروزال</span><button type="button" class="btn btn-quiet" (click)="logout()">خروج از حساب</button></footer>
      </main>
      @if(menuOpen()){<button class="scrim" aria-label="بستن منو" (click)="menuOpen.set(false)"></button>}
    </div>`
})
export class AppShellComponent {
  readonly auth = inject(AuthService);
  readonly menuOpen=signal(false);
  readonly theme=signal('light');
  readonly fontSize=signal('medium');
  readonly themes=[{value:'light',label:'روشن'},{value:'dark',label:'تاریک'},{value:'green',label:'سبز'},{value:'earth',label:'خاکی'}];

  constructor() {
    try { this.setTheme(localStorage.getItem('prouzal-theme') ?? 'light'); this.setFontSize(localStorage.getItem('prouzal-font-size') ?? 'medium'); } catch { this.setTheme('light'); this.setFontSize('medium'); }
  }

  setFontSize(value: string): void {
    const size = ['small', 'medium', 'large'].includes(value) ? value : 'medium';
    this.fontSize.set(size);
    document.documentElement.dataset['fontSize'] = size;
    try { localStorage.setItem('prouzal-font-size', size); } catch { return; }
  }

  setTheme(value: string): void {
    const theme = ['light', 'dark', 'green', 'earth'].includes(value) ? value : 'light';
    this.theme.set(theme);
    document.documentElement.dataset['theme'] = theme;
    try { localStorage.setItem('prouzal-theme', theme); } catch { return; }
  }

  logout(): void { void this.auth.logout(); }

  @HostListener('document:keydown.escape')
  closeMenuOnEscape(): void {
    if (this.menuOpen()) this.menuOpen.set(false);
  }
}
