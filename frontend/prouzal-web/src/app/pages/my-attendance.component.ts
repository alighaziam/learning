import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

interface AttendanceRecord {
  sessionId: string;
  date: string;
  courseId: string;
  courseTitle: string | null;
  classroomId: string;
  classroomTitle: string | null;
  status: 'PRESENT' | 'ABSENT' | 'LATE' | 'EXCUSED';
  note: string | null;
  markedAt: string | null;
}
interface AttendancePage {
  items: AttendanceRecord[];
  summary: { total: number; present: number; absent: number; late: number; excused: number };
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

@Component({
  selector: 'pz-my-attendance',
  standalone: true,
  template: `
    <section class="page-heading" dir="rtl">
      <div><h1>حضور و غیاب من</h1><p>سوابق حضور، غیبت و تأخیر کلاس‌هایت را مشاهده کن.</p></div>
      <button class="btn btn-quiet" [disabled]="loading()" (click)="load()">↻ بروزرسانی</button>
    </section>
    @if(error()){<p class="notice error" role="alert">{{error()}}</p>}
    <section class="summary-grid" dir="rtl" aria-label="خلاصه حضور و غیاب">
      <article class="panel summary-card"><span>کل جلسات ثبت‌شده</span><strong>{{number(summary().total)}}</strong></article>
      <article class="panel summary-card present"><span>حاضر</span><strong>{{number(summary().present)}}</strong></article>
      <article class="panel summary-card absent"><span>غایب</span><strong>{{number(summary().absent)}}</strong></article>
      <article class="panel summary-card late"><span>با تأخیر</span><strong>{{number(summary().late)}}</strong></article>
      <article class="panel summary-card excused"><span>غیبت موجه</span><strong>{{number(summary().excused)}}</strong></article>
    </section>
    <section class="panel filters" dir="rtl">
      <label>جست‌وجوی درس
        <input type="search" maxlength="100" [value]="query()" (input)="query.set($any($event.target).value)"
          (keydown.enter)="load(0)" placeholder="نام درس">
      </label>
      <label>از تاریخ <input type="date" [value]="from()" (change)="from.set($any($event.target).value)"></label>
      <label>تا تاریخ <input type="date" [value]="to()" (change)="to.set($any($event.target).value)"></label>
      <button class="btn btn-primary" [disabled]="loading()" (click)="load(0)">اعمال فیلتر</button>
    </section>
    @if(loading()){<p class="loading" role="status">در حال دریافت سوابق...</p>}
    <section class="records" dir="rtl">
      @for(record of items();track record.sessionId){
        <article class="panel record-card">
          <div class="record-main">
            <div><h2>{{record.courseTitle || 'درس بدون عنوان'}}</h2><p>{{record.classroomTitle || 'کلاس'}} · {{date(record.date)}}</p></div>
            <span class="status" [class.present]="record.status==='PRESENT'" [class.absent]="record.status==='ABSENT'"
              [class.late]="record.status==='LATE'" [class.excused]="record.status==='EXCUSED'">{{statusLabel(record.status)}}</span>
          </div>
          @if(record.note){<p class="note">توضیحات: {{record.note}}</p>}
        </article>
      } @empty {
        @if(!loading()){<div class="panel empty">برای فیلترهای انتخاب‌شده سابقه‌ای ثبت نشده است.</div>}
      }
    </section>
    @if(totalPages()>1){
      <nav class="pagination" aria-label="صفحه‌بندی سوابق حضور و غیاب" dir="rtl">
        <button class="btn btn-quiet" [disabled]="loading() || page()===0" (click)="load(page()-1)">صفحه قبل</button>
        <span>صفحه {{number(page()+1)}} از {{number(totalPages())}}</span>
        <button class="btn btn-quiet" [disabled]="loading() || page()+1>=totalPages()" (click)="load(page()+1)">صفحه بعد</button>
      </nav>
    }
  `,
  styles: [`
    .summary-grid{display:grid;grid-template-columns:repeat(5,minmax(0,1fr));gap:.75rem;margin-bottom:1rem}.summary-card{padding:1rem;display:grid;gap:.45rem}.summary-card span{font-size:.84rem;color:var(--muted,#64748b)}.summary-card strong{font-size:1.45rem}.summary-card.present strong{color:#15803d}.summary-card.absent strong{color:#b91c1c}.summary-card.late strong{color:#b45309}.summary-card.excused strong{color:#0369a1}
    .filters{display:flex;align-items:end;gap:.8rem;flex-wrap:wrap;padding:1rem;margin-bottom:1rem}.filters label{display:grid;gap:.4rem;flex:1;min-width:145px;font-size:.88rem}.filters input{width:100%;padding:.65rem;border:1px solid var(--border,#cbd5e1);border-radius:9px;background:var(--surface,#fff);color:inherit}.records{display:grid;gap:.75rem}.record-card{padding:1rem}.record-main{display:flex;justify-content:space-between;align-items:center;gap:1rem}.record-main h2{margin:0;font-size:1.05rem}.record-main p,.note{margin:.4rem 0 0;color:var(--muted,#64748b);font-size:.88rem}.status{border-radius:20px;padding:.35rem .7rem;font-size:.82rem;white-space:nowrap;background:#e2e8f0;color:#334155}.status.present{background:#dcfce7;color:#166534}.status.absent{background:#fee2e2;color:#991b1b}.status.late{background:#fef3c7;color:#92400e}.status.excused{background:#dbeafe;color:#1e40af}.empty{text-align:center;padding:2rem;color:var(--muted,#64748b)}.pagination{display:flex;justify-content:center;align-items:center;gap:1rem;margin:1.2rem 0}.loading{padding:1rem}.notice{padding:.8rem 1rem;border-radius:10px}.error{background:#fee2e2;color:#991b1b}
    @media(max-width:850px){.summary-grid{grid-template-columns:repeat(3,minmax(0,1fr))}}@media(max-width:560px){.summary-grid{grid-template-columns:repeat(2,minmax(0,1fr))}.record-main{align-items:flex-start;flex-direction:column}}
  `]
})
export class MyAttendanceComponent {
  private readonly http = inject(HttpClient);
  readonly items = signal<AttendanceRecord[]>([]);
  readonly summary = signal<AttendancePage['summary']>({ total: 0, present: 0, absent: 0, late: 0, excused: 0 });
  readonly page = signal(0);
  readonly totalPages = signal(0);
  readonly query = signal('');
  readonly from = signal('');
  readonly to = signal('');
  readonly loading = signal(false);
  readonly error = signal('');

