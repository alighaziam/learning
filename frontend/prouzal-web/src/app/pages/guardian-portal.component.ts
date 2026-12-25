import { DatePipe } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

interface GuardianChild { linkId: string; learnerSubject: string; linkedAt: string; guardianConsentAt: string; learnerConsentAt: string; }
interface ProgressItem { courseId: string; courseTitle: string; enrollmentStatus: string; totalLessons: number; completedLessons: number; completionPercentage: number | null; lastActivity: string | null; }
interface AttendanceItem { date: string; courseId: string; courseTitle: string; classroomTitle: string; status: string; }
interface CertificateItem { courseTitle: string; serialNumber: string; issuedAt: string; }
interface GradeItem { courseId: string; courseTitle: string; assessmentCount: number; earnedPoints: number; totalPoints: number; percentage: number | null; }
interface Overview {
  totalCourses: number; completedCourses: number; activeCourses: number;
  attendanceTotal: number; presentCount: number; absentCount: number; lateCount: number; excusedCount: number;
  certificateCount: number; progress: ProgressItem[]; recentAttendance: AttendanceItem[];
  certificates: CertificateItem[]; grades: GradeItem[];
}

@Component({
  selector: 'pz-guardian-portal',
  standalone: true,
  imports: [DatePipe],
  template: `
    <section class="panel" dir="rtl">
      <header class="page-head">
        <div><h1>👨‍👩‍👧 پنل والدین</h1><p>گزارش فقط‌خواندنی وضعیت آموزشی هنرجویانی که ارتباط آن‌ها تأیید شده است.</p></div>
        <a class="btn btn-quiet" href="/family-links">مدیریت ارتباط‌ها</a>
      </header>
      @if(error()){<p class="error" role="alert">{{error()}}</p>}
      @if(children().length){
        <label class="child-select">انتخاب هنرجو
          <select [value]="selectedSubject()" (change)="selectChild($any($event.target).value)">
            @for(child of children();track child.linkId){<option [value]="child.learnerSubject">{{child.learnerSubject}}</option>}
          </select>
        </label>
      }
      @if(loading()){<p role="status">در حال دریافت اطلاعات آموزشی...</p>}
      @if(overview();as data){
        <div class="metrics">
          <article><span>دوره‌های ثبت‌نام‌شده</span><strong>{{data.totalCourses}}</strong></article>
          <article><span>دوره‌های تکمیل‌شده</span><strong>{{data.completedCourses}}</strong></article>
          <article><span>دوره‌های فعال</span><strong>{{data.activeCourses}}</strong></article>
          <article><span>گواهی‌های صادرشده</span><strong>{{data.certificateCount}}</strong></article>
        </div>
        <section class="subpanel">
          <h2>پیشرفت دوره‌ها</h2>
          @for(item of data.progress;track item.courseId){
            <article class="progress-row">
              <div class="progress-head"><strong>{{item.courseTitle}}</strong><span>{{item.completionPercentage === null ? 'بدون محتوای منتشرشده' : item.completionPercentage + '٪'}}</span></div>
              <div class="track"><span [style.width.%]="item.completionPercentage ?? 0"></span></div>
              <small>{{item.completedLessons}} از {{item.totalLessons}} درس · {{courseStatus(item.enrollmentStatus)}}</small>
            </article>
          } @empty {<p class="empty">هنوز دوره‌ای برای این هنرجو ثبت نشده است.</p>}
        </section>
        <section class="subpanel">
          <h2>خلاصه حضور و غیاب</h2>
          <div class="attendance-metrics">
            <span>کل: <b>{{data.attendanceTotal}}</b></span><span>حاضر: <b>{{data.presentCount}}</b></span>
            <span>غایب: <b>{{data.absentCount}}</b></span><span>تأخیر: <b>{{data.lateCount}}</b></span>
            <span>موجه: <b>{{data.excusedCount}}</b></span>
          </div>
          @for(item of data.recentAttendance;track item.date + item.courseId + item.status){
            <article class="simple-row"><div><strong>{{item.courseTitle}}</strong><small>{{item.classroomTitle}} · {{item.date | date:'yyyy/MM/dd'}}</small></div><span class="status">{{attendanceStatus(item.status)}}</span></article>
          } @empty {<p class="empty">رکورد حضور و غیابی ثبت نشده است.</p>}
        </section>
        <section class="subpanel">
          <h2>کارنامه آزمون‌ها</h2>
          @for(item of data.grades;track item.courseId){
            <article class="simple-row"><div><strong>{{item.courseTitle}}</strong><small>{{item.assessmentCount}} آزمون · {{item.earnedPoints}} از {{item.totalPoints}} امتیاز</small></div><b>{{item.percentage === null ? '—' : item.percentage + '٪'}}</b></article>
          } @empty {<p class="empty">نمره نهایی آزمونی ثبت نشده است.</p>}
        </section>
        <section class="subpanel">
          <h2>گواهی‌های پایان دوره</h2>
          @for(item of data.certificates;track item.serialNumber){
            <article class="simple-row"><div><strong>{{item.courseTitle}}</strong><small>شماره گواهی: {{item.serialNumber}}</small></div><small>{{item.issuedAt | date:'yyyy/MM/dd'}}</small></article>
          } @empty {<p class="empty">گواهی‌ای برای این هنرجو صادر نشده است.</p>}
        </section>
      } @else if(!loading() && !children().length){
        <p class="empty">هنرجوی دارای ارتباط فعال پیدا نشد. ابتدا درخواست ارتباط را در بخش مدیریت ارتباط‌ها تأیید کنید.</p>
      }
      <footer><button class="btn btn-quiet" [disabled]="loading()" (click)="refresh()">بروزرسانی اطلاعات</button></footer>
    </section>
  `,
  styles: [`
    .page-head{display:flex;justify-content:space-between;align-items:center;gap:1rem;flex-wrap:wrap}
    .page-head h1{margin-bottom:.3rem}.page-head p{color:#64748b}
    .child-select{display:grid;gap:.4rem;max-width:520px;margin:1.2rem 0;font-weight:600}
    select{padding:.75rem;border:1px solid #cbd5e1;border-radius:10px;background:transparent;color:inherit}
    .metrics{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:.75rem;margin:1rem 0}
    .metrics article{padding:1rem;border:1px solid #dce5eb;border-radius:12px;display:grid;gap:.5rem}
    .metrics span,.simple-row small,.progress-row small{color:#64748b;font-size:.88rem}.metrics strong{font-size:1.6rem}
    .subpanel{border:1px solid #dce5eb;border-radius:14px;padding:1rem;margin:1rem 0}
    .subpanel h2{font-size:1.05rem;margin:0 0 .8rem}
    .progress-row{padding:.85rem 0;border-top:1px solid #e5edf2;display:grid;gap:.45rem}
    .progress-head{display:flex;justify-content:space-between;gap:1rem}.track{height:8px;background:#e8eef3;border-radius:99px;overflow:hidden}.track span{display:block;height:100%;background:#36866c;border-radius:99px}
    .attendance-metrics{display:flex;gap:.8rem;flex-wrap:wrap;padding:.4rem 0 .9rem}.attendance-metrics span{padding:.5rem .7rem;border-radius:9px;background:#f1f5f9}
    .simple-row{display:flex;justify-content:space-between;align-items:center;gap:1rem;padding:.8rem 0;border-top:1px solid #e5edf2}
    .simple-row>div{display:grid;gap:.3rem}.status{font-size:.85rem;padding:.3rem .6rem;border-radius:20px;background:#eef2f6}
    .empty{color:#64748b;padding:.6rem 0}.error{color:#b42318}footer{display:flex;margin-top:1rem}
    @media(max-width:700px){.metrics{grid-template-columns:repeat(2,minmax(0,1fr))}.simple-row{align-items:flex-start}}
  `]
})
export class GuardianPortalComponent {
  private readonly http = inject(HttpClient);
  readonly children = signal<GuardianChild[]>([]);
  readonly selectedSubject = signal('');
  readonly overview = signal<Overview | null>(null);
  readonly loading = signal(false);
  readonly error = signal('');

