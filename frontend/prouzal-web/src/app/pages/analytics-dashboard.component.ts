import { HttpClient, HttpParams } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { AuthService } from '../core/auth.service';
import { firstValueFrom } from 'rxjs';

interface EventMetric { eventType: string; count: number; }
interface AnalyticsSummary { from: string; to: string; totalEvents: number; eventsByType: EventMetric[]; }
interface EducationalAnalyticsSummary {
  from: string; to: string; enrollmentCreatedEvents: number; enrollmentCompletedEvents: number;
  activeEnrollmentsWithProgress: number; lessonProgressEvents: number;
  assessmentAttemptsStarted: number; assessmentAttemptsSubmitted: number;
}
interface CoursePerformance {
  courseId: string; courseTitle: string; assessmentCount: number; bestAttemptCount: number;
  passedAttemptCount: number; averageScorePercent: number | null; passRatePercent: number | null;
}
interface EnrollmentStatusTrend { date: string; activatedCount: number; completedCount: number; cancelledCount: number; }
interface CourseEnrollmentPerformance {
  courseId: string; courseTitle: string; totalEnrollments: number; activeEnrollments: number;
  completedEnrollments: number; cancelledEnrollments: number; newEnrollmentsInPeriod: number;
  enrollmentsWithProgressInPeriod: number; completionRatePercent: number | null;
  progressActivityRatePercent: number | null;
}
interface ClassroomOperationalSummary {
  classroomId: string; classroomTitle: string; academicYearTitle: string; gradeCode: string;
  manualAttendanceSessions: number; manualMarkedRecords: number; presentRecords: number;
  absentRecords: number; lateRecords: number; excusedRecords: number;
  completedOnlineSessions: number; onlineLearnerParticipants: number;
  participantsMeetingHalfDuration: number; halfDurationRatePercent: number | null;
  averageOnlineParticipationPercent: number | null;
}
interface ClassroomOutcomeSummary {
  offeringId: string; classroomId: string; classroomTitle: string; gradeCode: string; academicYearTitle: string;
  courseId: string; courseTitle: string; offeringStatus: string; activeEnrollments: number; completedEnrollments: number;
  cancelledEnrollments: number; enrollmentsWithProgressInPeriod: number; completionRatePercent: number | null;
  progressActivityRatePercent: number | null; assessmentCount: number; assessmentParticipants: number;
  bestAttemptCount: number; passedAttemptCount: number; averageScorePercent: number | null; passRatePercent: number | null;
}
interface TeacherOperationalSummary {
  teacherSubject: string; weeklyScheduledSlots: number; weeklyScheduledMinutes: number;
  onlineSessionsAttended: number; onlineConnectedMinutes: number;
}
interface CourseAttendancePerformance {
  courseId: string; courseTitle: string; manualAttendanceSessions: number; manualMarkedRecords: number;
  presentRecords: number; absentRecords: number; lateRecords: number; excusedRecords: number;
  completedOnlineSessions: number; onlineLearnerParticipants: number; participantsMeetingHalfDuration: number;
  halfDurationRatePercent: number | null; averageOnlineParticipationPercent: number | null;
}

