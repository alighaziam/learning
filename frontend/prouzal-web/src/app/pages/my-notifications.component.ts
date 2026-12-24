import { CommonModule } from '@angular/common';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';

interface NotificationItem {
  id: string;
  channel: string;
  templateKey: string;
  payload: string;
  status: 'PENDING' | 'SENDING' | 'SENT' | 'FAILED' | 'READ';
  createdAt: string;
  sentAt?: string;
  readAt?: string;
}
interface NotificationPage {
  items: NotificationItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  unreadCount: number;
}

@Component({
  selector: 'pz-my-notifications',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="page-heading">
      <div><div class="eyebrow">فضای کاربری / پیام‌ها</div><h1>اعلان‌های من</h1><p>پیام‌های مربوط به کلاس‌ها، تکالیف و فعالیت‌های آموزشی شما</p></div>
      <div class="heading-actions"><span class="count">{{unreadCount()}} خوانده‌نشده</span><button class="btn btn-quiet" [disabled]="busy() || unreadCount()===0" (click)="markAllRead()">خواندن همه</button></div>
    </div>
    <section class="panel inbox">
      <div class="toolbar">
        <div class="tabs" role="group" aria-label="فیلتر اعلان‌ها">
          <button [class.active]="!unreadOnly()" (click)="setFilter(false)">همه پیام‌ها</button>
          <button [class.active]="unreadOnly()" (click)="setFilter(true)">خوانده‌نشده</button>
        </div>
        <button class="btn btn-quiet" [disabled]="busy()" (click)="load()">↻ بروزرسانی</button>
      </div>
      @if(loading()){<div class="state"><span class="spinner"></span> در حال دریافت اعلان‌ها...</div>}
      @if(error()){<div class="state error" role="alert"><strong>دریافت اعلان‌ها ناموفق بود</strong><p>{{error()}}</p><button class="btn btn-quiet" (click)="load()">تلاش دوباره</button></div>}
      @if(!loading() && !error()){
        @for(item of items();track item.id){
          <article class="notification" [class.unread]="item.status==='SENT'">
            <div class="marker" aria-hidden="true">{{item.status==='SENT'?'●':'○'}}</div>
            <div class="message">
              <div class="message-head"><h2>{{title(item)}}</h2><span class="status" [class.pending]="item.status==='PENDING'||item.status==='SENDING'" [class.failed]="item.status==='FAILED'">{{statusLabel(item.status)}}</span></div>
              <p>{{body(item)}}</p>
              <small>{{formatDate(item.createdAt)}} · {{channelLabel(item.channel)}}</small>
            </div>
            @if(item.status==='SENT'){<button class="btn btn-quiet mark-read" [disabled]="busy()" (click)="markRead(item)">خواندم</button>}
          </article>
        } @empty {
          <div class="empty"><span>♧</span><strong>اعلانی وجود ندارد</strong><p>{{unreadOnly()?'پیام خوانده‌نشده‌ای ندارید.':'با ثبت فعالیت‌های آموزشی، اعلان‌های شما اینجا نمایش داده می‌شوند.'}}</p></div>
        }
        @if(totalPages()>1){<div class="pagination"><span>{{totalElements()}} پیام · صفحه {{page()+1}} از {{totalPages()}}</span><div><button [disabled]="page()===0 || busy()" (click)="changePage(page()-1)">قبلی</button><button [disabled]="page()+1>=totalPages() || busy()" (click)="changePage(page()+1)">بعدی</button></div></div>}
      }
    </section>
  `,
  styles: [`
    :host{display:block;color:var(--text,#1d2939)}.page-heading{display:flex;justify-content:space-between;align-items:flex-end;gap:16px;margin-bottom:22px}.page-heading h1{margin:6px 0;font-size:26px}.page-heading p{margin:0;color:var(--muted,#667085)}.eyebrow{font-size:12px;color:var(--muted,#667085)}.heading-actions,.toolbar,.tabs,.pagination,.pagination div,.message-head{display:flex;align-items:center;gap:10px}.heading-actions{flex-wrap:wrap}.count{font-size:13px;color:var(--muted,#667085)}.panel{background:var(--surface,#fff);border:1px solid var(--border,#e5e7eb);border-radius:16px;padding:18px}.toolbar{justify-content:space-between;border-bottom:1px solid var(--border,#e5e7eb);padding-bottom:14px}.tabs{background:var(--surface-muted,#f4f6f8);padding:4px;border-radius:10px}.tabs button,.pagination button{border:0;background:transparent;padding:8px 13px;border-radius:8px;color:inherit;cursor:pointer}.tabs button.active{background:var(--surface,#fff);box-shadow:0 1px 3px #0001}.notification{display:flex;gap:14px;padding:18px 4px;border-bottom:1px solid var(--border,#edf0f2)}.notification:last-of-type{border-bottom:0}.notification.unread{background:var(--surface-muted,#f8fafc);margin:0 -8px;padding:18px 12px;border-radius:10px}.marker{color:var(--accent,#2563eb);padding-top:4px}.message{flex:1;min-width:0}.message-head{justify-content:space-between;flex-wrap:wrap}.message h2{font-size:15px;margin:0}.message p{margin:8px 0;color:var(--muted,#667085);white-space:pre-wrap;overflow-wrap:anywhere}.message small{color:var(--muted,#98a2b3)}.status{font-size:11px;padding:4px 8px;border-radius:20px;background:#e8f5ed;color:#237a46}.status.pending{background:#fff4db;color:#966000}.status.failed{background:#fde8e8;color:#a12b2b}.btn{border:1px solid var(--border,#d0d5dd);background:transparent;color:inherit;border-radius:9px;padding:8px 12px;cursor:pointer}.btn:disabled,button:disabled{opacity:.5;cursor:not-allowed}.mark-read{align-self:center;white-space:nowrap}.state,.empty{text-align:center;padding:42px 12px;color:var(--muted,#667085)}.state.error{color:#b42318}.empty span{font-size:28px}.empty strong{display:block;margin:10px 0;color:var(--text,#1d2939)}.pagination{justify-content:space-between;border-top:1px solid var(--border,#edf0f2);padding-top:16px;color:var(--muted,#667085);font-size:13px}.pagination button{border:1px solid var(--border,#d0d5dd)}.spinner{display:inline-block;width:14px;height:14px;border:2px solid currentColor;border-left-color:transparent;border-radius:50%;animation:spin .8s linear infinite;vertical-align:middle;margin-inline-end:7px}@keyframes spin{to{transform:rotate(360deg)}}@media(max-width:600px){.page-heading{align-items:flex-start;flex-direction:column}.notification{gap:8px}.mark-read{padding:7px}.panel{padding:12px}.pagination{align-items:flex-start;flex-direction:column}}
  `]
})
export class MyNotificationsComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly items = signal<NotificationItem[]>([]);
  readonly page = signal(0);
  readonly size = 20;
  readonly totalElements = signal(0);
  readonly totalPages = signal(0);
  readonly unreadCount = signal(0);
  readonly unreadOnly = signal(false);
  readonly loading = signal(false);
  readonly busy = signal(false);
  readonly error = signal('');

  ngOnInit(): void { this.load(); }

  load(): void {
    this.loading.set(true); this.error.set('');
    let params = new HttpParams().set('page', this.page()).set('size', this.size).set('unreadOnly', this.unreadOnly());
    this.http.get<NotificationPage>('/api/v1/me/notifications', {params}).subscribe({
      next: result => { this.items.set(result.items); this.totalElements.set(result.totalElements); this.totalPages.set(result.totalPages); this.unreadCount.set(result.unreadCount); this.loading.set(false); },
      error: () => { this.error.set('امکان ارتباط با سرویس اعلان‌ها وجود ندارد.'); this.loading.set(false); }
    });
  }

  setFilter(unread: boolean): void { if (this.unreadOnly()===unread) return; this.unreadOnly.set(unread); this.page.set(0); this.load(); }
  changePage(next: number): void { this.page.set(next); this.load(); }

  markRead(item: NotificationItem): void {
    this.busy.set(true);
    this.http.patch<NotificationItem>(`/api/v1/me/notifications/${encodeURIComponent(item.id)}/read`, {}).subscribe({
      next: updated => { this.items.update(items => items.map(row => row.id===item.id ? updated : row)); this.unreadCount.update(value => Math.max(0,value-1)); this.busy.set(false); },
      error: () => { this.error.set('تغییر وضعیت پیام انجام نشد. دوباره تلاش کنید.'); this.busy.set(false); }
    });
  }

  markAllRead(): void {
    this.busy.set(true);
    this.http.patch<number>('/api/v1/me/notifications/read-all', {}).subscribe({
      next: () => { this.busy.set(false); this.load(); },
      error: () => { this.error.set('خواندن همه پیام‌ها انجام نشد.'); this.busy.set(false); }
    });
  }

  title(item: NotificationItem): string {
    const payload = this.payload(item);
    return this.text(payload['title']) || this.text(payload['subject']) || item.templateKey || 'اعلان جدید';
  }
  body(item: NotificationItem): string {
    const payload = this.payload(item);
    return this.text(payload['body']) || this.text(payload['message']) || 'برای مشاهده جزئیات بیشتر، به بخش مربوط در سامانه مراجعه کنید.';
  }
  private payload(item: NotificationItem): Record<string, unknown> {
    try { const parsed: unknown = JSON.parse(item.payload); return parsed && typeof parsed==='object' ? parsed as Record<string,unknown> : {}; } catch { return {}; }
  }
  private text(value: unknown): string { return typeof value==='string' ? value : ''; }
  statusLabel(status: string): string { return ({PENDING:'در صف ارسال',SENDING:'در حال ارسال',SENT:'خوانده‌نشده',READ:'خوانده‌شده',FAILED:'ارسال ناموفق'} as Record<string,string>)[status] ?? status; }
  channelLabel(channel: string): string { return ({IN_APP:'داخل سامانه',EMAIL:'ایمیل',SMS:'پیامک',PUSH:'اعلان همراه'} as Record<string,string>)[channel] ?? channel; }
  formatDate(value: string): string { try { return new Intl.DateTimeFormat('fa-IR',{dateStyle:'medium',timeStyle:'short'}).format(new Date(value)); } catch { return value; } }
}