  constructor() { void this.load(0); }

  async load(page = this.page()): Promise<void> {
    if (this.from() && this.to() && this.from() > this.to()) {
      this.error.set('تاریخ شروع نمی‌تواند بعد از تاریخ پایان باشد.');
      return;
    }
    this.loading.set(true);
    this.error.set('');
    try {
      const term = this.query().trim();
      const result = await firstValueFrom(this.http.get<AttendancePage>('/api/v1/me/attendance', {
        params: { page, size: 20, ...(term ? { q: term } : {}),
          ...(this.from() ? { from: this.from() } : {}), ...(this.to() ? { to: this.to() } : {}) }
      }));
      this.items.set(result.items);
      this.summary.set(result.summary);
      this.page.set(result.page);
      this.totalPages.set(result.totalPages);
    } catch {
      this.error.set('دریافت سوابق حضور و غیاب ناموفق بود. لطفاً دوباره تلاش کن.');
      this.items.set([]);
      this.summary.set({ total: 0, present: 0, absent: 0, late: 0, excused: 0 });
      this.totalPages.set(0);
      this.page.set(0);
    } finally {
      this.loading.set(false);
    }
  }

  number(value: number): string { return new Intl.NumberFormat('fa-IR').format(value ?? 0); }
  date(value: string): string {
    return value ? new Intl.DateTimeFormat('fa-IR', { dateStyle: 'medium' }).format(new Date(value + 'T12:00:00')) : '—';
  }
  statusLabel(status: AttendanceRecord['status']): string {
    return ({ PRESENT: 'حاضر', ABSENT: 'غایب', LATE: 'با تأخیر', EXCUSED: 'غیبت موجه' })[status];
  }
}
