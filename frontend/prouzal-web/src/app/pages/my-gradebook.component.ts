import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

interface CourseGrade {
  courseId: string;
  courseTitle: string | null;
  enrollmentStatus: string;
  homeworkSubmissionCount: number;
  homeworkGradedCount: number;
  homeworkEarnedScore: number;
  homeworkMaxScore: number;
  homeworkPercentage: number | null;
  assessmentCount: number;
  assessmentEarnedPoints: number;
  assessmentTotalPoints: number;
  assessmentPercentage: number | null;
  updatedAt: string;
}
interface GradebookPage {
  items: CourseGrade[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

@Component({
  selector: 'pz-my-gradebook',
  standalone: true,
  template: `
    <section class="page-heading" dir="rtl">
      <div><h1>کارنامه من</h1><p>نتیجه تکالیف و آزمون‌های دوره‌هایی که در آن‌ها ثبت‌نام کرده‌ای.</p></div>
      <div class="no-print actions">
        <button class="btn btn-quiet" [disabled]="loading()" (click)="load()">↻ بروزرسانی</button>
        <button class="btn btn-primary" [disabled]="loading() || printing()" (click)="printFullReport()">
          {{printing()?'آماده‌سازی کارنامه...':'چاپ کارنامه کامل'}}
        </button>
      </div>
    </section>
    @if(error()){<p class="notice error" role="alert">{{error()}}</p>}
    @if(printMode()){<header class="print-header" dir="rtl"><h1>کارنامه آموزشی</h1><p>گزارش کامل دوره‌های ثبت‌نام‌شده</p><p>تاریخ تهیه: {{date(reportDate())}}</p><p>تعداد دوره‌ها: {{number(printItems().length)}}</p></header>}
    <section class="panel filters no-print" dir="rtl">
      <label>جست‌وجوی نام دوره
        <input type="search" [value]="query()" (input)="query.set($any($event.target).value)"
          (keydown.enter)="load(0)" maxlength="100" placeholder="نام دوره را وارد کن">
      </label>
      <button class="btn btn-primary" [disabled]="loading()" (click)="load(0)">جست‌وجو</button>
      <span class="muted">تعداد دوره‌ها: {{number(total())}}</span>
    </section>
    @if(loading()){<p role="status" class="loading">در حال دریافت کارنامه...</p>}
    <section class="course-list" dir="rtl">
      @for(course of (printMode() ? printItems() : items());track course.courseId){
        <article class="panel course-card">
          <div class="course-heading">
            <div><span class="eyebrow">دوره آموزشی</span><h2>{{course.courseTitle || 'دوره بدون عنوان'}}</h2></div>
            <span class="status" [class.completed]="course.enrollmentStatus==='COMPLETED'">
              {{course.enrollmentStatus==='COMPLETED'?'تکمیل‌شده':course.enrollmentStatus==='ACTIVE'?'در حال یادگیری':course.enrollmentStatus}}
            </span>
          </div>
          <div class="grade-grid">
            <section class="grade-section">
              <div class="grade-title"><span>📝</span><strong>تکالیف</strong></div>
              <div class="metric-row"><span>ارسال‌شده</span><strong>{{number(course.homeworkSubmissionCount)}}</strong></div>
              <div class="metric-row"><span>تصحیح‌شده</span><strong>{{number(course.homeworkGradedCount)}}</strong></div>
              <div class="score">{{number(course.homeworkEarnedScore)}} از {{number(course.homeworkMaxScore)}}</div>
              <div class="progress-track"><div class="progress-fill" [style.width.%]="course.homeworkPercentage ?? 0"></div></div>
              <strong class="percent">{{percent(course.homeworkPercentage)}}</strong>
            </section>
            <section class="grade-section">
              <div class="grade-title"><span>🎯</span><strong>آزمون‌ها</strong></div>
              <div class="metric-row"><span>آزمون‌های دارای نتیجه</span><strong>{{number(course.assessmentCount)}}</strong></div>
              <div class="metric-row"><span>امتیاز</span><strong>{{number(course.assessmentEarnedPoints)}} از {{number(course.assessmentTotalPoints)}}</strong></div>
              <div class="score">بهترین تلاش ثبت‌شده برای هر آزمون</div>
              <div class="progress-track"><div class="progress-fill assessment" [style.width.%]="course.assessmentPercentage ?? 0"></div></div>
              <strong class="percent">{{percent(course.assessmentPercentage)}}</strong>
            </section>
          </div>
          <p class="updated">آخرین به‌روزرسانی: {{date(course.updatedAt)}}</p>
        </article>
      } @empty {
        @if(!loading()){<div class="panel empty">برای این حساب هنوز دوره ثبت‌نام‌شده یا نتیجه‌ای وجود ندارد.</div>}
      }
    </section>
    @if(totalPages()>1 && !printMode()){
      <nav class="pagination" aria-label="صفحه‌بندی کارنامه" dir="rtl">
        <button class="btn btn-quiet" [disabled]="loading() || page()===0" (click)="load(page()-1)">صفحه قبل</button>
        <span>صفحه {{number(page()+1)}} از {{number(totalPages())}}</span>
        <button class="btn btn-quiet" [disabled]="loading() || page()+1>=totalPages()" (click)="load(page()+1)">صفحه بعد</button>
      </nav>
    }
  `,
  styles: [`
    .actions{display:flex;gap:.6rem;flex-wrap:wrap}.print-header{display:none}
    .filters{display:flex;align-items:end;gap:1rem;flex-wrap:wrap;margin-bottom:1rem}.filters label{display:grid;gap:.45rem;flex:1;min-width:220px}.filters input{width:100%;padding:.7rem;border:1px solid var(--border,#cbd5e1);border-radius:9px;background:var(--surface,#fff);color:inherit}.muted,.updated{color:var(--muted,#64748b);font-size:.9rem}
    .course-list{display:grid;gap:1rem}.course-card{padding:1.2rem}.course-heading{display:flex;align-items:center;justify-content:space-between;gap:1rem;margin-bottom:1rem}.course-heading h2{margin:.25rem 0 0}.eyebrow{font-size:.78rem;color:var(--muted,#64748b)}.status{font-size:.82rem;border-radius:20px;padding:.35rem .7rem;background:#e0f2fe;color:#075985;white-space:nowrap}.status.completed{background:#dcfce7;color:#166534}
    .grade-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:1rem}.grade-section{border:1px solid var(--border,#e2e8f0);border-radius:12px;padding:1rem;min-width:0}.grade-title{display:flex;gap:.5rem;align-items:center;margin-bottom:.8rem}.metric-row{display:flex;justify-content:space-between;gap:.5rem;margin:.5rem 0;font-size:.92rem}.score{margin-top:.8rem;font-weight:600}.progress-track{height:9px;background:var(--surface-muted,#e2e8f0);border-radius:20px;overflow:hidden;margin:.7rem 0}.progress-fill{height:100%;background:#0d9488;border-radius:20px}.progress-fill.assessment{background:#6366f1}.percent{font-size:.9rem}.updated{margin:.9rem 0 0}.empty{text-align:center;padding:2rem;color:var(--muted,#64748b)}.pagination{display:flex;justify-content:center;align-items:center;gap:1rem;margin:1.2rem 0}.loading{padding:1rem}.notice{padding:.8rem 1rem;border-radius:10px}.error{background:#fee2e2;color:#991b1b}
    @media(max-width:650px){.grade-grid{grid-template-columns:1fr}.course-heading{align-items:flex-start;flex-direction:column}.filters{align-items:stretch}}
    @media print {
      :host{color:#111;background:#fff;font-size:10pt}
      .no-print,.pagination,.notice,.loading{display:none!important}
      .print-header{display:block;text-align:center;margin:0 0 1.5rem;padding-bottom:1rem;border-bottom:2px solid #222}
      .print-header h1{font-size:20pt;margin:0 0 .4rem}
      .course-list{display:block}
      .course-card{break-inside:avoid;page-break-inside:avoid;border:1px solid #999!important;box-shadow:none!important;margin:0 0 1rem;padding:1rem}
      .grade-section{border:1px solid #bbb!important}
      .status{border:1px solid #777;background:#fff!important;color:#111!important}
      .progress-track{border:1px solid #aaa;background:#fff!important}
      .progress-fill{background:#777!important}
      .updated,.muted{color:#333!important}
      @page{size:A4 portrait;margin:14mm}
    }
  `]
})
export class MyGradebookComponent {
  private readonly http = inject(HttpClient);
  readonly items = signal<CourseGrade[]>([]);
  readonly page = signal(0);
  readonly size = signal(10);
  readonly total = signal(0);
  readonly totalPages = signal(0);
  readonly query = signal('');
  readonly loading = signal(false);
  readonly error = signal('');
  readonly printing = signal(false);
  readonly printMode = signal(false);
  readonly printItems = signal<CourseGrade[]>([]);
  readonly reportDate = signal(new Date().toISOString());

  constructor() {
    void this.load(0);
    window.addEventListener('afterprint', () => this.printMode.set(false));
  }

  async load(page = this.page()): Promise<void> {
    this.loading.set(true);
    this.error.set('');
    try {
      const term = this.query().trim();
      const result = await firstValueFrom(this.http.get<GradebookPage>('/api/v1/me/gradebook', {
        params: { page, size: this.size(), ...(term ? { q: term } : {}) }
      }));
      this.items.set(result.items);
      this.page.set(result.page);
      this.total.set(result.totalElements);
      this.totalPages.set(result.totalPages);
    } catch {
      this.error.set('دریافت کارنامه ناموفق بود. لطفاً اتصال و وضعیت ثبت‌نام خود را بررسی کن.');
      this.items.set([]);
    } finally {
      this.loading.set(false);
    }
  }

  async printFullReport(): Promise<void> {
    this.printing.set(true);
    this.error.set('');
    try {
      const first = await firstValueFrom(this.http.get<GradebookPage>('/api/v1/me/gradebook', {
        params: { page: 0, size: 50 }
      }));
      const all = [...first.items];
      for (let page = 1; page < first.totalPages; page++) {
        const next = await firstValueFrom(this.http.get<GradebookPage>('/api/v1/me/gradebook', {
          params: { page, size: 50 }
        }));
        all.push(...next.items);
      }
      this.printItems.set(all);
      this.reportDate.set(new Date().toISOString());
      this.printMode.set(true);
      window.setTimeout(() => window.print(), 100);
    } catch {
      this.error.set('تهیه نسخه چاپی کارنامه ناموفق بود. لطفاً دوباره تلاش کن.');
    } finally {
      this.printing.set(false);
    }
  }

  number(value: number): string { return new Intl.NumberFormat('fa-IR').format(value ?? 0); }
  percent(value: number | null): string { return value === null ? 'هنوز نمره‌ای ثبت نشده' : this.number(value) + '٪'; }
  date(value: string): string {
    return value ? new Intl.DateTimeFormat('fa-IR', { dateStyle: 'medium' }).format(new Date(value)) : '—';
  }
}
