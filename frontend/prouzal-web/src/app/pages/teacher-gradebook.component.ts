import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { firstValueFrom } from 'rxjs';

interface Classroom { id:string; title:string; gradeCode:string; learnerCount:number; }
interface GradeRow { learnerSubject:string; learnerName:string; email:string|null; submissionCount:number; gradedCount:number; earnedScore:number; maxScore:number; percentage:number|null; assessmentCount:number; assessmentEarnedPoints:number; assessmentTotalPoints:number; assessmentPercentage:number|null; }
interface GradePage { items:GradeRow[]; page:number; size:number; totalElements:number; }
interface MathGameProgressRow { learnerSubject:string; learnerName:string; email:string|null; sessionCount:number; averageScore:number; bestScore:number; totalDurationSeconds:number; lastPlayedAt:string|null; }
interface MathGameProgressPage { items:MathGameProgressRow[]; page:number; size:number; totalElements:number; }

@Component({
  selector:'pz-teacher-gradebook',standalone:true, imports:[DatePipe],
  template:`
    <div class="page-heading"><div><h1>دفتر نمرات کلاس</h1><p>خلاصه عملکرد دانش‌آموزان بر اساس ارزیابی تکالیف ثبت‌شده</p></div><button class="btn btn-quiet" [disabled]="loading()" (click)="load()">بروزرسانی</button></div>
    @if(error()){<p class="notice error" role="alert">{{error()}}</p>}
    <section class="panel filters">
      <label>کلاس
        <select [value]="classId()" (change)="selectClass($any($event.target).value)" [disabled]="loading()">
          <option value="">انتخاب کلاس</option>
          @for(room of classrooms();track room.id){<option [value]="room.id">{{room.title}} · {{room.gradeCode}}</option>}
        </select>
      </label>
      <label>جست‌وجوی شناسه دانش‌آموز
        <input type="search" [value]="query()" (input)="query.set($any($event.target).value)" (keydown.enter)="load(0)" placeholder="بخشی از شناسه را وارد کنید">
      </label>
      <button class="btn btn-primary" [disabled]="loading() || !classId()" (click)="load(0)">جست‌وجو</button>
    </section>
    @if(classId()){
      <section class="panel">
        <div class="summary"><span>تعداد دانش‌آموزان: <strong>{{total()}}</strong></span><span>صفحه {{page()+1}}</span></div>
        @if(loading()){<p role="status">در حال دریافت دفتر نمرات...</p>}
        <div class="table-wrap"><table>
          <thead><tr><th>دانش‌آموز</th><th>تکالیف ارسال‌شده</th><th>ارزیابی‌شده</th><th>نمره کسب‌شده</th><th>حداکثر نمره</th><th>درصد تکالیف</th><th>آزمون‌های انجام‌شده</th><th>نمره آزمون‌ها</th><th>درصد آزمون‌ها</th></tr></thead>
          <tbody>
            @for(row of rows();track row.learnerSubject){
              <tr><td><strong>{{row.learnerName}}</strong><small dir="ltr">{{row.email || row.learnerSubject}}</small></td><td>{{row.submissionCount}}</td><td>{{row.gradedCount}}</td><td>{{row.earnedScore}}</td><td>{{row.maxScore}}</td><td>{{row.percentage===null?'—':row.percentage+'٪'}}</td><td>{{row.assessmentCount}}</td><td>{{row.assessmentEarnedPoints}} / {{row.assessmentTotalPoints}}</td><td>{{row.assessmentPercentage===null?'—':row.assessmentPercentage+'٪'}}</td></tr>
            } @empty { @if(!loading()){<tr><td colspan="10" class="empty">دانش‌آموزی برای نمایش وجود ندارد.</td></tr>} }
          </tbody>
        </table></div>
        <div class="pagination"><button class="btn btn-quiet" [disabled]="loading() || page()===0" (click)="load(page()-1)">صفحه قبل</button><span>نمایش {{rows().length}} از {{total()}}</span><button class="btn btn-quiet" [disabled]="loading() || (page()+1)*size()>=total()" (click)="load(page()+1)">صفحه بعد</button></div>
        <p class="hint">درصد تکالیف جداگانه محاسبه می‌شود. برای هر آزمون، بهترین تلاش ارسال‌شده دانش‌آموز لحاظ شده و درصد آزمون‌ها بر اساس مجموع امتیازها محاسبه می‌شود.</p>
      </section>
      <section class="panel">
        <div class="summary"><div><h2>پیشرفت بازی ریاضی</h2><p class="hint">عملکرد بازی‌های تمرینی دانش‌آموزان این کلاس</p></div><span>دانش‌آموزان: <strong>{{gameTotal()}}</strong></span></div>
        <div class="table-wrap"><table><thead><tr><th>دانش‌آموز</th><th>تعداد بازی</th><th>میانگین امتیاز از ۱۰</th><th>بهترین امتیاز</th><th>زمان تمرین</th><th>آخرین فعالیت</th></tr></thead>
          <tbody>@for(row of gameRows();track row.learnerSubject){<tr><td><strong>{{row.learnerName}}</strong><small dir="ltr">{{row.email || row.learnerSubject}}</small></td><td>{{row.sessionCount}}</td><td>{{row.averageScore}}</td><td>{{row.bestScore}} / ۱۰</td><td>{{formatDuration(row.totalDurationSeconds)}}</td><td>{{row.lastPlayedAt ? (row.lastPlayedAt | date:'yyyy/MM/dd HH:mm') : 'بدون فعالیت'}}</td></tr>} @empty {<tr><td colspan="6" class="empty">اطلاعاتی برای نمایش وجود ندارد.</td></tr>}</tbody></table></div>
      </section>
    } @else {<section class="panel empty">برای مشاهده دفتر نمرات، کلاس را انتخاب کنید.</section>}
  `,
  styles:[`
    .panel{margin-bottom:1rem}.filters{display:grid;grid-template-columns:2fr 2fr auto;gap:1rem;align-items:end}.filters label{display:grid;gap:.45rem}.filters input,.filters select{width:100%;padding:.65rem;border:1px solid var(--border,#cbd5e1);border-radius:8px;background:var(--surface,#fff);color:inherit}
    .summary,.pagination{display:flex;justify-content:space-between;align-items:center;gap:1rem;flex-wrap:wrap;margin-bottom:1rem}.table-wrap{overflow-x:auto}table{width:100%;border-collapse:collapse;min-width:650px}th,td{text-align:right;padding:.8rem;border-bottom:1px solid var(--border,#e2e8f0)}th{background:var(--surface-muted,#f8fafc);white-space:nowrap}td:first-child{overflow-wrap:anywhere}.empty{text-align:center;padding:1.5rem;color:var(--muted,#64748b)}.pagination{margin-top:1rem}.hint{color:var(--muted,#64748b);font-size:.9rem}.notice{padding:.8rem 1rem;border-radius:10px}.error{background:#fee2e2;color:#991b1b}
    @media(max-width:700px){.filters{grid-template-columns:1fr}}
  `]
})
export class TeacherGradebookComponent {
  private readonly http=inject(HttpClient);
  readonly classrooms=signal<Classroom[]>([]);
  readonly rows=signal<GradeRow[]>([]);
  readonly gameRows=signal<MathGameProgressRow[]>([]);
  readonly gameTotal=signal(0);
  readonly classId=signal('');
  readonly query=signal('');
  readonly page=signal(0);
  readonly size=signal(20);
  readonly total=signal(0);
  readonly loading=signal(false);
  readonly error=signal('');

