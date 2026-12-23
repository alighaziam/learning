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
    <section class="school-hero" aria-labelledby="welcome-title">
      <div class="school-hero-content"><span class="school-kicker">✦ مدرسه هوشمند مجازی</span><h1 id="welcome-title">یادگیری لذت‌بخش،<br><span>آینده‌ای روشن‌تر!</span></h1><p>به فضای مدیریت پروزال خوش آمدید. از اینجا محتوای آموزشی، آزمون‌ها و دانش‌آموزان مدرسه را مدیریت کنید.</p><div class="school-hero-actions"><a class="btn school-hero-primary" routerLink="/courses">مشاهده دوره‌ها <span aria-hidden="true">←</span></a><a class="btn school-hero-secondary" routerLink="/lessons">محتوای آموزشی</a></div></div>
      <div class="school-illustration" aria-hidden="true"><span class="hero-star star-one">✦</span><span class="hero-star star-two">★</span><div class="illustration-orbit"><span class="illustration-books">📚</span><span class="illustration-cap">🎓</span><span class="illustration-pencil">✏️</span></div><div class="illustration-label">با هم یاد می‌گیریم!</div></div>
    </section>
    <div class="section-heading"><div><span class="section-kicker">همه چیز در یک نگاه</span><h2>امکانات مدرسه</h2><p>برای شروع، یکی از بخش‌های زیر را انتخاب کنید.</p></div></div>
    <section class="school-features" aria-label="امکانات مدرسه">
      <a class="feature-card feature-blue" routerLink="/lessons"><span class="feature-icon" aria-hidden="true">▣</span><span class="feature-body"><strong>کلاس درس</strong><small>مدیریت درس‌ها و محتوای آموزشی</small></span><span class="feature-arrow" aria-hidden="true">←</span></a>
      <a class="feature-card feature-mint" routerLink="/assessments"><span class="feature-icon" aria-hidden="true">✎</span><span class="feature-body"><strong>تمرین و تکلیف</strong><small>مدیریت سؤال‌ها و فعالیت‌های آموزشی</small></span><span class="feature-arrow" aria-hidden="true">←</span></a>
      <a class="feature-card feature-peach" routerLink="/games"><span class="feature-icon" aria-hidden="true">🎮</span><span class="feature-body"><strong>شهر بازی</strong><small>تمرین بازی‌گونه ریاضی</small></span><span class="feature-arrow" aria-hidden="true">←</span></a>
      <a class="feature-card feature-lavender" routerLink="/tutor"><span class="feature-icon" aria-hidden="true">✦</span><span class="feature-body"><strong>یار تمرین ریاضی</strong><small>پاسخ به محاسبات چهار عمل اصلی</small></span><span class="feature-arrow" aria-hidden="true">←</span></a>
      <a class="feature-card feature-pink" routerLink="/assessments"><span class="feature-icon" aria-hidden="true">☑</span><span class="feature-body"><strong>آزمون و سنجش</strong><small>ایجاد و مدیریت آزمون‌ها</small></span><span class="feature-arrow" aria-hidden="true">←</span></a>
      <a class="feature-card feature-aqua" routerLink="/learners"><span class="feature-icon" aria-hidden="true">↗</span><span class="feature-body"><strong>پیشرفت آموزشی هنرجویان</strong><small>مشاهده دوره‌ها و درس‌های تکمیل‌شده در جزئیات هنرجو</small></span><span class="feature-arrow" aria-hidden="true">←</span></a>
    </section>
    <div class="section-heading school-overview-heading"><div><span class="section-kicker">نمای کلی مدرسه</span><h2>آمار مدرسه</h2><p>آخرین اطلاعات ثبت‌شده در سامانه</p></div><button class="btn btn-quiet" (click)="refresh()">↻ بروزرسانی</button></div>
    @if(loading()){<div class="dashboard-loading">در حال دریافت آمار واقعی از سرویس‌ها...</div>}
    @if(error()){<div class="dashboard-error">{{error()}} <button class="btn btn-quiet" (click)="refresh()">تلاش دوباره</button></div>}
    <section class="stats-grid">
      <article class="stat-card"><div class="stat-top"><span>دانش‌آموزان</span><span class="stat-icon indigo">♙</span></div><strong>{{users()===null?'—':number(users()!)}}</strong><div class="stat-foot"><span>کاربران ثبت‌شده</span></div></article>
      <article class="stat-card"><div class="stat-top"><span>کل دوره‌ها</span><span class="stat-icon cyan">▤</span></div><strong>{{courses()===null?'—':number(courses()!)}}</strong><div class="stat-foot"><span>دوره‌های آموزشی</span></div></article>
      <article class="stat-card"><div class="stat-top"><span>دوره‌های منتشرشده</span><span class="stat-icon green">✓</span></div><strong>{{publishedCourses()===null?'—':number(publishedCourses()!)}}</strong><div class="stat-foot"><span>آماده نمایش</span></div></article>
      <article class="stat-card"><div class="stat-top"><span>رویدادهای اخیر</span><span class="stat-icon amber">◈</span></div><strong>{{events()===null?'—':number(events()!)}}</strong><div class="stat-foot"><span>در ۳۰ روز گذشته</span></div></article>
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