@Component({
  selector: 'pz-analytics-dashboard',
  standalone: true,
  template: `
    <section class="page-heading" dir="rtl">
      <div><span class="eyebrow">مدیریت مدرسه / تحلیل داده</span><h1>گزارش‌ها و تحلیل‌ها</h1><p>نمای کلی رویدادهای ثبت‌شده در سامانه، بر اساس بازه زمانی انتخابی</p></div>
      @if(summary()){<span class="updated">آخرین دریافت: {{loadedAt()}}</span>}
    </section>

    @if(!auth.isAdmin){
      <section class="panel access-denied" dir="rtl" role="alert"><h2>دسترسی محدود است</h2><p>گزارش‌های مدیریتی فقط برای نقش مدیر سامانه قابل مشاهده است.</p></section>
    } @else {
      <section class="panel filters" dir="rtl" aria-label="فیلتر بازه زمانی">
        <div class="presets" role="group" aria-label="بازه‌های آماده">
          <button type="button" class="btn" [class.selected]="preset()==='7'" (click)="selectPreset('7')">۷ روز</button>
          <button type="button" class="btn" [class.selected]="preset()==='30'" (click)="selectPreset('30')">۳۰ روز</button>
          <button type="button" class="btn" [class.selected]="preset()==='90'" (click)="selectPreset('90')">۹۰ روز</button>
        </div>
        <label>از تاریخ<input type="date" [value]="fromDate()" (change)="fromDate.set($any($event.target).value);preset.set('custom')"></label>
        <label>تا تاریخ<input type="date" [value]="toDate()" (change)="toDate.set($any($event.target).value);preset.set('custom')"></label>
        <button type="button" class="btn btn-primary" [disabled]="loading()" (click)="load()">اعمال فیلتر</button>
      </section>

      @if(error()){<section class="notice error" role="alert" dir="rtl">{{error()}} <button class="btn btn-quiet" [disabled]="loading()" (click)="load()">تلاش دوباره</button></section>}
      @if(loading()){<section class="panel loading" role="status" dir="rtl"><span class="spinner"></span> در حال دریافت گزارش...</section>}

      @if(summary();as report){
        <section class="summary-grid" dir="rtl" aria-label="خلاصه گزارش">
          <article class="panel summary-card total"><span>مجموع رویدادها</span><strong>{{number(report.totalEvents)}}</strong><small>در بازه انتخاب‌شده</small></article>
          <article class="panel summary-card"><span>انواع رویداد</span><strong>{{number(report.eventsByType.length)}}</strong><small>نوع رویداد یکتا</small></article>
          <article class="panel summary-card"><span>میانگین روزانه</span><strong>{{number(dailyAverage())}}</strong><small>رویداد در هر روز تقویمی</small></article>
        </section>

        @if(education();as learning){
          <section class="education-section" dir="rtl" aria-label="شاخص‌های آموزشی">
            <div class="section-heading"><h2>شاخص‌های آموزشی</h2><p>تجمیع رویدادهای آموزشی در همین بازه زمانی؛ بدون نمایش اطلاعات هویتی</p></div>
            <div class="summary-grid education-grid">
              <article class="panel summary-card"><span>رویدادهای ثبت‌نام</span><strong>{{number(learning.enrollmentCreatedEvents)}}</strong><small>شامل ثبت‌نام مجدد پس از لغو</small></article>
              <article class="panel summary-card"><span>رویدادهای تکمیل دوره</span><strong>{{number(learning.enrollmentCompletedEvents)}}</strong><small>تکمیل‌های ثبت‌شده در بازه</small></article>
              <article class="panel summary-card"><span>ثبت‌نام‌های دارای فعالیت</span><strong>{{number(learning.activeEnrollmentsWithProgress)}}</strong><small>ثبت‌نام یکتا با حداقل یک رویداد پیشرفت</small></article>
              <article class="panel summary-card"><span>به‌روزرسانی‌های پیشرفت</span><strong>{{number(learning.lessonProgressEvents)}}</strong><small>تعداد رویدادهای ثبت پیشرفت</small></article>
              <article class="panel summary-card"><span>شروع تلاش آزمون</span><strong>{{number(learning.assessmentAttemptsStarted)}}</strong><small>تلاش‌های یکتا آغازشده</small></article>
              <article class="panel summary-card"><span>ارسال تلاش آزمون</span><strong>{{number(learning.assessmentAttemptsSubmitted)}}</strong><small>تلاش‌های یکتا ارسال‌شده</small></article>
            </div>
          </section>
        }

        @if(coursePerformance().length){
          <section class="panel table-panel performance-panel" dir="rtl">
            <div class="panel-heading"><div><h2>عملکرد آزمون به تفکیک دوره</h2><p>بهترین تلاش ثبت‌شده هر دانش‌آموز برای هر آزمون در بازه انتخابی</p></div><span class="record-count">{{number(coursePerformance().length)}} دوره</span></div>
            <div class="table-scroll"><table><thead><tr><th>دوره</th><th>تعداد آزمون</th><th>تلاش‌های منتخب</th><th>میانگین نمره</th><th>نرخ قبولی</th></tr></thead><tbody>
              @for(course of coursePerformance();track course.courseId){
                <tr><td>{{course.courseTitle}}</td><td>{{number(course.assessmentCount)}}</td><td>{{number(course.bestAttemptCount)}}</td>
                  <td><strong>{{percent(course.averageScorePercent)}}</strong></td><td><span class="pass-rate">{{percent(course.passRatePercent)}}</span></td></tr>
              }
            </tbody></table></div>
            <p class="metric-note">هر تلاش منتخب، بهترین تلاش ارسال‌شده هر دانش‌آموز برای یک آزمون در بازه زمانی است. میانگین و نرخ قبولی بر اساس همین تلاش‌ها محاسبه می‌شوند؛ دانش‌آموزان بدون ارسال آزمون در این بازه در مخرج محاسبه نیستند.</p>
          </section>
        } @else if(coursePerformanceLoaded()){
          <section class="panel table-panel performance-panel" dir="rtl"><div class="empty"><strong>در این بازه تلاش آزمون ارسال‌شده‌ای وجود ندارد</strong><p>پس از ارسال آزمون‌ها، عملکرد دوره‌ها در این بخش نمایش داده می‌شود.</p></div></section>
        }

        @if(enrollmentPerformance().length){
          <section class="panel table-panel performance-panel" dir="rtl">
            <div class="panel-heading"><div><h2>وضعیت ثبت‌نام و مشارکت دوره‌ها</h2><p>موجودی ثبت‌نام‌ها و فعالیت آموزشی در بازه انتخابی</p></div><span class="record-count">{{number(enrollmentPerformance().length)}} دوره</span></div>
            <div class="table-scroll"><table><thead><tr><th>دوره</th><th>کل ثبت‌نام‌ها</th><th>فعال</th><th>تکمیل‌شده</th><th>لغوشده</th><th>ثبت‌نام اولیه در بازه</th><th>دارای فعالیت در بازه</th><th>نرخ تکمیل فعلی</th><th>نرخ فعالیت در بازه</th></tr></thead><tbody>
              @for(course of enrollmentPerformance();track course.courseId){
                <tr><td>{{course.courseTitle}}</td><td><strong>{{number(course.totalEnrollments)}}</strong></td>
                  <td>{{number(course.activeEnrollments)}}</td><td>{{number(course.completedEnrollments)}}</td>
                  <td>{{number(course.cancelledEnrollments)}}</td><td>{{number(course.newEnrollmentsInPeriod)}}</td>
                  <td><span class="pass-rate">{{number(course.enrollmentsWithProgressInPeriod)}}</span></td>
                  <td><strong>{{percent(course.completionRatePercent)}}</strong></td>
                  <td><span class="pass-rate">{{percent(course.progressActivityRatePercent)}}</span></td></tr>
              }
            </tbody></table></div>
            <p class="metric-note">وضعیت ثبت‌نام‌ها موجودی فعلی است و به بازه زمانی محدود نمی‌شود. «نرخ تکمیل فعلی» برابر ثبت‌نام‌های تکمیل‌شده تقسیم بر مجموع ثبت‌نام‌های فعال و تکمیل‌شده فعلی است؛ لغوشده‌ها از مخرج حذف شده‌اند. «نرخ فعالیت در بازه» سهم ثبت‌نام‌های غیرلغوشده فعلی است که حداقل یک رکورد پیشرفت درس در بازه انتخابی به‌روزرسانی کرده‌اند. این دو شاخص، وضعیت فعلی ثبت‌نام‌ها را نشان می‌دهند و snapshot تاریخی یا نرخ تکمیل یک cohort در پایان بازه نیستند. «ثبت‌نام اولیه در بازه» بر اساس تاریخ ثبت‌نام اصلی محاسبه می‌شود و فعال‌سازی مجدد را شامل نمی‌شود.</p>
          </section>
        } @else if(enrollmentPerformanceLoaded()){
          <section class="panel table-panel performance-panel" dir="rtl"><div class="empty"><strong>برای این بازه ثبت‌نامی وجود ندارد</strong><p>پس از ثبت‌نام دانش‌آموزان، وضعیت دوره‌ها در این بخش نمایش داده می‌شود.</p></div></section>
        }


        @if(enrollmentStatusTrends().length){
          <section class="panel table-panel performance-panel" dir="rtl">
            <div class="panel-heading"><div><h2>روند تاریخی تغییر وضعیت ثبت‌نام‌ها</h2><p>تعداد تغییر وضعیت‌های ثبت‌شده در هر روز</p></div><span class="record-count">{{number(enrollmentStatusTrends().length)}} روز دارای تغییر</span></div>
            <div class="table-scroll"><table><thead><tr><th>تاریخ</th><th>ثبت‌نام یا فعال‌سازی مجدد</th><th>تکمیل‌شده</th><th>لغوشده</th></tr></thead><tbody>
              @for(day of enrollmentStatusTrends();track day.date){
                <tr><td>{{day.date}}</td><td><strong>{{number(day.activatedCount)}}</strong></td>
                  <td>{{number(day.completedCount)}}</td><td>{{number(day.cancelledCount)}}</td></tr>
              }
            </tbody></table></div>
            <p class="metric-note">این گزارش بر اساس تاریخچه تغییر وضعیت ذخیره‌شده از زمان نصب migration جدید است. «ثبت‌نام یا فعال‌سازی مجدد» هر بار ورود به وضعیت ACTIVE را می‌شمارد؛ تکمیل و لغو فقط هنگام تغییر واقعی وضعیت ثبت می‌شوند. برای داده‌های قدیمی تاریخچه حدسی ساخته نشده است، چون زمان دقیق تغییرات گذشته از رکورد فعلی قابل بازیابی نیست. روزها بر مبنای UTC گروه‌بندی می‌شوند.</p>
          </section>
        } @else if(enrollmentStatusTrendsLoaded()){
          <section class="panel table-panel performance-panel" dir="rtl"><div class="empty"><strong>در این بازه تغییر وضعیت قابل گزارش وجود ندارد</strong><p>تاریخچه از زمان فعال شدن ثبت تغییر وضعیت به‌تدریج جمع‌آوری می‌شود.</p></div></section>
        }

        @if(attendancePerformance().length){
          <section class="panel table-panel performance-panel" dir="rtl">
            <div class="panel-heading"><div><h2>گزارش حضور و غیاب کلاس‌ها</h2><p>تفکیک حضور ثبت‌شده دستی از مشارکت واقعی در کلاس آنلاین پایان‌یافته</p></div><span class="record-count">{{number(attendancePerformance().length)}} دوره</span></div>
            <div class="table-scroll"><table><thead><tr>
              <th>دوره</th><th>جلسات حضور و غیاب دستی</th><th>حاضر</th><th>غایب</th><th>با تأخیر</th><th>موجه</th>
              <th>کلاس آنلاین پایان‌یافته</th><th>شرکت‌کنندگان آنلاین</th><th>حضور حداقل نصف زمان</th><th>میانگین مشارکت</th>
            </tr></thead><tbody>
              @for(course of attendancePerformance();track course.courseId){
                <tr><td>{{course.courseTitle}}</td><td>{{number(course.manualAttendanceSessions)}}</td>
                  <td>{{number(course.presentRecords)}}</td><td>{{number(course.absentRecords)}}</td>
                  <td>{{number(course.lateRecords)}}</td><td>{{number(course.excusedRecords)}}</td>
                  <td>{{number(course.completedOnlineSessions)}}</td><td>{{number(course.onlineLearnerParticipants)}}</td>
                  <td><strong>{{number(course.participantsMeetingHalfDuration)}}</strong>
                    <small class="metric-sub">{{percent(course.halfDurationRatePercent)}}</small></td>
                  <td>{{percent(course.averageOnlineParticipationPercent)}}</td></tr>
              }
            </tbody></table></div>
            <p class="metric-note">آمار دستی فقط برگه‌های حضور و غیاب غیرمتصل به کلاس آنلاین را می‌شمارد. آمار آنلاین فقط جلسات پایان‌یافته و شرکت‌کنندگان با نقش دانش‌آموز را در نظر می‌گیرد. «حضور حداقل نصف زمان» تعداد شرکت‌کنندگانی است که دست‌کم ۵۰٪ مدت برنامه‌ریزی‌شده جلسه متصل بوده‌اند؛ درصد آن فقط نسبت به شرکت‌کنندگانی محاسبه می‌شود که وارد کلاس شده‌اند، نه کل دانش‌آموزان ثبت‌نام‌شده. میانگین مشارکت نیز میانگین مدت اتصال شرکت‌کنندگان نسبت به زمان برنامه‌ریزی‌شده است و سقف آن ۱۰۰٪ است. این داده‌ها نرخ حضور کل کلاس یا غیبت دانش‌آموزانی که اصلاً متصل نشده‌اند را نشان نمی‌دهند.</p>
          </section>
        } @else if(attendancePerformanceLoaded()){
          <section class="panel table-panel performance-panel" dir="rtl"><div class="empty"><strong>در این بازه سابقه حضور و غیابی وجود ندارد</strong><p>پس از ثبت برگه‌های حضور و غیاب یا پایان کلاس‌های آنلاین، گزارش نمایش داده می‌شود.</p></div></section>
        }

        @if(classroomOperations().length){
          <section class="panel table-panel performance-panel" dir="rtl">
            <div class="panel-heading"><div><h2>مقایسه عملیاتی کلاس‌ها</h2><p>شاخص‌های واقعی ثبت‌شده در سطح کلاس و سال تحصیلی</p></div><span class="record-count">{{number(classroomOperations().length)}} کلاس</span></div>
            <div class="table-scroll"><table><thead><tr>
              <th>کلاس</th><th>پایه</th><th>سال تحصیلی</th><th>جلسات حضور دستی</th><th>ثبت‌های حضور</th>
              <th>حاضر</th><th>غایب</th><th>تأخیر</th><th>موجه</th><th>کلاس آنلاین پایان‌یافته</th>
              <th>شرکت‌کنندگان آنلاین</th><th>حداقل نصف زمان</th><th>میانگین مشارکت</th>
            </tr></thead><tbody>
              @for(classroom of classroomOperations();track classroom.classroomId){
                <tr><td>{{classroom.classroomTitle}}</td><td>{{classroom.gradeCode}}</td><td>{{classroom.academicYearTitle}}</td>
                  <td>{{number(classroom.manualAttendanceSessions)}}</td><td>{{number(classroom.manualMarkedRecords)}}</td>
                  <td>{{number(classroom.presentRecords)}}</td><td>{{number(classroom.absentRecords)}}</td>
                  <td>{{number(classroom.lateRecords)}}</td><td>{{number(classroom.excusedRecords)}}</td>
                  <td>{{number(classroom.completedOnlineSessions)}}</td><td>{{number(classroom.onlineLearnerParticipants)}}</td>
                  <td><strong>{{number(classroom.participantsMeetingHalfDuration)}}</strong><small class="metric-sub">{{percent(classroom.halfDurationRatePercent)}}</small></td>
                  <td>{{percent(classroom.averageOnlineParticipationPercent)}}</td></tr>
              }
            </tbody></table></div>
            <p class="metric-note">این مقایسه فقط آمار عملیاتی ثبت‌شده را نشان می‌دهد: حضور دستی و مشارکت آنلاین جدا هستند. درصد مشارکت آنلاین بر مبنای افرادی است که وارد جلسه شده‌اند، نه کل فهرست کلاس. کلاس‌های بدون فعالیت نیز با مقدار صفر نمایش داده می‌شوند. نرخ تکمیل یا نمره دوره به کلاس نسبت داده نشده است؛ زیرا مدل فعلی رابطه تاریخی ثبت‌نام و آزمون با کلاس را نگهداری نمی‌کند. این شاخص‌ها رتبه‌بندی کیفیت معلم یا کلاس نیستند.</p>
          </section>
        } @else if(classroomOperationsLoaded()){
          <section class="panel table-panel performance-panel" dir="rtl"><div class="empty"><strong>کلاسی برای گزارش وجود ندارد</strong><p>پس از تعریف کلاس و سال تحصیلی، گزارش این بخش نمایش داده می‌شود.</p></div></section>
        }


        @if(classroomOutcomes().length){
          <section class="panel table-panel performance-panel" dir="rtl">
            <div class="panel-heading"><div><h2>نتایج آموزشی به تفکیک کلاس و درس</h2><p>شاخص‌ها بر اساس ارتباط ثبت‌نام و آزمون با نوبت ارائه درس در کلاس</p></div><span class="record-count">{{number(classroomOutcomes().length)}} ارائه کلاسی</span></div>
            <div class="table-scroll"><table><thead><tr>
              <th>کلاس</th><th>پایه</th><th>سال تحصیلی</th><th>درس</th><th>وضعیت ارائه</th>
              <th>ثبت‌نام فعال</th><th>تکمیل‌شده</th><th>لغوشده</th><th>نرخ تکمیل فعلی</th><th>دارای فعالیت در بازه</th><th>نرخ فعالیت</th>
              <th>دانش‌آموزان آزمون‌دهنده</th><th>تلاش‌های منتخب</th><th>آزمون‌های دارای ارسال</th><th>میانگین نمره</th><th>نرخ قبولی</th>
            </tr></thead><tbody>
              @for(row of classroomOutcomes();track row.offeringId){
                <tr><td>{{row.classroomTitle}}</td><td>{{row.gradeCode}}</td><td>{{row.academicYearTitle}}</td><td>{{row.courseTitle}}</td><td>{{row.offeringStatus==='ACTIVE'?'فعال':'بسته‌شده'}}</td>
                  <td>{{number(row.activeEnrollments)}}</td><td>{{number(row.completedEnrollments)}}</td><td>{{number(row.cancelledEnrollments)}}</td>
                  <td><strong>{{percent(row.completionRatePercent)}}</strong></td><td>{{number(row.enrollmentsWithProgressInPeriod)}}</td><td>{{percent(row.progressActivityRatePercent)}}</td>
                  <td>{{number(row.assessmentParticipants)}}</td><td>{{number(row.bestAttemptCount)}}</td><td>{{number(row.assessmentCount)}}</td>
                  <td>{{percent(row.averageScorePercent)}}</td><td><span class="pass-rate">{{percent(row.passRatePercent)}}</span></td></tr>
              }
            </tbody></table></div>
            <p class="metric-note">ثبت‌نام‌ها و نرخ تکمیل، snapshot فعلی هر ارائه کلاسی هستند؛ لغوشده‌ها از مخرج نرخ تکمیل حذف شده‌اند. فعالیت یادگیری بر اساس ثبت‌نام‌های دارای حداقل یک به‌روزرسانی پیشرفت در بازه انتخابی و نسبت به ثبت‌نام‌های فعال و تکمیل‌شده فعلی محاسبه می‌شود. در نتایج آزمون، فقط بهترین تلاش ارسال‌شده هر دانش‌آموز برای هر آزمون در همان ارائه و در بازه انتخابی لحاظ می‌شود. داده‌های قدیمی فاقد شناسه ارائه کلاس (OFFERING_ID) عمداً از گزارش حذف شده‌اند؛ بنابراین این گزارش ادعای انتساب تاریخی برای آن‌ها ندارد. این شاخص‌ها رتبه‌بندی کلاس یا معلم نیستند و شناسه یا نمره فردی دانش‌آموز نمایش داده نمی‌شود.</p>
          </section>
        } @else if(classroomOutcomesLoaded()){
          <section class="panel table-panel performance-panel" dir="rtl"><div class="empty"><strong>ارائه کلاسی دارای داده‌ای برای نمایش نیست</strong><p>پس از ثبت‌نام دانش‌آموزان و ارسال آزمون در ارائه‌های کلاسی، نتایج در این بخش نمایش داده می‌شود.</p></div></section>
        }

        @if(teacherOperations().length){
          <section class="panel table-panel performance-panel" dir="rtl">
            <div class="panel-heading"><div><h2>گزارش عملیاتی معلمان</h2><p>بار برنامه هفتگی فعلی و حضور ثبت‌شده در کلاس‌های آنلاین پایان‌یافته</p></div><span class="record-count">{{number(teacherOperations().length)}} معلم</span></div>
            <div class="table-scroll"><table><thead><tr>
              <th>شناسه معلم</th><th>جلسات برنامه هفتگی فعلی</th><th>دقایق برنامه هفتگی فعلی</th>
              <th>جلسات آنلاین با حضور ثبت‌شده</th><th>دقایق اتصال معلم در بازه</th>
            </tr></thead><tbody>
              @for(teacher of teacherOperations();track teacher.teacherSubject){
                <tr><td><code dir="ltr">{{teacher.teacherSubject}}</code></td>
                  <td>{{number(teacher.weeklyScheduledSlots)}}</td><td>{{number(teacher.weeklyScheduledMinutes)}}</td>
                  <td>{{number(teacher.onlineSessionsAttended)}}</td><td><strong>{{decimalMinutes(teacher.onlineConnectedMinutes)}}</strong></td></tr>
              }
            </tbody></table></div>
            <p class="metric-note">برنامه هفتگی، snapshot تنظیمات فعلی است و تاریخچه تغییر برنامه را نشان نمی‌دهد؛ بنابراین به بازه انتخابی محدود نیست. دو ستون کلاس آنلاین فقط جلسه پایان‌یافته‌ای را می‌شمارند که برای معلم رکورد مشارکت با نقش TEACHER ثبت شده باشد؛ سازنده جلسه به‌تنهایی به‌عنوان مدرس در نظر گرفته نشده است. این شاخص‌ها حجم برنامه و اتصال ثبت‌شده را توصیف می‌کنند، نه کیفیت تدریس یا عملکرد آموزشی معلم. شناسه فنی معلم برای تفکیک رکوردها نمایش داده می‌شود.</p>
          </section>
        } @else if(teacherOperationsLoaded()){
          <section class="panel table-panel performance-panel" dir="rtl"><div class="empty"><strong>داده عملیاتی برای معلمان وجود ندارد</strong><p>پس از تعریف اعضای معلم، برنامه هفتگی یا مشارکت آنلاین ثبت‌شده، گزارش نمایش داده می‌شود.</p></div></section>
        }

        <section class="panel chart-panel" dir="rtl">
          <div class="panel-heading"><div><h2>توزیع رویدادها بر اساس نوع</h2><p>تعداد رویدادهای دریافت‌شده در بازه انتخابی</p></div><span class="period">{{fromDate()}} تا {{toDate()}}</span></div>
          @if(report.eventsByType.length){
            <div class="bars">
              @for(metric of sortedMetrics();track metric.eventType){
                <div class="bar-row">
                  <div class="bar-label"><strong>{{eventLabel(metric.eventType)}}</strong><span>{{number(metric.count)}}</span></div>
                  <div class="bar-track" role="progressbar" [attr.aria-valuenow]="metric.count" [attr.aria-valuemin]="0" [attr.aria-valuemax]="report.totalEvents" [attr.aria-label]="eventLabel(metric.eventType)+' '+number(metric.count)">
                    <span class="bar-fill" [style.width.%]="barWidth(metric.count,report.eventsByType)"></span>
                  </div>
                  <small class="bar-code">{{metric.eventType}}</small>
                </div>
              }
            </div>
          } @else {<div class="empty"><span>◈</span><strong>رویدادی در این بازه ثبت نشده است</strong><p>بازه زمانی دیگری را انتخاب کنید یا پس از ثبت رویدادهای جدید دوباره گزارش بگیرید.</p></div>}
        </section>

        <section class="panel table-panel" dir="rtl">
          <div class="panel-heading"><div><h2>جزئیات رویدادها</h2><p>آمار تجمیعی به تفکیک نوع رویداد</p></div><span class="record-count">{{number(report.eventsByType.length)}} ردیف</span></div>
          @if(report.eventsByType.length){
            <div class="table-scroll"><table><thead><tr><th>نوع رویداد</th><th>شناسه فنی</th><th>تعداد</th><th>سهم از کل</th></tr></thead><tbody>
              @for(metric of sortedMetrics();track metric.eventType){
                <tr><td>{{eventLabel(metric.eventType)}}</td><td><code>{{metric.eventType}}</code></td><td>{{number(metric.count)}}</td><td>{{percentage(metric.count,report.totalEvents)}}</td></tr>
              }
            </tbody></table></div>
          } @else {<p class="empty-inline">داده‌ای برای نمایش وجود ندارد.</p>}
        </section>
        <p class="footnote" dir="rtl">این گزارش بر اساس زمان دریافت رویداد محاسبه می‌شود و داده هویتی دانش‌آموزان را نمایش نمی‌دهد. شاخص‌های نرخ تکمیل و فعالیت دوره، snapshot فعلی ثبت‌نام‌ها هستند و نباید به‌عنوان وضعیت تاریخی در پایان بازه یا نرخ تکمیل cohort تفسیر شوند. «ثبت‌نام‌های دارای فعالیت» در شاخص رویدادی، تعداد شناسه‌های ثبت‌نام دارای حداقل یک رویداد پیشرفت است، نه تعداد افراد یکتا. میانگین نمره فردی، رتبه‌بندی معلم و درآمد در این نسخه محاسبه نمی‌شوند.</p>
      }
    }
  `,
  styles: [`
    :host{display:block;color:var(--ink,#20243a)}.eyebrow{display:block;color:var(--muted,#8990a5);font-size:10px;margin-bottom:6px}.updated,.period,.record-count{color:var(--muted,#8990a5);font-size:10px}
    .filters{display:flex;align-items:end;gap:12px;flex-wrap:wrap;margin-bottom:16px;padding:16px}.filters label{display:grid;gap:6px;color:#72798e;font-size:10px;min-width:145px}.filters input{height:37px;border:1px solid var(--line,#edf0f5);border-radius:8px;padding:0 10px;background:var(--surface,#fff);color:inherit;min-width:145px}
    .presets{display:flex;gap:5px}.presets .btn{background:var(--surface,#fff);color:#72798e}.presets .btn.selected{background:#eeeaff;border-color:#d8d1ff;color:#594dc4}
    .summary-grid{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:14px;margin-bottom:16px}.education-section{margin:18px 0}.section-heading{margin:0 0 12px}.section-heading h2{font-size:14px;margin:0}.section-heading p{font-size:10px;color:#9298a9;margin:5px 0}.education-grid{grid-template-columns:repeat(3,minmax(0,1fr))}.summary-card{padding:17px 19px;display:grid;gap:7px}.summary-card span{font-size:10px;color:#858b9e}.summary-card strong{font-size:27px;color:#292d42}.summary-card small{font-size:9px;color:#a0a5b3}.summary-card.total{background:linear-gradient(130deg,#f3f0ff,#fff);border-color:#e9e4ff}
    .chart-panel,.table-panel{margin-bottom:16px;padding:19px}.panel-heading{display:flex;align-items:center;justify-content:space-between;gap:12px;margin-bottom:18px}.panel-heading h2{font-size:13px;margin:0}.panel-heading p{font-size:9px;color:#a0a5b3;margin:5px 0 0}.bars{display:grid;gap:17px}.bar-row{display:grid;gap:6px}.bar-label{display:flex;justify-content:space-between;gap:12px;font-size:10px}.bar-label span{font-weight:700;color:#4f46b8;font-variant-numeric:tabular-nums}.bar-track{height:10px;background:#f0eff8;border-radius:20px;overflow:hidden}.bar-fill{display:block;height:100%;border-radius:20px;background:linear-gradient(90deg,#8c80f0,#6256d6);min-width:2px}.bar-code{font-size:9px;color:#9aa0b0;direction:ltr;text-align:right}
    .table-scroll{overflow-x:auto}table{width:100%;border-collapse:collapse;white-space:nowrap}th,td{text-align:right;padding:12px 13px;border-bottom:1px solid var(--line,#edf0f5);font-size:10px}th{background:#fafafe;color:#9298a9;font-weight:600}td{color:#4b5165}code{font-size:9px;color:#6b63b9;direction:ltr;unicode-bidi:plaintext}.empty{padding:38px 12px;text-align:center;display:grid;justify-items:center;gap:8px;color:#9298a9}.empty>span{font-size:30px;color:#aaa2ef}.empty strong{color:#4a5065;font-size:12px}.empty p,.empty-inline{font-size:10px;margin:0}.footnote{font-size:10px;line-height:1.9;color:#9298a9;padding:0 3px}.notice{padding:12px;border-radius:10px;margin-bottom:14px}.error{background:#fff0f0;color:#a12b35}.access-denied{padding:24px}.access-denied h2{font-size:15px}.loading{padding:20px;text-align:center;color:#9298a9}.spinner{display:inline-block;width:14px;height:14px;border:2px solid #e4e0ff;border-top-color:#6558dc;border-radius:50%;vertical-align:middle;animation:spin .8s linear infinite}.btn{border:1px solid #e9ebf2;border-radius:9px;height:37px;padding:0 14px;display:inline-flex;align-items:center;justify-content:center;font-size:10px;font-weight:600;cursor:pointer;background:#fff;color:#626a80}.btn-primary{background:var(--primary,#6558dc);color:white;border-color:var(--primary,#6558dc)}.btn-quiet{margin-inline-start:8px}.btn:disabled{opacity:.55;cursor:not-allowed}.empty-inline{padding:20px;text-align:center;color:#9298a9}.table-panel .panel-heading{margin-bottom:8px}.performance-panel{margin-top:16px}.pass-rate{font-weight:700;color:#277a55}.metric-note{font-size:10px;line-height:1.9;color:#9298a9;margin:12px 0 0}.metric-sub{display:block;color:#9298a9;font-size:10px}
    @keyframes spin{to{transform:rotate(360deg)}}@media(max-width:720px){.summary-grid,.education-grid{grid-template-columns:1fr}.filters{align-items:stretch}.filters label{flex:1}.presets{width:100%}.presets .btn{flex:1}.page-heading{align-items:flex-start;flex-direction:column}.panel-heading{align-items:flex-start;flex-direction:column}}
  `]
})
export class AnalyticsDashboardComponent {
  readonly auth = inject(AuthService);
  private readonly http = inject(HttpClient);
  readonly fromDate = signal(this.dateDaysAgo(29));
  readonly toDate = signal(this.today());
  readonly preset = signal('30');
  readonly summary = signal<AnalyticsSummary | null>(null);
  readonly education = signal<EducationalAnalyticsSummary | null>(null);
  readonly coursePerformance = signal<CoursePerformance[]>([]);
  readonly coursePerformanceLoaded = signal(false);
  readonly enrollmentPerformance = signal<CourseEnrollmentPerformance[]>([]);
  readonly enrollmentPerformanceLoaded = signal(false);
  readonly enrollmentStatusTrends = signal<EnrollmentStatusTrend[]>([]);
  readonly enrollmentStatusTrendsLoaded = signal(false);
  readonly attendancePerformance = signal<CourseAttendancePerformance[]>([]);
  readonly attendancePerformanceLoaded = signal(false);
  readonly classroomOperations = signal<ClassroomOperationalSummary[]>([]);
  readonly classroomOperationsLoaded = signal(false);
  readonly classroomOutcomes = signal<ClassroomOutcomeSummary[]>([]);
  readonly classroomOutcomesLoaded = signal(false);
  readonly teacherOperations = signal<TeacherOperationalSummary[]>([]);
  readonly teacherOperationsLoaded = signal(false);
  readonly loading = signal(false);
  readonly error = signal('');
  readonly loadedAt = signal('');
  readonly sortedMetrics = computed(() => [...(this.summary()?.eventsByType ?? [])].sort((a,b)=>b.count-a.count || a.eventType.localeCompare(b.eventType)));
  readonly dailyAverage = computed(() => {
    const report=this.summary(); if(!report)return 0;
    const days=Math.max(1,Math.ceil((Date.parse(report.to)-Date.parse(report.from))/86400000));
    return Math.round(report.totalEvents/days);
  });

