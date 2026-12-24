import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

interface ScheduleEntry {
  id:string; classroomId:string; courseId:string; teacherSubject:string;
  dayOfWeek:number; startsAt:string; endsAt:string; roomLabel:string|null;
}
@Component({
  selector:'pz-teacher-schedule',standalone:true,imports:[DatePipe],
  template:`
    <div class="page-heading"><div><h1>برنامه هفتگی من</h1><p>برنامه کلاس‌ها و ساعت تدریس شما</p></div><button class="btn btn-quiet" [disabled]="loading()" (click)="load()">بروزرسانی</button></div>
    @if(error()){<p class="notice error" role="alert">{{error()}}</p>}
    @if(loading()){<p role="status">در حال دریافت برنامه...</p>}
    <section class="panel">
      <div class="week-grid">
        @for(day of days;track day.id){
          <section class="day-column"><h2>{{day.title}}</h2>
            @for(item of forDay(day.id);track item.id){
              <article class="lesson-card">
                <strong>{{item.startsAt}} تا {{item.endsAt}}</strong>
                <span>کلاس: {{item.classroomId}}</span>
                <span>شناسه درس: {{item.courseId}}</span>
                @if(item.roomLabel){<span>محل برگزاری: {{item.roomLabel}}</span>}
              </article>
            } @empty {<p class="empty">کلاسی ثبت نشده</p>}
          </section>
        }
      </div>
    </section>
    <p class="hint">زمان‌ها بر اساس منطقه زمانی سامانه نمایش داده می‌شوند. برای تغییر برنامه با مدیر مدرسه هماهنگ کنید.</p>
  `,
  styles:[`
    .week-grid{display:grid;grid-template-columns:repeat(7,minmax(145px,1fr));gap:.75rem;overflow-x:auto;padding-bottom:.5rem}
    .day-column{min-width:145px;border:1px solid var(--border,#dbe4ec);border-radius:12px;padding:.7rem;background:var(--surface-muted,#f8fafc);min-height:220px}
    .day-column h2{font-size:1rem;margin:0 0 .75rem}.lesson-card{display:grid;gap:.45rem;padding:.8rem;margin:.5rem 0;background:var(--surface,#fff);border:1px solid var(--border,#dbe4ec);border-right:3px solid var(--primary,#2563eb);border-radius:9px;font-size:.88rem;overflow-wrap:anywhere}
    .lesson-card span,.empty,.hint{color:var(--muted,#64748b)}.empty{text-align:center;padding:1rem 0}.notice{padding:.8rem 1rem;border-radius:10px}.error{background:#fee2e2;color:#991b1b}
    @media(max-width:1100px){.week-grid{grid-template-columns:repeat(7,155px)}}
  `]
})
export class TeacherScheduleComponent {
  private readonly http=inject(HttpClient);
  readonly entries=signal<ScheduleEntry[]>([]);
  readonly loading=signal(false);
  readonly error=signal('');
  readonly days=[{id:6,title:'شنبه'},{id:7,title:'یکشنبه'},{id:1,title:'دوشنبه'},{id:2,title:'سه‌شنبه'},{id:3,title:'چهارشنبه'},{id:4,title:'پنجشنبه'},{id:5,title:'جمعه'}];
  constructor(){void this.load();}
  async load():Promise<void>{
    this.loading.set(true);this.error.set('');
    try{this.entries.set(await firstValueFrom(this.http.get<ScheduleEntry[]>('/api/v1/teacher/schedule')));}
    catch{this.error.set('دریافت برنامه هفتگی ناموفق بود. دسترسی نقش معلم را بررسی کنید.');}
    finally{this.loading.set(false);}
  }
  forDay(day:number):ScheduleEntry[]{return this.entries().filter(x=>x.dayOfWeek===day).sort((a,b)=>a.startsAt.localeCompare(b.startsAt));}
}
