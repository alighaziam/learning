import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'pz-dashboard',
  standalone: true,
  imports: [RouterLink],
  template: `
    <div class="page-heading">
      <div><div class="eyebrow">چهارشنبه، ۲ دی ۱۴۰۵</div><h1>سلام، خوش آمدید <span class="wave">✦</span></h1><p>در اینجا می‌توانید وضعیت کلی پلتفرم آموزشی خود را دنبال کنید.</p></div>
      <div class="heading-actions"><button class="btn btn-quiet">↓ دریافت گزارش</button><a class="btn btn-primary" routerLink="/courses"><span>＋</span> ایجاد دوره جدید</a></div>
    </div>
    <section class="stats-grid">
      <article class="stat-card"><div class="stat-top"><span>هنرجویان فعال</span><span class="stat-icon indigo">♙</span></div><strong>۲,۸۴۰</strong><div class="stat-foot"><span class="trend up">↗ ۱۲.۸٪</span><span>نسبت به ماه قبل</span></div><div class="sparkline"><i style="height:28%"></i><i style="height:44%"></i><i style="height:38%"></i><i style="height:62%"></i><i style="height:52%"></i><i style="height:74%"></i><i style="height:68%"></i><i style="height:92%"></i></div></article>
      <article class="stat-card"><div class="stat-top"><span>دوره‌های منتشرشده</span><span class="stat-icon cyan">▤</span></div><strong>۴۸</strong><div class="stat-foot"><span class="trend up">↗ ۸.۲٪</span><span>نسبت به ماه قبل</span></div><div class="sparkline cyan-bars"><i style="height:48%"></i><i style="height:38%"></i><i style="height:60%"></i><i style="height:55%"></i><i style="height:72%"></i><i style="height:68%"></i><i style="height:84%"></i><i style="height:96%"></i></div></article>
      <article class="stat-card"><div class="stat-top"><span>ثبت‌نام‌های این ماه</span><span class="stat-icon amber">♧</span></div><strong>۳۶۷</strong><div class="stat-foot"><span class="trend up">↗ ۱۸.۴٪</span><span>نسبت به ماه قبل</span></div><div class="sparkline amber-bars"><i style="height:32%"></i><i style="height:49%"></i><i style="height:43%"></i><i style="height:65%"></i><i style="height:58%"></i><i style="height:79%"></i><i style="height:73%"></i><i style="height:95%"></i></div></article>
      <article class="stat-card"><div class="stat-top"><span>درآمد این ماه</span><span class="stat-icon green">◈</span></div><strong>۱۸۶.۴ <small>میلیون تومان</small></strong><div class="stat-foot"><span class="trend up">↗ ۹.۶٪</span><span>نسبت به ماه قبل</span></div><div class="sparkline green-bars"><i style="height:42%"></i><i style="height:36%"></i><i style="height:57%"></i><i style="height:52%"></i><i style="height:74%"></i><i style="height:69%"></i><i style="height:82%"></i><i style="height:98%"></i></div></article>
    </section>
    <section class="dashboard-grid">
      <article class="panel performance-panel">
        <div class="panel-heading"><div><h2>روند ثبت‌نام‌ها</h2><p>آمار ثبت‌نام هنرجویان در ۶ ماه گذشته</p></div><button class="select-like">۶ ماه گذشته⌄</button></div>
        <div class="chart-legend"><span><i class="legend-dot primary-dot"></i> ثبت‌نام جدید</span><span><i class="legend-dot muted-dot"></i> تکمیل دوره</span></div>
        <div class="chart-wrap">
          <div class="y-labels"><span>۴۰۰</span><span>۳۰۰</span><span>۲۰۰</span><span>۱۰۰</span><span>۰</span></div>
          <div class="chart-area"><div class="grid-lines"><i></i><i></i><i></i><i></i><i></i></div><svg viewBox="0 0 700 220" preserveAspectRatio="none" role="img" aria-label="نمودار روند ثبت‌نام‌ها"><defs><linearGradient id="areaFill" x1="0" x2="0" y1="0" y2="1"><stop offset="0" stop-color="#6558dc" stop-opacity=".22"/><stop offset="1" stop-color="#6558dc" stop-opacity="0"/></linearGradient></defs><path d="M0 172 C45 165 55 144 100 151 S170 120 200 135 S270 88 300 112 S370 78 400 92 S470 62 500 82 S570 40 600 57 S660 20 700 30 L700 220 L0 220Z" fill="url(#areaFill)"/><path d="M0 172 C45 165 55 144 100 151 S170 120 200 135 S270 88 300 112 S370 78 400 92 S470 62 500 82 S570 40 600 57 S660 20 700 30" fill="none" stroke="#6558dc" stroke-width="3" vector-effect="non-scaling-stroke" stroke-linecap="round"/><path d="M0 190 C55 182 75 175 100 181 S170 163 200 170 S270 148 300 160 S370 135 400 148 S470 130 500 140 S570 115 600 124 S660 105 700 112" fill="none" stroke="#aab2c6" stroke-width="2" stroke-dasharray="5 6" vector-effect="non-scaling-stroke"/></svg><div class="x-labels"><span>مرداد</span><span>شهریور</span><span>مهر</span><span>آبان</span><span>آذر</span><span>دی</span></div></div>
        </div>
      </article>
      <article class="panel popular-panel">
        <div class="panel-heading"><div><h2>دوره‌های پرطرفدار</h2><p>بر اساس تعداد ثبت‌نام</p></div><a routerLink="/courses" class="text-link">مشاهده همه ←</a></div>
        <div class="popular-list">
          <div class="course-row"><div class="course-thumb purple">JS</div><div class="course-info"><strong>جاوااسکریپت از صفر تا پیشرفته</strong><small>برنامه‌نویسی وب</small><div class="progress-track"><i style="width:82%"></i></div></div><b>۸۲٪</b></div>
          <div class="course-row"><div class="course-thumb blue">UI</div><div class="course-info"><strong>طراحی رابط کاربری با Figma</strong><small>طراحی محصول</small><div class="progress-track blue-track"><i style="width:68%"></i></div></div><b>۶۸٪</b></div>
          <div class="course-row"><div class="course-thumb orange">PY</div><div class="course-info"><strong>پایتون برای تحلیل داده</strong><small>داده و هوش مصنوعی</small><div class="progress-track orange-track"><i style="width:54%"></i></div></div><b>۵۴٪</b></div>
        </div>
      </article>
    </section>
    <section class="panel activity-panel">
      <div class="panel-heading"><div><h2>آخرین فعالیت‌ها</h2><p>رویدادهای اخیر در پلتفرم</p></div><a routerLink="/analytics" class="text-link">مشاهده گزارش فعالیت‌ها ←</a></div>
      <div class="table-scroll"><table><thead><tr><th>کاربر</th><th>فعالیت</th><th>دوره</th><th>زمان</th><th>وضعیت</th></tr></thead><tbody>
        <tr><td><div class="user-cell"><span class="mini-avatar a1">م‌ک</span><strong>محمد کریمی</strong></div></td><td>ثبت‌نام در دوره</td><td>مبانی برنامه‌نویسی</td><td>۱۰ دقیقه پیش</td><td><span class="status-pill success">موفق</span></td></tr>
        <tr><td><div class="user-cell"><span class="mini-avatar a2">س‌م</span><strong>سارا محمدی</strong></div></td><td>تکمیل یک درس</td><td>طراحی تجربه کاربری</td><td>۳۵ دقیقه پیش</td><td><span class="status-pill info">تکمیل شد</span></td></tr>
        <tr><td><div class="user-cell"><span class="mini-avatar a3">ع‌ر</span><strong>علی رضایی</strong></div></td><td>ارسال پاسخ آزمون</td><td>جاوااسکریپت پیشرفته</td><td>۱ ساعت پیش</td><td><span class="status-pill warning">در انتظار بررسی</span></td></tr>
      </tbody></table></div>
    </section>
    <div class="demo-note"><span>ⓘ</span> این صفحه در حال حاضر با داده‌های نمایشی رابط کاربری را نشان می‌دهد؛ اتصال به API در مرحله بعد و از طریق قرارداد مستقل فرانت‌اند انجام می‌شود.</div>
  `
})
export class DashboardComponent {}