  constructor() { void this.refresh(); }

  async refresh(): Promise<void> {
    this.loading.set(true); this.error.set('');
    try {
      const children = await firstValueFrom(this.http.get<GuardianChild[]>('/api/v1/guardian/children'));
      this.children.set(children);
      const selected = children.some(child => child.learnerSubject === this.selectedSubject())
        ? this.selectedSubject() : (children[0]?.learnerSubject ?? '');
      this.selectedSubject.set(selected);
      if (selected) await this.fetchOverview(selected);
      else this.overview.set(null);
    } catch { this.children.set([]); this.overview.set(null); this.error.set('دریافت فهرست هنرجویان ناموفق بود.'); }
    finally { this.loading.set(false); }
  }

  async selectChild(subject: string): Promise<void> {
    this.selectedSubject.set(subject);
    this.loading.set(true); this.error.set('');
    try { await this.fetchOverview(subject); }
    catch { this.overview.set(null); this.error.set('دریافت گزارش آموزشی این هنرجو ناموفق بود.'); }
    finally { this.loading.set(false); }
  }

  courseStatus(status: string): string {
    return ({ACTIVE:'در حال یادگیری', COMPLETED:'تکمیل‌شده', PENDING:'در انتظار شروع'} as Record<string,string>)[status] ?? status;
  }

  attendanceStatus(status: string): string {
    return ({PRESENT:'حاضر', ABSENT:'غایب', LATE:'با تأخیر', EXCUSED:'غیبت موجه'} as Record<string,string>)[status] ?? status;
  }

  private async fetchOverview(subject: string): Promise<void> {
    const result = await firstValueFrom(this.http.get<Overview>(
      '/api/v1/guardian/children/' + encodeURIComponent(subject) + '/overview'));
    this.overview.set(result);
  }
}
