import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

interface Page<T> { content: T[]; totalPages: number; }
interface Enrollment { id: string; courseId: string; status: string; offeringId?: string | null; }
interface Offering { offeringId: string; classroomTitle: string; gradeCode: string; academicYearTitle: string; startedAt: string; }
interface Assessment { id: string; title: string; description: string; passingScorePercent: number; maxAttempts: number; }
interface Option { id: string; text: string; }
interface Question { id: string; prompt: string; type: string; points: number; options: Option[]; }
interface Attempt { id: string; assessmentId: string; status: string; earnedPoints: number; totalPoints: number; scorePercent: number; passed: boolean | null; }

@Component({
  selector: 'pz-my-assessments', standalone: true,
  template: `
    <section class="panel" dir="rtl">
      <h1>📝 آزمون‌های من</h1><p>دوره خود را انتخاب کن و پس از پاسخ دادن، نتیجه را ببین.</p>
      @if(error()){<p role="alert">{{error()}}</p>}
      @if(loading()){<p role="status">در حال دریافت اطلاعات...</p>}
      @if(!attempt() || attempt()?.status === 'SUBMITTED') {
        <h2>دوره‌ها</h2><div class="choices">@for(item of enrollments();track item.id){<button class="btn btn-quiet" [disabled]="loading()" (click)="openCourse(item.courseId)">دوره {{item.courseId}}</button>}@empty{ @if(!loading()){<p>دوره ثبت‌نام‌شده‌ای پیدا نشد.</p>} }</div>
        @if(enrollmentPages()>1){<div class="choices"><button class="btn btn-quiet" [disabled]="loading() || enrollmentPage()===0" (click)="loadEnrollments(enrollmentPage()-1)">قبلی</button><span>صفحه {{enrollmentPage()+1}} از {{enrollmentPages()}}</span><button class="btn btn-quiet" [disabled]="loading() || enrollmentPage()+1>=enrollmentPages()" (click)="loadEnrollments(enrollmentPage()+1)">بعدی</button></div>}
        @if(courseId()){<h2>آزمون‌های دوره</h2>
          @if(offeringLookupFailed()){<p role="alert">دریافت کلاس‌های مرتبط با این دوره ممکن نشد؛ برای جلوگیری از ثبت نتیجه با انتساب اشتباه، شروع آزمون موقتاً غیرفعال است.</p>}
          @if(offerings().length>1){<label class="offering-picker">کلاسی که این آزمون را در آن می‌گذرانی
            <select [value]="selectedOfferingId()" (change)="selectedOfferingId.set($any($event.target).value)" [disabled]="loading()"><option value="">انتخاب کلاس...</option>@for(offering of offerings();track offering.offeringId){<option [value]="offering.offeringId">{{offering.classroomTitle}} · {{offering.gradeCode}} · {{offering.academicYearTitle}}</option>}</select>
          </label>}
          @if(offerings().length===1){<p class="context-note">این آزمون به کلاس «{{offerings()[0].classroomTitle}}» در سال تحصیلی {{offerings()[0].academicYearTitle}} منتسب می‌شود.</p>}
          @for(assessment of assessments();track assessment.id){<div class="item"><div><strong>{{assessment.title}}</strong><p>{{assessment.description}}</p><small>حد نصاب {{assessment.passingScorePercent}} درصد · {{assessment.maxAttempts ? 'تعداد مجاز: '+assessment.maxAttempts : 'تعداد دفعات نامحدود'}}</small></div><button class="btn btn-primary" [disabled]="loading() || offeringLookupFailed() || (offerings().length>1 && !selectedOfferingId())" (click)="start(assessment)">شروع آزمون</button></div>}@empty{@if(!loading()){<p>آزمون منتشرشده‌ای در این صفحه نیست.</p>}}
          @if(assessmentPages()>1){<div class="choices"><button class="btn btn-quiet" [disabled]="loading() || assessmentPage()===0" (click)="loadAssessments(assessmentPage()-1)">قبلی</button><span>صفحه {{assessmentPage()+1}} از {{assessmentPages()}}</span><button class="btn btn-quiet" [disabled]="loading() || assessmentPage()+1>=assessmentPages()" (click)="loadAssessments(assessmentPage()+1)">بعدی</button></div>}}
      }
      @if(attempt()?.status === 'IN_PROGRESS') {
        <h2>{{selectedTitle()}}</h2><p>پاسخ‌ها را انتخاب کن و دکمه ثبت نهایی را بزن. تا آن زمان صفحه را ترک نکن.</p>
        @for(question of questions();track question.id;let index=$index){<fieldset class="question"><legend>{{index+1}}. {{question.prompt}} ({{question.points}} امتیاز)</legend><p>{{question.type === 'MULTIPLE_CHOICE' ? 'یک یا چند گزینه انتخاب کن.' : 'یک گزینه انتخاب کن.'}}</p>@for(option of question.options;track option.id){<label class="option"><input [type]="question.type === 'MULTIPLE_CHOICE' ? 'checkbox' : 'radio'" [name]="question.id" [checked]="isSelected(question.id,option.id)" [disabled]="loading()" (change)="choose(question,option.id,$any($event.target).checked)">{{option.text}}</label>}</fieldset>}
        <button class="btn btn-primary" [disabled]="loading()" (click)="submit()">ثبت نهایی پاسخ‌ها</button>
      }
      @if(attempt()?.status === 'SUBMITTED'){<div class="result" role="status"><h2>🌟 نتیجه آزمون</h2><p>امتیاز: {{attempt()?.earnedPoints}} از {{attempt()?.totalPoints}} · {{attempt()?.scorePercent}} درصد</p><strong>{{attempt()?.passed ? 'آفرین! قبول شدی.' : 'با تمرین دوباره می‌توانی موفق شوی.'}}</strong></div>}
      <h2>نتایج قبلی</h2><button class="btn btn-quiet" [disabled]="loading()" (click)="loadAttempts()">به‌روزرسانی نتایج</button>@for(result of attempts();track result.id){<div class="item"><span>آزمون {{result.assessmentId}}</span><strong>{{result.status === 'SUBMITTED' ? result.scorePercent + ' درصد' : 'ناتمام'}}</strong></div>}@empty{@if(!loading()){<p>نتیجه‌ای ثبت نشده است.</p>}}
      @if(attemptPages()>1){<div class="choices"><button class="btn btn-quiet" [disabled]="loading() || attemptPage()===0" (click)="loadAttempts(attemptPage()-1)">قبلی</button><span>صفحه {{attemptPage()+1}} از {{attemptPages()}}</span><button class="btn btn-quiet" [disabled]="loading() || attemptPage()+1>=attemptPages()" (click)="loadAttempts(attemptPage()+1)">بعدی</button></div>}
    </section>
  `,
  styles: [`.offering-picker{display:grid;gap:.5rem;max-width:34rem;margin:1rem 0;font-weight:600}.offering-picker select{padding:.75rem;border:1px solid #cbdde6;border-radius:10px;background:white;color:inherit}.context-note{padding:.75rem 1rem;border-radius:10px;background:#eef6fa}.choices{display:flex;flex-wrap:wrap;align-items:center;gap:.7rem;margin:1rem 0}.item{display:flex;align-items:center;justify-content:space-between;gap:1rem;border:1px solid #d8e5ed;border-radius:14px;padding:1rem;margin:.8rem 0}.item p{margin:.4rem 0}.question{border:1px solid #cbdde6;border-radius:14px;margin:1rem 0;padding:1rem}.question legend{font-weight:bold}.option{display:flex;align-items:center;gap:.6rem;margin:.8rem 0}.result{background:#e2f5e9;border-radius:14px;padding:1rem;margin:1rem 0}`]
})
export class MyAssessmentsComponent {
  private readonly http = inject(HttpClient);
  readonly enrollments=signal<Enrollment[]>([]); readonly enrollmentPage=signal(0); readonly enrollmentPages=signal(0);
  readonly courseId=signal(''); readonly assessments=signal<Assessment[]>([]); readonly offerings=signal<Offering[]>([]); readonly selectedOfferingId=signal(''); readonly offeringLookupFailed=signal(false); readonly assessmentPage=signal(0); readonly assessmentPages=signal(0);
  readonly questions=signal<Question[]>([]); readonly attempt=signal<Attempt|null>(null); readonly attempts=signal<Attempt[]>([]); readonly attemptPage=signal(0); readonly attemptPages=signal(0);
  readonly selectedTitle=signal(''); readonly loading=signal(false); readonly error=signal('');
  private answers:Record<string,string[]>={};
  constructor(){void this.loadEnrollments(0);}
  async loadEnrollments(page:number):Promise<void>{this.loading.set(true);this.error.set('');try{const result=await firstValueFrom(this.http.get<{items:Enrollment[];totalPages:number}>('/api/v1/me/learning/enrollments',{params:{page,size:20}}));this.enrollments.set(result.items.filter(item=>item.status!=='CANCELLED'));this.enrollmentPage.set(page);this.enrollmentPages.set(result.totalPages);this.courseId.set('');this.assessments.set([]);}catch{this.error.set('دریافت دوره‌ها ناموفق بود.');}finally{this.loading.set(false);}await this.loadAttempts(0);}
  async openCourse(courseId:string):Promise<void>{this.courseId.set(courseId);this.attempt.set(null);this.offerings.set([]);this.selectedOfferingId.set('');this.offeringLookupFailed.set(false);await Promise.all([this.loadAssessments(0),this.loadOfferings(courseId)]);}
  async loadOfferings(courseId:string):Promise<void>{try{const result=await firstValueFrom(this.http.get<Offering[]>('/api/v1/me/learning/offerings',{params:{courseId}}));const enrolledOfferingIds=new Set(this.enrollments().filter(item=>item.courseId===courseId && item.status!=='CANCELLED' && item.offeringId).map(item=>item.offeringId as string));const eligible=result.filter(item=>enrolledOfferingIds.has(item.offeringId));this.offerings.set(eligible);this.selectedOfferingId.set(eligible.length===1?eligible[0].offeringId:'');}catch{this.offerings.set([]);this.selectedOfferingId.set('');this.offeringLookupFailed.set(true);}}
  async loadAssessments(page:number):Promise<void>{this.loading.set(true);this.error.set('');try{const result=await firstValueFrom(this.http.get<Page<Assessment>>('/api/v1/me/assessments/courses/'+encodeURIComponent(this.courseId()),{params:{page,size:20}}));this.assessments.set(result.content);this.assessmentPage.set(page);this.assessmentPages.set(result.totalPages);}catch{this.assessments.set([]);this.error.set('دریافت آزمون‌ها ناموفق بود.');}finally{this.loading.set(false);}}
  async loadAttempts(page=this.attemptPage()):Promise<void>{this.loading.set(true);try{const result=await firstValueFrom(this.http.get<Page<Attempt>>('/api/v1/me/assessments/attempts',{params:{page,size:20}}));this.attempts.set(result.content);this.attemptPage.set(page);this.attemptPages.set(result.totalPages);}catch{this.error.set('دریافت نتایج قبلی ناموفق بود.');}finally{this.loading.set(false);}}
  async start(assessment:Assessment):Promise<void>{this.loading.set(true);this.error.set('');try{const questions:Question[]=[];let page=0;let pages=1;while(page<pages){const result=await firstValueFrom(this.http.get<Page<Question>>('/api/v1/me/assessments/'+encodeURIComponent(assessment.id)+'/questions',{params:{page,size:100}}));questions.push(...result.content);pages=result.totalPages;page++;}if(!questions.length){this.error.set('این آزمون سؤالی ندارد.');return;}const params=this.selectedOfferingId()?{offeringId:this.selectedOfferingId()}:{};const attempt=await firstValueFrom(this.http.post<Attempt>('/api/v1/me/assessments/'+encodeURIComponent(assessment.id)+'/attempts',{}, {params}));this.questions.set(questions);this.answers={};this.selectedTitle.set(assessment.title);this.attempt.set(attempt);}catch{this.error.set('شروع آزمون ناموفق بود؛ ثبت‌نام و تعداد دفعات مجاز را بررسی کنید.');}finally{this.loading.set(false);}}
  isSelected(questionId:string,optionId:string):boolean{return (this.answers[questionId]??[]).includes(optionId);}
  choose(question:Question,optionId:string,checked:boolean):void{const current=this.answers[question.id]??[];this.answers[question.id]=question.type==='MULTIPLE_CHOICE'?(checked?[...current,optionId]:current.filter(id=>id!==optionId)):[optionId];}
  async submit():Promise<void>{const attempt=this.attempt();if(!attempt||this.loading())return;if(this.questions().some(question=>!(this.answers[question.id]?.length))){this.error.set('لطفاً به تمام سؤال‌ها پاسخ بده.');return;}this.loading.set(true);this.error.set('');try{for(const question of this.questions()){await firstValueFrom(this.http.put('/api/v1/me/assessments/attempts/'+encodeURIComponent(attempt.id)+'/questions/'+encodeURIComponent(question.id)+'/answer',{selectedOptionIds:this.answers[question.id]}));}const result=await firstValueFrom(this.http.post<Attempt>('/api/v1/me/assessments/attempts/'+encodeURIComponent(attempt.id)+'/submit',{}));this.attempt.set(result);await this.loadAttempts(0);}catch{this.error.set('ثبت پاسخ‌ها ناموفق بود؛ اتصال را بررسی و دوباره تلاش کن.');}finally{this.loading.set(false);}}
}