  constructor(){void this.loadClasses();}
  async loadClasses():Promise<void>{
    this.loading.set(true);this.error.set('');
    try{this.classrooms.set(await firstValueFrom(this.http.get<Classroom[]>('/api/v1/teacher/classes')));}
    catch{this.error.set('دریافت کلاس‌های شما ناموفق بود.');}
    finally{this.loading.set(false);}
  }
  async selectClass(id:string):Promise<void>{this.classId.set(id);this.rows.set([]);this.gameRows.set([]);this.gameTotal.set(0);this.page.set(0);this.total.set(0);if(id)await this.load(0);}
  formatDuration(seconds:number):string{const minutes=Math.floor(seconds/60);const remaining=seconds%60;return minutes?minutes+' دقیقه '+remaining+' ثانیه':remaining+' ثانیه';}
  async load(page=this.page()):Promise<void>{
    const id=this.classId();if(!id)return;
    this.loading.set(true);this.error.set('');
    try{
      const params={page,size:this.size(),...(this.query().trim()?{q:this.query().trim()}:{})};
      const [result,games]=await Promise.all([
        firstValueFrom(this.http.get<GradePage>('/api/v1/teacher/classes/'+encodeURIComponent(id)+'/gradebook',{params})),
        firstValueFrom(this.http.get<MathGameProgressPage>('/api/v1/teacher/classes/'+encodeURIComponent(id)+'/math-game-progress',{params}))
      ]);
      this.rows.set(result.items);this.page.set(result.page);this.total.set(result.totalElements);
      this.gameRows.set(games.items);this.gameTotal.set(games.totalElements);
    }catch{this.error.set('دریافت دفتر نمرات ناموفق بود. دسترسی معلم به کلاس را بررسی کنید.');}
    finally{this.loading.set(false);}
  }
}
