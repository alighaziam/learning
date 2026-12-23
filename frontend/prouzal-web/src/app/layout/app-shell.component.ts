import { Component, HostListener, signal } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';

@Component({
  selector:'pz-app-shell',standalone:true,imports:[RouterLink,RouterLinkActive],
  template:`
    <div class="app-frame">
      <aside id="primary-sidebar" class="sidebar" [class.sidebar-open]="menuOpen()">
        <a class="brand" routerLink="/" (click)="menuOpen.set(false)"><span class="brand-mark">پ</span><span><strong>پروزال</strong><small>سامانه مدیریت یادگیری</small></span></a>
        <div class="workspace-label">فضای مدیریت</div>
        <nav class="nav-list" aria-label="منوی اصلی">
          <a routerLink="/" [routerLinkActiveOptions]="{exact:true}" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">⌂</span><span>داشبورد</span></a>
          <div class="nav-caption">مدیریت آموزش</div>
          <a routerLink="/courses" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">▤</span><span>مدیریت دوره‌ها</span></a>
          <a routerLink="/lessons" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">▧</span><span>محتوای آموزشی</span></a>
          <a routerLink="/enrollments" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">♧</span><span>ثبت‌نام‌ها</span></a>
          <a routerLink="/assessments" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">✓</span><span>آزمون‌ها</span></a>
          <div class="nav-caption">مدیریت کاربران</div>
          <a routerLink="/learners" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">♙</span><span>هنرجویان</span></a>
          <a routerLink="/notifications" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">♧</span><span>اعلان‌ها</span></a>
          <div class="nav-caption">عملکرد کسب‌وکار</div>
          <a routerLink="/billing" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">◈</span><span>امور مالی</span></a>
          <a routerLink="/analytics" routerLinkActive="active" (click)="menuOpen.set(false)"><span class="nav-icon">▥</span><span>گزارش‌ها و آمار</span></a>
        </nav>
        <div class="sidebar-bottom"><div class="help-card"><span class="help-icon">؟</span><div><strong>نیاز به راهنمایی دارید؟</strong><small>با تیم پشتیبانی در ارتباط باشید</small></div><span>←</span></div><div class="profile-row"><div class="avatar">مد</div><div class="profile-meta"><strong>مدیر سیستم</strong><small>فضای مدیریت پروزال</small></div><span class="more-button" aria-hidden="true">•••</span></div></div>
      </aside>
      <main class="main-area">
        <header class="topbar"><div class="topbar-start"><button class="mobile-menu" type="button" (click)="menuOpen.set(!menuOpen())" [attr.aria-expanded]="menuOpen()" aria-controls="primary-sidebar" [attr.aria-label]="menuOpen() ? 'بستن منو' : 'باز کردن منو'">☰</button><div class="breadcrumb"><span>پروزال</span><b>/</b><strong>فضای مدیریت</strong></div></div><div class="topbar-actions"><div class="global-search" aria-label="سامانه مدیریت پروزال"><span>⌕</span><span>سامانه مدیریت پروزال</span></div><a class="icon-button" routerLink="/notifications" aria-label="رفتن به اعلان‌ها">♧</a><div class="top-avatar">مد</div></div></header>
        <section class="page-content"><ng-content /></section><footer class="app-footer"><span>© ۱۴۰۵ پروزال</span><span>سامانه مدیریت یادگیری</span></footer>
      </main>
      @if(menuOpen()){<button class="scrim" aria-label="بستن منو" (click)="menuOpen.set(false)"></button>}
    </div>`
})
export class AppShellComponent {
  readonly menuOpen=signal(false);

  @HostListener('document:keydown.escape')
  closeMenuOnEscape(): void {
    if (this.menuOpen()) this.menuOpen.set(false);
  }
}
