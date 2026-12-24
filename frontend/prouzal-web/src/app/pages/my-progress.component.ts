import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

interface CourseProgress {
  courseId: string;
  courseTitle: string | null;
  enrollmentStatus: string;
  totalLessons: number;
  completedLessons: number;
  completionPercentage: number | null;
  lastActivity: string;
}
interface ProgressPage {
  items: CourseProgress[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

@Component({
  selector: 'pz-my-progress',
  standalone: true,
  template: `
    <section class="page-heading" dir="rtl">
      <div><h1>پیشرفت یادگیری من</h1><p>میزان تکمیل درس‌های منتشرشده در هر دوره را دنبال کن.</p></div>
      <button class="btn btn-quiet" [disabled]="loading()" (click)="load()">↻ بروزرسانی</button>
    </section>
    @if(error()){<p class="notice error" role="alert">{{error()}}</p>}
    <section class="panel filters" dir="rtl">
      <label>جست‌وجوی دوره
        <input type="search" [value]="query()" (input)="query.set($any($event.target).value)"
          (keydown.enter)="load(0)" maxlength="100" placeholder="نام دوره را وارد کن">
      </label>
      <button class="btn btn-primary" [disabled]="loading()" (click)="load(0)">جست‌وجو</button>
      <span class="muted">دوره‌ها: {{number(total())}}</span>
    </section>
    @if(loading()){<p class="loading" role="status">در حال محاسبه پیشرفت...</p>}
    <section class="course-list" dir="rtl">
      @for(course of items();track course.courseId){
        <article class="panel progress-card">
          <div class="card-heading">
            <div><span class="eyebrow">دوره آموزشی</span><h2>{{course.courseTitle || 'دوره بدون عنوان'}}</h2></div>
            <span class="status" [class.completed]="course.enrollmentStatus==='COMPLETED'">
              {{course.enrollmentStatus==='COMPLETED'?'تکمیل‌شده':course.enrollmentStatus==='ACTIVE'?'در حال یادگیری':course.enrollmentStatus}}
            </span>
          </div>
          <div class="progress-summary">
            <strong class="percent">{{percent(course.completionPercentage)}}</strong>
            <span>{{number(course.completedLessons)}} درس از {{number(course.totalLessons)}} درس تکمیل شده</span>
          </div>
          <div class="progress-track" role="progressbar" [attr.aria-valuenow]="course.completionPercentage ?? 0"
            aria-valuemin="0" aria-valuemax="100" [attr.aria-label]="'پیشرفت دوره '+(course.courseTitle || '')">
            <div class="progress-fill" [style.width.%]="course.completionPercentage ?? 0"></div>
          </div>
          @if(course.totalLessons===0){<p class="muted">هنوز درس منتشرشده‌ای برای این دوره وجود ندارد.</p>}
          <p class="updated">آخرین فعالیت: {{date(course.lastActivity)}}</p>
        </article>
      } @empty {
        @if(!loading()){<div class="panel empty">هنوز در دوره‌ای ثبت‌نام نکرده‌ای یا نتیجه‌ای برای نمایش وجود ندارد.</div>}
      }
    </section>
    @if(totalPages()>1){
      <nav class="pagination" aria-label="صفحه‌بندی پیشرفت یادگیری" dir="rtl">
        <button class="btn btn-quiet" [disabled]="loading() || page()===0" (click)="load(page()-1)">صفحه قبل</button>
        <span>صفحه {{number(page()+1)}} از {{number(totalPages())}}</span>
        <button class="btn btn-quiet" [disabled]="loading() || page()+1>=totalPages()" (click)="load(page()+1)">صفحه بعد</button>
      </nav>
    }
  `,
  styles: [`
    .filters{display:flex;align-items:end;gap:1rem;flex-wrap:wrap;margin-bottom:1rem}.filters label{display:grid;gap:.45rem;flex:1;min-width:220px}.filters input{width:100%;padding:.7rem;border:1px solid var(--border,#cbd5e1);border-radius:9px;background:var(--surface,#fff);color:inherit}.muted,.updated{color:var(--muted,#64748b);font-size:.9rem}
    .course-list{display:grid;gap:1rem}.progress-card{padding:1.2rem}.card-heading{display:flex;justify-content:space-between;align-items:center;gap:1rem}.card-heading h2{margin:.25rem 0 0}.eyebrow{font-size:.78rem;color:var(--muted,#64748b)}.status{font-size:.82rem;border-radius:20px;padding:.35rem .7rem;background:#e0f2fe;color:#075985;white-space:nowrap}.status.completed{background:#dcfce7;color:#166534}
    .progress-summary{display:flex;justify-content:space-between;align-items:center;gap:1rem;margin:1.2rem 0 .6rem}.percent{font-size:1.2rem}.progress-track{height:12px;background:var(--surface-muted,#e2e8f0);border-radius:20px;overflow:hidden}.progress-fill{height:100%;background:#0d9488;border-radius:20px;transition:width .2s ease}.updated{margin:.9rem 0 0}.empty{text-align:center;padding:2rem;color:var(--muted,#64748b)}.pagination{display:flex;justify-content:center;align-items:center;gap:1rem;margin:1.2rem 0}.loading{padding:1rem}.notice{padding:.8rem 1rem;border-radius:10px}.error{background:#fee2e2;color:#991b1b}
    @media(max-width:600px){.card-heading{align-items:flex-start;flex-direction:column}.progress-summary{align-items:flex-start;flex-direction:column;gap:.35rem}.filters{align-items:stretch}}
  `]
})
export class MyProgressComponent {
  private readonly http = inject(HttpClient);
  readonly items = signal<CourseProgress[]>([]);
  readonly page = signal(0);
  readonly size = signal(10);
  readonly total = signal(0);
  readonly totalPages = signal(0);
  readonly query = signal('');
  readonly loading = signal(false);
  readonly error = signal('');

  constructor() { void this.load(0); }

  async load(page = this.page()): Promise<void> {
    this.loading.set(true);
    this.error.set('');
    try {
      const term = this.query().trim();
      const result = await firstValueFrom(this.http.get<ProgressPage>('/api/v1/me/learning/progress', {
        params: { page, size: this.size(), ...(term ? { q: term } : {}) }
      }));
      this.items.set(result.items);
      this.page.set(result.page);
      this.total.set(result.totalElements);
      this.totalPages.set(result.totalPages);
    } catch {
      this.error.set('دریافت وضعیت پیشرفت ناموفق بود. لطفاً دوباره تلاش کن.');
      this.items.set([]);
    } finally {
      this.loading.set(false);
    }
  }

  number(value: number): string { return new Intl.NumberFormat('fa-IR').format(value ?? 0); }
  percent(value: number | null): string { return value === null ? '—' : this.number(value) + '٪'; }
  date(value: string): string {
    return value ? new Intl.DateTimeFormat('fa-IR', { dateStyle: 'medium' }).format(new Date(value)) : '—';
  }
}
