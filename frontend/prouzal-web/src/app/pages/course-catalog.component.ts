import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { AuthService } from '../core/auth.service';

interface Course {
  id: string;
  title: string;
  slug: string;
  summary: string | null;
}
interface CoursePage {
  content: Course[];
  page: number;
  totalElements: number;
  totalPages: number;
}
interface EnrollmentPage {
  items: Array<{ courseId: string; status: string }>;
  totalPages: number;
}

@Component({
  selector: 'pz-course-catalog',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <section class="page-heading" dir="rtl">
      <div><span class="eyebrow">آموزش</span><h1>دوره‌های آموزشی</h1><p>دوره‌های منتشرشده را بررسی کن و در دوره موردنظر ثبت‌نام کن.</p></div>
      <span class="record-count">{{number(total())}} دوره</span>
    </section>
    <section class="panel catalog-panel" dir="rtl">
      <form class="search" (ngSubmit)="load(0)">
        <input name="q" [ngModel]="query()" (ngModelChange)="query.set($event)" maxlength="100" placeholder="جست‌وجوی عنوان دوره..." aria-label="جست‌وجوی دوره" />
        <button class="btn btn-primary" type="submit" [disabled]="loading()">جست‌وجو</button>
      </form>
      @if(error()){<p class="feedback error" role="alert">{{error()}}</p>}
      @if(message()){<p class="feedback success" role="status">{{message()}}</p>}
      @if(loading()){<p role="status">در حال دریافت دوره‌ها...</p>}
      <div class="course-grid">
        @for(course of courses();track course.id){
          <article class="course-card">
            <span class="course-label">دوره آموزشی</span>
            <h2>{{course.title}}</h2>
            <p>{{course.summary || 'برای این دوره توضیحی ثبت نشده است.'}}</p>
            <div class="course-actions">
              @if(auth.hasRole('LEARNER')){
                <button class="btn btn-primary" type="button" [disabled]="enrollingId()===course.id || enrolledIds().includes(course.id)" (click)="enroll(course)">
                  {{enrollingId()===course.id?'در حال ثبت‌نام...':enrolledIds().includes(course.id)?'ثبت‌نام‌شده':'ثبت‌نام در دوره'}}
                </button>
              } @else if(!auth.authenticated) {
                <button class="btn btn-primary" type="button" (click)="auth.login('/catalog')">ورود برای ثبت‌نام</button>
              } @else {
                <span class="muted">ثبت‌نام ویژه هنرجویان است.</span>
              }
            </div>
          </article>
        } @empty {
          @if(!loading()){<p class="empty">دوره منتشرشده‌ای مطابق جست‌وجوی شما پیدا نشد.</p>}
        }
      </div>
      @if(totalPages()>1){
        <nav class="pagination" aria-label="صفحه‌بندی دوره‌ها">
          <button class="btn btn-quiet" [disabled]="page()===0 || loading()" (click)="load(page()-1)">قبلی</button>
          <span>صفحه {{number(page()+1)}} از {{number(totalPages())}}</span>
          <button class="btn btn-quiet" [disabled]="page()+1>=totalPages() || loading()" (click)="load(page()+1)">بعدی</button>
        </nav>
      }
    </section>
  `,
  styles: [`
    .catalog-panel{padding:1.2rem}.search{display:flex;gap:.7rem;margin-bottom:1.2rem}.search input{flex:1;min-width:0;padding:.75rem 1rem;border:1px solid var(--border,#cbd5e1);border-radius:9px;background:var(--surface,#fff);color:inherit;font:inherit}.course-grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(260px,1fr));gap:1rem}.course-card{display:flex;flex-direction:column;gap:.6rem;padding:1.1rem;border:1px solid var(--border,#e2e8f0);border-radius:14px;background:var(--surface,#fff)}.course-card h2{margin:0;font-size:1.15rem}.course-card p{color:var(--muted,#64748b);line-height:1.9;white-space:pre-wrap;flex:1}.course-label,.muted{color:var(--muted,#64748b);font-size:.85rem}.course-actions{display:flex;justify-content:flex-start}.pagination{display:flex;align-items:center;justify-content:center;gap:1rem;margin-top:1.4rem}.feedback{padding:.7rem 1rem;border-radius:9px}.error{background:#fee2e2;color:#991b1b}.success{background:#dcfce7;color:#166534}.empty{text-align:center;padding:2rem;color:var(--muted,#64748b)}@media(max-width:540px){.search{flex-direction:column}.search button{width:100%}}
  `]
})
export class CourseCatalogComponent {
  private readonly http = inject(HttpClient);
  readonly auth = inject(AuthService);
  readonly courses = signal<Course[]>([]);
  readonly page = signal(0);
  readonly total = signal(0);
  readonly totalPages = signal(0);
  readonly query = signal('');
  readonly loading = signal(false);
  readonly enrollingId = signal('');
  readonly enrolledIds = signal<string[]>([]);
  readonly error = signal('');
  readonly message = signal('');

  constructor() {
    void this.load(0);
    if (this.auth.hasRole('LEARNER')) void this.syncEnrollments();
  }

  private async syncEnrollments(): Promise<void> {
    try {
      const first = await firstValueFrom(this.http.get<EnrollmentPage>('/api/v1/me/learning/enrollments', {
        params: { page: 0, size: 100 }
      }));
      const ids = first.items.filter(item => item.status !== 'CANCELLED').map(item => item.courseId);
      for (let page = 1; page < first.totalPages; page++) {
        const next = await firstValueFrom(this.http.get<EnrollmentPage>('/api/v1/me/learning/enrollments', {
          params: { page, size: 100 }
        }));
        ids.push(...next.items.filter(item => item.status !== 'CANCELLED').map(item => item.courseId));
      }
      this.enrolledIds.set([...new Set(ids)]);
    } catch {
      // Catalog browsing remains available if enrollment history cannot be loaded.
    }
  }

  async load(page = this.page()): Promise<void> {
    this.loading.set(true);
    this.error.set('');
    this.message.set('');
    try {
      const term = this.query().trim();
      const result = await firstValueFrom(this.http.get<CoursePage>('/api/v1/catalog/courses', {
        params: { page, size: 12, ...(term ? { q: term } : {}) }
      }));
      this.courses.set(result.content ?? []);
      this.page.set(result.page);
      this.total.set(result.totalElements);
      this.totalPages.set(result.totalPages);
    } catch {
      this.error.set('دریافت فهرست دوره‌ها ناموفق بود.');
    } finally {
      this.loading.set(false);
    }
  }

  async enroll(course: Course): Promise<void> {
    if (!this.auth.hasRole('LEARNER') || this.enrollingId()) return;
    this.enrollingId.set(course.id);
    this.error.set('');
    this.message.set('');
    try {
      await firstValueFrom(this.http.post('/api/v1/me/learning/enrollments', null, {
        params: { courseId: course.id }
      }));
      this.enrolledIds.update(ids => ids.includes(course.id) ? ids : [...ids, course.id]);
      this.message.set('ثبت‌نام در دوره «' + course.title + '» با موفقیت انجام شد. اکنون می‌توانی از بخش درس‌های من محتوای دوره را ببینی.');
    } catch (error: any) {
      this.error.set(error?.status === 409
        ? 'ثبت‌نام قبلی برای این دوره وجود دارد یا وضعیت آن نیاز به بررسی دارد.'
        : error?.status === 404
          ? 'این دوره دیگر برای ثبت‌نام در دسترس نیست.'
          : 'ثبت‌نام ناموفق بود. لطفاً دوباره تلاش کن.');
    } finally {
      this.enrollingId.set('');
    }
  }

  number(value: number): string { return new Intl.NumberFormat('fa-IR').format(value ?? 0); }
}
