import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { AuthService } from '../core/auth.service';
import { firstValueFrom } from 'rxjs';

interface CalendarEvent {
  id: string; type: 'CLASS' | 'ONLINE_CLASS'; title: string; startsAt: string; endsAt: string;
  classroomTitle: string; gradeCode: string; academicYearTitle: string; courseId: string;
  roomLabel: string | null; status: string;
}

@Component({
  selector: 'pz-educational-calendar',
  standalone: true,
  imports: [DatePipe],
  template: `
    <section class="panel" dir="rtl">
      <header class="calendar-header">
        <div><h1>🗓 تقویم آموزشی</h1><p>برنامه هفتگی کلاس‌ها و جلسات آنلاین در یک نمای زمانی.</p></div>
        <div class="actions">
          <button class="btn btn-quiet" [disabled]="loading()" (click)="moveRange(-7)">هفته قبل</button>
          <button class="btn btn-quiet" [disabled]="loading()" (click)="moveRange(7)">هفته بعد</button>
          <button class="btn btn-primary" [disabled]="loading()" (click)="load()">امروز</button>
        </div>
      </header>
      <p class="range">{{rangeLabel()}}</p>
      @if(error()){<p role="alert">{{error()}}</p>}
      @if(loading()){<p role="status">در حال دریافت برنامه...</p>}
      @for(event of events();track event.id){
        <article class="event">
          <div class="date"><strong>{{event.startsAt | date:'EEE'}}</strong><span>{{event.startsAt | date:'yyyy/MM/dd'}}</span></div>
          <div class="details">
            <div class="event-title">{{event.title}}</div>
            <div class="meta">{{event.classroomTitle}} · {{event.gradeCode}} · {{event.academicYearTitle}}</div>
            <div class="time">{{event.startsAt | date:'HH:mm'}} تا {{event.endsAt | date:'HH:mm'}}</div>
            @if(event.roomLabel){<small>محل برگزاری: {{event.roomLabel}}</small>}
            @if(event.type === 'ONLINE_CLASS'){<small>وضعیت جلسه آنلاین: {{event.status === 'SCHEDULED' ? 'برنامه‌ریزی‌شده' : event.status === 'LIVE' ? 'در حال برگزاری' : 'پایان‌یافته'}}</small>}
          </div>
          <span class="kind" [class.online]="event.type === 'ONLINE_CLASS'">{{event.type === 'ONLINE_CLASS' ? 'آنلاین' : 'کلاس'}}</span>
        </article>
      } @empty { @if(!loading()){<p class="empty">در این بازه برنامه‌ای ثبت نشده است.</p>} }
    </section>
  `,
  styles: [`
    .calendar-header{display:flex;justify-content:space-between;align-items:center;gap:1rem;flex-wrap:wrap}
    .calendar-header h1{margin-bottom:.25rem}.actions{display:flex;gap:.5rem;flex-wrap:wrap}
    .range{color:#64748b;font-weight:600;margin:1.2rem 0}
    .event{display:grid;grid-template-columns:100px 1fr auto;gap:1rem;align-items:center;padding:1rem;margin:.75rem 0;border:1px solid #d8e5ed;border-radius:14px}
    .date{display:grid;gap:.3rem;text-align:center;padding:.7rem;border-radius:10px;background:#eef5f9}.date strong{color:#24536d}
    .details{display:grid;gap:.35rem}.event-title{font-weight:700}.meta,.details small{color:#64748b;font-size:.9rem}.time{font-variant-numeric:tabular-nums}
    .kind{border-radius:20px;padding:.35rem .7rem;background:#edf2f7;font-size:.8rem}.kind.online{background:#e5f3ff;color:#185b8e}
    .empty{text-align:center;padding:2rem;color:#64748b}
    @media(max-width:600px){.event{grid-template-columns:70px 1fr}.kind{grid-column:2;justify-self:start}}
  `]
})
export class EducationalCalendarComponent {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  readonly events = signal<CalendarEvent[]>([]);
  readonly loading = signal(false);
  readonly error = signal('');
  readonly offset = signal(0);

  constructor() { void this.load(); }

  rangeLabel(): string {
    const start = this.startDate();
    const end = this.endDate();
    return start.toLocaleDateString('fa-IR') + ' تا ' + end.toLocaleDateString('fa-IR');
  }

  moveRange(days: number): void {
    this.offset.update(value => value + days);
    void this.load();
  }

  async load(): Promise<void> {
    this.loading.set(true); this.error.set('');
    const from = this.startDate();
    const to = this.endDate();
    const endpoint = this.auth.hasRole('TEACHER') ? '/api/v1/teacher/calendar' : '/api/v1/me/calendar';
    try {
      const events = await firstValueFrom(this.http.get<CalendarEvent[]>(endpoint, {
        params: {from: this.isoDate(from), to: this.isoDate(to)}
      }));
      this.events.set(events);
    } catch { this.error.set('دریافت تقویم آموزشی ناموفق بود.'); }
    finally { this.loading.set(false); }
  }

  private startDate(): Date {
    const date = new Date();
    date.setHours(0, 0, 0, 0);
    date.setDate(date.getDate() + this.offset());
    return date;
  }

  private endDate(): Date {
    const date = this.startDate();
    date.setDate(date.getDate() + 13);
    return date;
  }

  private isoDate(date: Date): string {
    const year = date.getFullYear();
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    return year + '-' + month + '-' + day;
  }
}
