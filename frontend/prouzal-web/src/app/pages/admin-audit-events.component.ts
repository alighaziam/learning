import { HttpClient, HttpParams } from '@angular/common/http';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, of } from 'rxjs';

interface AuditEvent {
  id: string;
  actorSubject: string | null;
  action: string;
  entityType: string;
  entityId: string;
  outcome: string;
  requestId: string | null;
  details: string | null;
  occurredAt: string;
}

interface AuditPage {
  content: AuditEvent[];
  number: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

@Component({
  selector: 'pz-admin-audit-events',
  standalone: true,
  template: `
    <section class="audit-page" dir="rtl">
      <header class="page-heading">
        <div>
          <h1>گزارش رویدادهای امنیتی و مدیریتی</h1>
          <p>سوابق تغییرات حساس، عملیات مدیریتی و فعالیت‌های آموزشی</p>
        </div>
        <button type="button" class="refresh" (click)="load()" [disabled]="loading()">بروزرسانی</button>
      </header>

      <form class="filters" (submit)="applyFilters(); $event.preventDefault()">
        <label>شناسه کاربر اجراکننده
          <input type="text" [value]="actorSubject()" (input)="actorSubject.set($any($event.target).value)" maxlength="255">
        </label>
        <label>نوع عملیات
          <input type="text" [value]="action()" (input)="action.set($any($event.target).value)" maxlength="120" placeholder="مثلاً COURSE_STATUS_CHANGED">
        </label>
        <label>نوع موجودیت
          <input type="text" [value]="entityType()" (input)="entityType.set($any($event.target).value)" maxlength="80" placeholder="مثلاً COURSE">
        </label>
        <label>شناسه موجودیت
          <input type="text" [value]="entityId()" (input)="entityId.set($any($event.target).value)" maxlength="120">
        </label>
        <label>شناسه درخواست\n          <input type="text" [value]="requestId()" (input)="requestId.set($any($event.target).value)" maxlength="100">\n        </label>\n        <label>نتیجه عملیات
          <select [value]="outcome()" (change)="outcome.set($any($event.target).value)">
            <option value="">همه</option>
            <option value="SUCCESS">موفق</option>
            <option value="FAILURE">ناموفق</option>
          </select>
        </label>
        <label>از تاریخ
          <input type="datetime-local" [value]="from()" (input)="from.set($any($event.target).value)">
        </label>
        <label>تا تاریخ
          <input type="datetime-local" [value]="to()" (input)="to.set($any($event.target).value)">
        </label>
        <div class="filter-actions">
          <button type="submit" [disabled]="loading()">اعمال فیلتر</button>
          <button type="button" class="secondary" (click)="clearFilters()" [disabled]="loading()">پاک‌کردن</button>
        </div>
      </form>

      @if (error()) {
        <p class="message error" role="alert">{{error()}}</p>
      }
      @if (loading()) {
        <p class="message" role="status">در حال دریافت رویدادها…</p>
      }

      <div class="table-wrap">
        <table>
          <thead>
            <tr>
              <th>زمان</th><th>اجراکننده</th><th>عملیات</th><th>موجودیت</th><th>نتیجه</th><th>شناسه درخواست</th><th>جزئیات</th>
            </tr>
          </thead>
          <tbody>
            @for (event of events(); track event.id) {
              <tr>
                <td>{{formatDate(event.occurredAt)}}</td>
                <td class="mono">{{event.actorSubject || '—'}}</td>
                <td class="mono">{{event.action}}</td>
                <td><span class="mono">{{event.entityType}}</span><small class="entity-id">{{event.entityId}}</small></td>
                <td><span class="outcome" [class.failed]="event.outcome === 'FAILURE'">{{event.outcome === 'SUCCESS' ? 'موفق' : 'ناموفق'}}</span></td>
                <td class="mono">{{event.requestId || '—'}}</td>
                <td class="details">{{event.details || '—'}}</td>
              </tr>
            }
          </tbody>
        </table>
        @if (!loading() && events().length === 0) {
          <p class="empty">رویدادی با این فیلترها پیدا نشد.</p>
        }
      </div>

      <footer class="pagination">
        <span>تعداد کل: {{totalElements()}}</span>
        <div>
          <button type="button" class="secondary" (click)="changePage(-1)" [disabled]="page() <= 0 || loading()">قبلی</button>
          <span>صفحه {{page() + 1}} از {{totalPages()}}</span>
          <button type="button" class="secondary" (click)="changePage(1)" [disabled]="page() + 1 >= totalPages() || loading()">بعدی</button>
        </div>
      </footer>
    </section>
  `,
  styles: [`
    :host{display:block}
    .audit-page{display:grid;gap:18px;color:var(--text,#172b45)}
    .page-heading{display:flex;align-items:center;justify-content:space-between;gap:16px}
    h1{margin:0 0 6px;font-size:1.45rem}.page-heading p{margin:0;color:var(--muted,#65758b)}
    .filters{display:grid;grid-template-columns:repeat(auto-fit,minmax(190px,1fr));gap:12px;padding:16px;border:1px solid var(--border,#dbe3ed);border-radius:14px;background:var(--surface,#fff)}
    label{display:grid;gap:6px;font-size:.88rem;font-weight:600}
    input,select{width:100%;min-height:40px;padding:8px 10px;border:1px solid var(--border,#dbe3ed);border-radius:8px;background:var(--surface,#fff);color:inherit;font:inherit}
    button{min-height:40px;padding:8px 14px;border:0;border-radius:8px;background:var(--primary,#245fae);color:white;font:inherit;font-weight:600;cursor:pointer}
    button.secondary{background:var(--surface-muted,#edf2f8);color:inherit;border:1px solid var(--border,#dbe3ed)}
    button.refresh{white-space:nowrap}button:disabled{opacity:.5;cursor:not-allowed}
    .filter-actions{display:flex;align-items:end;gap:8px}
    .table-wrap{overflow:auto;border:1px solid var(--border,#dbe3ed);border-radius:12px;background:var(--surface,#fff)}
    table{width:100%;border-collapse:collapse;min-width:1050px;text-align:right}
    th,td{padding:11px 12px;border-bottom:1px solid var(--border,#e5ebf2);vertical-align:top}
    th{background:var(--surface-muted,#f4f7fb);font-size:.84rem;white-space:nowrap}
    td{font-size:.86rem}tbody tr:last-child td{border-bottom:0}
    .mono{font-family:ui-monospace,SFMono-Regular,Consolas,monospace;font-size:.8rem;direction:ltr;text-align:left;overflow-wrap:anywhere}
    .entity-id{display:block;margin-top:4px;color:var(--muted,#65758b);direction:ltr;text-align:left;overflow-wrap:anywhere}
    .details{max-width:260px;overflow-wrap:anywhere;white-space:pre-wrap}
    .outcome{display:inline-block;padding:3px 8px;border-radius:20px;background:#e8f5ed;color:#176b3a;font-size:.78rem}
    .outcome.failed{background:#fff0ed;color:#a33324}
    .message,.empty{padding:12px 14px;border-radius:9px;background:var(--surface-muted,#f4f7fb);color:var(--muted,#65758b)}
    .message.error{background:#fff0ed;color:#a33324}
    .pagination{display:flex;align-items:center;justify-content:space-between;gap:12px;flex-wrap:wrap}
    .pagination>div{display:flex;align-items:center;gap:12px}
    @media(max-width:640px){.page-heading{align-items:flex-start;flex-direction:column}.filter-actions{grid-column:1/-1}}
  `]
})
export class AdminAuditEventsComponent {
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);

