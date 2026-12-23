import { Component, signal } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';

@Component({
  selector: 'pz-app-shell',
  standalone: true,
  imports: [RouterLink, RouterLinkActive],
  template: `
    <div class="app-frame">
      <aside class="sidebar" [class.sidebar-open]="menuOpen()">
        <a class="brand" routerLink="/" (click)="menuOpen.set(false)">
          <span class="brand-mark">پ</span>
          <span><strong>پروزال</strong><small>سامانه مدیریت یادگیری</small></span>
        </a>
        <div class="workspace-label">فضای مدیریت</div>
        <nav class="nav-list" aria-label="منوی اصلی">
          <a routerLink="/" [routerLinkActiveOptions]="{ exact: true }" routerLinkActive="active" (click)="menuOpen.set(false)">
            <span class="nav-icon">⌂</span><span>نمای کلی</span>
          </a>
          <div class="nav-caption">مدیریت آموزش</div>
          <a routerLink="/courses" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">▤</span><span>دوره‌ها</span><span class="nav-count">۱۲</span></a>
          <a routerLink="/lessons" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">▧</span><span>محتوای آموزشی</span></a>
          <a routerLink="/enrollments" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">♧</span><span>ثبت‌نام‌ها</span></a>
          <a routerLink="/assessments" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">✓</span><span>آزمون‌ها</span></a>
          <div class="nav-caption">مدیریت کاربران</div>
          <a routerLink="/learners" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">♙</span><span>هنرجویان</span></a>
          <a routerLink="/notifications" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">♧</span><span>اعلان‌ها</span></a>
          <div class="nav-caption">عملکرد کسب‌وکار</div>
          <a routerLink="/billing" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">◈</span><span>امور مالی</span></a>
          <a routerLink="/analytics" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">▥</span><span>گزارش‌ها</span></a>
        </nav>
        <div class="sidebar-bottom">
          <div class="help-card"><span class="help-icon">؟</span><div><strong>نیاز به راهنمایی دارید؟</strong><small>با تیم پشتیبانی در ارتباط باشید</small></div><span>←</span></div>
          <div class="profile-row"><div class="avatar">ع‌غ</div><div class="profile-meta"><strong>مدیر سیستم</strong><small>مدیریت پروزال</small></div><button class="more-button" aria-label="تنظیمات حساب">•••</button></div>
        </div>
      </aside>
      <main class="main-area">
        <header class="topbar">
          <div class="topbar-start">
            <button class="mobile-menu" (click)="menuOpen.set(!menuOpen())" aria-label="باز کردن منو">☰</button>
            <div class="breadcrumb"><span>پروزال</span><b>/</b><strong>فضای مدیریت</strong></div>
          </div>
          <div class="topbar-actions">
            <label class="global-search"><span>⌕</span><input aria-label="جست‌وجو" placeholder="جست‌وجو در پروزال..." /><kbd>⌘ K</kbd></label>
            <button class="icon-button" aria-label="اعلان‌ها">♧<i></i></button>
            <div class="top-avatar">ع‌غ</div>
          </div>
        </header>
        <section class="page-content"><ng-content /></section>
        <footer class="app-footer"><span>© ۱۴۰۵ پروزال</span><span>ساخته‌شده برای یادگیری بهتر</span></footer>
      </main>
      @if (menuOpen()) { <button class="scrim" aria-label="بستن منو" (click)="menuOpen.set(false)"></button> }
    </div>
  `
})
export class AppShellComponent {
  readonly menuOpen = signal(false);
}