  constructor(){if(this.auth.isAdmin)void this.load();}

  selectPreset(value:'7'|'30'|'90'):void {
    this.preset.set(value);this.toDate.set(this.today());this.fromDate.set(this.dateDaysAgo(Number(value)-1));void this.load();
  }

  async load():Promise<void> {
    if(!this.auth.isAdmin)return;
    const from=this.fromDate(),to=this.toDate();
    if(!from||!to||from>to){this.error.set('بازه زمانی معتبر نیست؛ تاریخ شروع باید قبل از تاریخ پایان باشد.');return;}
    const now=new Date();
    const toInstant=to===this.today()?now.toISOString():new Date(Date.parse(to+'T00:00:00.000Z')+86400000).toISOString();
    const fromInstant=new Date(from+'T00:00:00.000Z').toISOString();
    if(Date.parse(toInstant)<=Date.parse(fromInstant)){this.error.set('بازه زمانی انتخاب‌شده معتبر نیست.');return;}
    this.loading.set(true);this.error.set('');
    try{
      const params=new HttpParams().set('from',fromInstant).set('to',toInstant);
      const [result,learning,performance,enrollments,statusTrends,attendance,classrooms,teachers,outcomes]=await Promise.all([
        firstValueFrom(this.http.get<AnalyticsSummary>('/api/v1/admin/analytics/events',{params})),
        firstValueFrom(this.http.get<EducationalAnalyticsSummary>('/api/v1/admin/analytics/education',{params})),
        firstValueFrom(this.http.get<CoursePerformance[]>('/api/v1/admin/analytics/assessment-performance',{params})),
        firstValueFrom(this.http.get<CourseEnrollmentPerformance[]>('/api/v1/admin/analytics/course-enrollments',{params})),
        firstValueFrom(this.http.get<EnrollmentStatusTrend[]>('/api/v1/admin/analytics/enrollment-status-trends',{params})),
        firstValueFrom(this.http.get<CourseAttendancePerformance[]>('/api/v1/admin/analytics/attendance-performance',{params})),
        firstValueFrom(this.http.get<ClassroomOperationalSummary[]>('/api/v1/admin/analytics/classroom-operations',{params})),
        firstValueFrom(this.http.get<TeacherOperationalSummary[]>('/api/v1/admin/analytics/teacher-operations',{params})),
        firstValueFrom(this.http.get<ClassroomOutcomeSummary[]>('/api/v1/admin/analytics/classroom-outcomes',{params}))
      ]);
      this.summary.set(result);this.education.set(learning);this.coursePerformance.set(performance);this.coursePerformanceLoaded.set(true);
      this.enrollmentPerformance.set(enrollments);this.enrollmentPerformanceLoaded.set(true);
      this.enrollmentStatusTrends.set(statusTrends);this.enrollmentStatusTrendsLoaded.set(true);
      this.attendancePerformance.set(attendance);this.attendancePerformanceLoaded.set(true);
      this.classroomOperations.set(classrooms);this.classroomOperationsLoaded.set(true);
      this.teacherOperations.set(teachers);this.teacherOperationsLoaded.set(true);
      this.classroomOutcomes.set(outcomes);this.classroomOutcomesLoaded.set(true);
      this.loadedAt.set(new Date().toLocaleTimeString('fa-IR'));
    }catch{this.error.set('دریافت گزارش ناموفق بود. اتصال سرویس تحلیل و دسترسی مدیر سامانه را بررسی کنید.');}
    finally{this.loading.set(false);}
  }

