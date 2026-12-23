import { HttpClient, HttpParams } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { catchError, forkJoin, of } from 'rxjs';

interface CountPage { content?: unknown[]; items?: unknown[]; totalElements?: number; }
interface AnalyticsSummary { totalEvents?: number; eventsByType?: {eventType:string;count:number}[]; }

@Component({
  selector: 'pz-dashboard',
  standalone: true,
  imports: [RouterLink],
  template: `
    <div class="page-heading">
      <div><div class="eyebrow">فضای مدیریت / نمای کلی</div><h1>سلام، خوش آمدید <span class="wave">✦</span></h1><p>نمای کلی اطلاعات ثبت‌شده در سامانه پروزال.</p></div>
      <div class="heading-actions"><button class="btn btn-quiet" (click)="refresh()">↻ بروزرسانی</button><a class="btn btn-primary" routerLink="/courses">＋ ایجاد دوره جدید</a></div>
    </div>
    @if(loading()){<div class="dashboard-loading">در حال دریافت آمار واقعی از سرویس‌ها...</div>}
    @if(error()){<div class="dashboard-error">{{error()}} <button class="btn btn-quiet" (click)="refresh()">تلاش دوباره</button></div>}
    <section class="stats-grid">
      <article class="stat-card"><div class="stat-top"><span>کل هنرجویان</span><span class="stat-icon indigo">♙</span></div><strong>{{users()===null?'—':number(users()!)}}</strong><div class="stat-foot"><span>منبع: API مدیریت کاربران</span></div></article>
      <article class="stat-card"><div class="stat-top"><span>کل دوره‌ها</span><span class="stat-icon cyan">▤</span></div><strong>{{courses()===null?'—':number(courses()!)}}</strong><div class="stat-foot"><span>منبع: API کاتالوگ دوره‌ها</span></div></article>
      <article class="stat-card"><div class="stat-top"><span>دوره‌های منتشرشده</span><span class="stat-icon green">✓</span></div><strong>{{publishedCourses()===null?'—':number(publishedCourses()!)}}</strong><div class="stat-foot"><span>وضعیت PUBLISHED</span></div></article>
      <article class="stat-card"><div class="stat-top"><span>رویدادهای ۳۰ روز اخیر</span><span class="stat-icon amber">◈</span></div><strong>{{events()===null?'—':number(events()!)}}</strong><div class="stat-foot"><span>منبع: سرویس تحلیل رویدادها</span></div></article>
    </section>
    <section class="dashboard-grid">
      <article class="panel">
        <div class="panel-heading"><div><h2>دسترسی سریع</h2><p>مدیریت بخش‌های اصلی پلتفرم</p></div></div>
        <div class="quick-links">
          <a routerLink="/courses"><span class="quick-icon purple">▤</span><span><strong>مدیریت دوره‌ها</strong><small>ایجاد، ویرایش و انتشار دوره</small></span><b>←</b></a>
          <a routerLink="/learners"><span class="quick-icon blue">♙</span><span><strong>مدیریت هنرجویان</strong><small>مشاهده کاربران و وضعیت حساب</small></span><b>←</b></a>
          <a routerLink="/assessments"><span class="quick-icon orange">✓</span><span><strong>مدیریت آزمون‌ها</strong><small>آزمون‌ها و پرسش‌ها</small></span><b>←</b></a>
          <a routerLink="/analytics"><span class="quick-icon green">▥</span><span><strong>گزارش‌ها و آمار</strong><small>رویدادهای ثبت‌شده در سامانه</small></span><b>←</b></a>
        </div>
      </article>
      <article class="panel dashboard-status">
        <div class="panel-heading"><div><h2>وضعیت اتصال سرویس‌ها</h2><p>نتیجه آخرین درخواست‌های API</p></div></div>
        <div class="service-row"><span class="service-dot" [class.online]="users()!==null"></span><span>مدیریت کاربران</span><b>{{users()!==null?'متصل':'نامشخص'}}</b></div>
        <div class="service-row"><span class="service-dot" [class.online]="courses()!==null"></span><span>کاتالوگ دوره‌ها</span><b>{{courses()!==null?'متصل':'نامشخص'}}</b></div>
        <div class="service-row"><span class="service-dot" [class.online]="events()!==null"></span><span>تحلیل رویدادها</span><b>{{events()!==null?'متصل':'نامشخص'}}</b></div>
        <p class="dashboard-hint">برای آمارهایی مانند درآمد، نرخ تکمیل دوره و روند ثبت‌نام، API تجمیعی مدیریتی هنوز در بک‌اند موجود نیست؛ تا زمان فراهم‌شدن آن‌ها عدد ساختگی نمایش داده نمی‌شود.</p>
      </article>
    </section>
    <div class="demo-note"><span>ⓘ</span> اعداد این داشبورد از پاسخ سرویس‌های واقعی دریافت می‌شوند. در صورت نبود دسترسی یا عدم اتصال، مقدار به‌صورت خط تیره نمایش داده می‌شود.</div>
  `
})
export class DashboardComponent {
  private readonly http=inject(HttpClient);
  readonly loading=signal(false);readonly error=signal('');
  readonly users=signal<number|null>(null);readonly courses=signal<number|null>(null);
  readonly publishedCourses=signal<number|null>(null);readonly events=signal<number|null>(null);
  constructor(){this.refresh();}
  refresh():void {
    this.loading.set(true);this.error.set('');
    const now=new Date();const from=new Date(now.getTime()-30*86400000);
    const analyticsParams=new HttpParams().set('from',from.toISOString()).set('to',now.toISOString());
    forkJoin({
      users:this.http.get<CountPage>('/api/v1/admin/users',{params:new HttpParams().set('page',0).set('size',1)}).pipe(catchError(()=>of(null))),
      courses:this.http.get<CountPage>('/api/v1/admin/catalog/courses',{params:new HttpParams().set('page',0).set('size',1)}).pipe(catchError(()=>of(null))),
      published:this.http.get<CountPage>('/api/v1/admin/catalog/courses',{params:new HttpParams().set('page',0).set('size',1).set('status','PUBLISHED')}).pipe(catchError(()=>of(null))),
      analytics:this.http.get<AnalyticsSummary>('/api/v1/admin/analytics/events',{params:analyticsParams}).pipe(catchError(()=>of(null)))
    }).subscribe(result=>{
      this.users.set(result.users?.totalElements??null);
      this.courses.set(result.courses?.totalElements??null);
      this.publishedCourses.set(result.published?.totalElements??null);
      this.events.set(result.analytics?.totalEvents??null);
      if(!result.users||!result.courses||!result.published||!result.analytics)this.error.set('برخی سرویس‌ها پاسخ ندادند. وضعیت اتصال و مجوز ADMIN را بررسی کنید.');
      this.loading.set(false);
    });
  }
  number(value:number):string{return new Intl.NumberFormat('fa-IR').format(value);}
}

// Dashboard values are read from the backend APIs; unavailable metrics are intentionally omitted.