  readonly actorSubject = signal('');
  readonly action = signal('');
  readonly entityType = signal('');
  readonly entityId = signal('');
  readonly outcome = signal('');
  readonly requestId = signal('');
  readonly from = signal('');
  readonly to = signal('');
  readonly events = signal<AuditEvent[]>([]);
  readonly page = signal(0);
  readonly totalElements = signal(0);
  readonly totalPages = signal(1);
  readonly loading = signal(false);
  readonly error = signal('');

  constructor() {
    this.load();
  }

  applyFilters(): void {
    this.page.set(0);
    this.load();
  }

  clearFilters(): void {
    this.actorSubject.set('');
    this.action.set('');
    this.entityType.set('');
    this.entityId.set('');
    this.outcome.set('');
    this.requestId.set('');
    this.from.set('');
    this.to.set('');
    this.page.set(0);
    this.load();
  }

  changePage(delta: number): void {
    const next = this.page() + delta;
    if (next < 0 || next >= this.totalPages()) return;
    this.page.set(next);
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    let params = new HttpParams().set('page', this.page()).set('size', 20)
      .set('sort', 'occurredAt').set('direction', 'DESC');
    const filters: [string, string][] = [
      ['actorSubject', this.actorSubject()], ['action', this.action()],
      ['entityType', this.entityType()], ['entityId', this.entityId()], ['requestId', this.requestId()], ['outcome', this.outcome()]
    ];
    for (const [key, value] of filters) {
      if (value.trim()) params = params.set(key, value.trim());
    }
    try {
      if (this.from()) params = params.set('from', new Date(this.from()).toISOString());
      if (this.to()) params = params.set('to', new Date(this.to()).toISOString());
    } catch {
      this.loading.set(false);
      this.error.set('بازه زمانی واردشده معتبر نیست.');
      return;
    }
    this.http.get<AuditPage>('/api/v1/admin/audit-events', { params })
      .pipe(takeUntilDestroyed(this.destroyRef), catchError(error => {
        this.error.set(error?.status === 401 || error?.status === 403
          ? 'برای مشاهده گزارش رویدادها باید با نقش مدیر وارد شوید.'
          : error?.error?.detail ?? error?.error?.message ?? 'دریافت گزارش رویدادها ناموفق بود.');
        return of(null);
      }))
      .subscribe(result => {
        this.loading.set(false);
        if (!result) return;
        this.events.set(result.content ?? []);
        this.totalElements.set(result.totalElements ?? 0);
        this.totalPages.set(Math.max(1, result.totalPages ?? 1));
      });
  }

  formatDate(value: string): string {
    return new Intl.DateTimeFormat('fa-IR', {
      dateStyle: 'medium', timeStyle: 'short'
    }).format(new Date(value));
  }
}