  eventLabel(type:string):string {
    const labels:Record<string,string>={
      'course.created':'ایجاد دوره','course.updated':'ویرایش دوره','course.published':'انتشار دوره','course.status.changed':'تغییر وضعیت دوره','course.archived':'بایگانی دوره',
      'lesson.created':'ایجاد درس','lesson.updated':'ویرایش درس','lesson.published':'انتشار درس','lesson.status.changed':'تغییر وضعیت درس','lesson.archived':'بایگانی درس',
      'enrollment.created':'ثبت‌نام در دوره','enrollment.cancelled':'لغو ثبت‌نام','lesson.progress.recorded':'ثبت پیشرفت یادگیری','enrollment.completed':'تکمیل دوره',
      'assessment.created':'ایجاد آزمون','assessment.published':'انتشار آزمون','assessment.archived':'بایگانی آزمون','assessment.attempt.started':'شروع آزمون','assessment.attempt.submitted':'ارسال پاسخ آزمون',
      'invoice.created':'ایجاد صورتحساب','invoice.issued':'صدور صورتحساب','invoice.voided':'ابطال صورتحساب',
      'notification.requested':'درخواست ارسال اعلان','online.session.scheduled':'زمان‌بندی کلاس آنلاین','online.session.started':'شروع کلاس آنلاین','online.session.ended':'پایان کلاس آنلاین','online.breakout.created':'ایجاد اتاق گروهی','online.breakout.assignments.updated':'تغییر اعضای اتاق گروهی'
    };
    return labels[type]??'رویداد سامانه';
  }

  barWidth(count:number,metrics:EventMetric[]):number {const max=Math.max(1,...metrics.map(item=>item.count));return Math.max(1,count/max*100);}
  percentage(count:number,total:number):string{return total?new Intl.NumberFormat('fa-IR',{maximumFractionDigits:1}).format(count/total*100)+'٪':'۰٪';}
  percent(value:number|null):string{return value===null?'—':new Intl.NumberFormat('fa-IR',{maximumFractionDigits:1}).format(value)+'٪';}
  decimalMinutes(value:number):string{return new Intl.NumberFormat('fa-IR',{maximumFractionDigits:1}).format(value);}
  number(value:number):string{return new Intl.NumberFormat('fa-IR').format(value);}
  today():string{return new Date().toISOString().slice(0,10);}
  dateDaysAgo(days:number):string{return new Date(Date.now()-days*86400000).toISOString().slice(0,10);}
}
