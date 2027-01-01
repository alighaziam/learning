import { Component, HostListener, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { filter } from 'rxjs';
import { AuthService } from '../core/auth.service';

@Component({
  selector:'pz-app-shell',standalone:true,imports:[RouterLink,RouterLinkActive],
  styles:[`
    .nav-list { gap: 5px; }
    .nav-icon { width: 19px; height: 19px; flex: 0 0 19px; }
    .nav-group { min-width: 0; }
    .nav-group-toggle { width: 100%; min-height: 44px; display: flex; align-items: center; gap: 12px; padding: 0 12px; border: 0; border-radius: 10px; background: transparent; color: #e0ebfc; font: inherit; font-weight: 600; text-align: start; cursor: pointer; }
    .nav-group-toggle:hover, .nav-group-toggle[aria-expanded='true'] { background: #ffffff12; color: #fff; }
    .nav-group-toggle > span { flex: 1; }
    .nav-chevron { width: 16px; height: 16px; flex: 0 0 16px; opacity: .75; transition: transform .18s; }
    .nav-chevron.expanded { transform: rotate(180deg); }
    .nav-children { margin: 4px 21px 7px 0; padding-right: 8px; border-right: 1px solid #ffffff35; }
    .nav-children[hidden] { display: none; }
    .nav-children a { min-height: 40px; display: flex; align-items: center; gap: 10px; padding: 8px 10px; border-radius: 9px; color: #d9e8fb; line-height: 1.5; transition: background .18s; }
    .nav-children a .nav-icon { width: 17px; height: 17px; flex-basis: 17px; opacity: .85; }
    .nav-children a:hover { background: #ffffff12; color: #fff; }
    .nav-children a.active { background: #2869c9; color: #fff; font-weight: 700; }
    :host-context(html[data-theme='green']) .nav-children a.active { background: #2f8b70; }
    :host-context(html[data-theme='earth']) .nav-children a.active { background: #9d7954; }
    .nav-group-toggle:focus-visible, .nav-children a:focus-visible { outline: 3px solid #a99efb; outline-offset: -3px; }
  `],
  template:`
    <div class="app-frame">
      <aside id="primary-sidebar" class="sidebar" [class.sidebar-open]="menuOpen()">
        <a class="brand" routerLink="/" (click)="menuOpen.set(false)"><span class="brand-mark">پ</span><span><strong>پروزال</strong><small>مدرسه هوشمند مجازی</small></span></a>
        <div class="workspace-label">فضای مدیریت</div>
        <nav class="nav-list" aria-label="منوی اصلی">
          <a class="nav-home" routerLink="/" [routerLinkActiveOptions]="{exact:true}" routerLinkActive="active" (click)="menuOpen.set(false)"><svg class="nav-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 10.5 12 3l9 7.5M5 9.5V21h14V9.5M9 21v-7h6v7"/></svg><span>داشبورد</span></a>
          @for(group of navGroups; track group.id) {
            <section class="nav-group">
              <button type="button" class="nav-group-toggle" [attr.aria-expanded]="openGroup() === group.id" [attr.aria-controls]="'nav-' + group.id" (click)="toggleGroup(group.id)">
                <svg class="nav-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path [attr.d]="group.icon"/></svg><span>{{group.label}}</span><svg class="nav-chevron" [class.expanded]="openGroup() === group.id" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="m6 9 6 6 6-6"/></svg>
              </button>
              <div class="nav-children" [id]="'nav-' + group.id" [hidden]="openGroup() !== group.id">
                @for(link of group.links; track link.path) {
                  <a [routerLink]="link.path" routerLinkActive="active" (click)="menuOpen.set(false)"><svg class="nav-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path [attr.d]="link.icon"/></svg><span>{{link.label}}</span></a>
                }
              </div>
            </section>
          }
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
  private readonly router = inject(Router);
  readonly menuOpen=signal(false);
  readonly openGroup=signal<string | null>(null);
  private readonly icons = {
    book:'M4 5.5A2.5 2.5 0 0 1 6.5 3H20v16H6.5A2.5 2.5 0 0 0 4 21V5.5ZM4 21a2.5 2.5 0 0 1 2.5-2.5H20M8 7h8M8 11h8',
    video:'M3 6h12v12H3zM15 10l6-3v10l-6-3z',
    check:'M5 3h14v18H5zM8 8h8M8 12h8M8 16l2 2 4-4',
    game:'M7 8h10a4 4 0 0 1 3.9 3.1l.8 4a3 3 0 0 1-4.8 2.9L15 16H9l-1.9 2a3 3 0 0 1-4.8-2.9l.8-4A4 4 0 0 1 7 8ZM7 11v4M5 13h4M16 12h.01M18 14h.01',
    user:'M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8ZM4 21a8 8 0 0 1 16 0',
    calendar:'M4 5h16v16H4zM8 3v4M16 3v4M4 10h16M8 14h3M8 17h3',
    chart:'M4 20h16M6 17v-5M11 17V7M16 17v-8M21 17V4',
    bell:'M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9ZM10 21h4',
    school:'M3 10 12 4l9 6v10H3V10ZM9 20v-6h6v6M9 9h6',
    wallet:'M4 6h15v14H4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h13M15 11h6v5h-6a2.5 2.5 0 0 1 0-5Z'
  };
  readonly theme=signal('light');
  readonly fontSize=signal('medium');
  readonly themes=[{value:'light',label:'روشن'},{value:'dark',label:'تاریک'},{value:'green',label:'سبز'},{value:'earth',label:'خاکی'}];

  constructor() {
    try { this.setTheme(localStorage.getItem('prouzal-theme') ?? 'light'); this.setFontSize(localStorage.getItem('prouzal-font-size') ?? 'medium'); } catch { this.setTheme('light'); this.setFontSize('medium'); }
    this.openCurrentGroup(this.router.url);
    this.router.events.pipe(filter((event): event is NavigationEnd => event instanceof NavigationEnd), takeUntilDestroyed()).subscribe(event => this.openCurrentGroup(event.urlAfterRedirects));
  }

  get navGroups() {
    const icon = this.icons;
    const learner = this.auth.hasRole('LEARNER');
    const teacher = this.auth.hasRole('TEACHER');
    return [
      {id:'learning',label:'آموزش و یادگیری',icon:icon.book,links:[
        {path:'/catalog',label:'فهرست دوره‌ها',icon:icon.book},
        ...(this.auth.canReadCourses ? [{path:'/courses',label:'مدیریت دوره‌ها',icon:icon.book}] : []),
        {path:'/lessons',label:'محتوای آموزشی',icon:icon.book},{path:'/enrollments',label:'ثبت‌نام‌ها',icon:icon.user},{path:'/assessments',label:'آزمون‌ها',icon:icon.check},
        {path:'/my-lessons',label:'درس‌های من',icon:icon.book},{path:'/my-assessments',label:'آزمون‌های من',icon:icon.check},{path:'/homework',label:'تکلیف‌ها',icon:icon.check},
        ...(teacher || learner ? [{path:'/online-class',label:'کلاس آنلاین',icon:icon.video}] : [])
      ]},
      {id:'create',label:'ساخت و بازی',icon:icon.game,links:[{path:'/lesson-studio',label:'کارگاه آموزش و ساخت ویدئو',icon:icon.video},{path:'/games',label:'شهر بازی',icon:icon.game},{path:'/tutor',label:'یار تمرین ریاضی',icon:icon.check}]},
      ...(learner ? [{id:'progress',label:'پیشرفت من',icon:icon.chart,links:[{path:'/my-gradebook',label:'کارنامه من',icon:icon.chart},{path:'/my-progress',label:'پیشرفت یادگیری من',icon:icon.chart},{path:'/my-certificates',label:'گواهی‌های من',icon:icon.check},{path:'/calendar',label:'تقویم آموزشی',icon:icon.calendar},{path:'/my-attendance',label:'حضور و غیاب من',icon:icon.calendar}]}] : []),
      ...(teacher ? [{id:'teacher',label:'فضای معلم',icon:icon.school,links:[{path:'/teacher/homework',label:'کلاس‌ها و تصحیح تکالیف',icon:icon.check},{path:'/teacher/attendance',label:'حضور و غیاب کلاس‌ها',icon:icon.calendar},{path:'/teacher/schedule',label:'برنامه هفتگی من',icon:icon.calendar},...(!learner ? [{path:'/calendar',label:'تقویم آموزشی',icon:icon.calendar}] : [])]}] : []),
      ...(this.auth.isAdmin ? [{id:'school',label:'مدیریت مدرسه',icon:icon.school,links:[{path:'/academic',label:'سال تحصیلی و کلاس‌ها',icon:icon.school},{path:'/access',label:'کاربران و دسترسی‌ها',icon:icon.user},{path:'/audit-events',label:'گزارش رویدادها',icon:icon.chart},{path:'/notifications',label:'مدیریت اعلان‌ها',icon:icon.bell},{path:'/analytics',label:'گزارش‌ها و آمار',icon:icon.chart}]}] : []),
      {id:'people',label:'کاربران و خانواده',icon:icon.user,links:[{path:'/learners',label:'هنرجویان',icon:icon.user},{path:'/family-links',label:'ارتباط والد و هنرجو',icon:icon.user},{path:'/guardian-portal',label:'پنل والدین',icon:icon.chart}]},
      {id:'account',label:'حساب کاربری و مالی',icon:icon.wallet,links:[{path:'/my-profile',label:'پروفایل من',icon:icon.user},{path:'/my-notifications',label:'اعلان‌های من',icon:icon.bell},{path:'/billing',label:'امور مالی',icon:icon.wallet}]}
    ];
  }

  toggleGroup(id: string): void { this.openGroup.update(current => current === id ? null : id); }

  private openCurrentGroup(url: string): void {
    const path = url.split(/[?#]/)[0];
    const group = this.navGroups.find(item => item.links.some(link => path === link.path || path.startsWith(link.path + '/')));
    this.openGroup.set(group?.id ?? null);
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
