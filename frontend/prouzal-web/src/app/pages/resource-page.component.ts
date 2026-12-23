import { Component, computed, inject, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';

type ResourceKey = 'courses' | 'learners' | 'lessons' | 'enrollments' | 'assessments' | 'billing' | 'analytics' | 'notifications';
interface ResourceConfig { title: string; subtitle: string; action: string; columns: string[]; rows: string[][]; total: string; }

const RESOURCES: Record<ResourceKey, ResourceConfig> = {
  courses: { title: 'مدیریت دوره‌ها', subtitle: 'دوره‌های آموزشی را ایجاد، ویرایش و مدیریت کنید.', action: 'ایجاد دوره جدید', total: '۴۸ دوره', columns: ['عنوان دوره', 'دسته‌بندی', 'هنرجویان', 'آخرین بروزرسانی', 'وضعیت'], rows: [['جاوااسکریپت از صفر تا پیشرفته','برنامه‌نویسی وب','۸۴۲','امروز','منتشرشده'],['طراحی رابط کاربری با Figma','طراحی محصول','۵۲۶','دیروز','منتشرشده'],['پایتون برای تحلیل داده','داده و هوش مصنوعی','۳۱۸','۲ روز پیش','منتشرشده'],['مبانی پایگاه داده و SQL','مهندسی نرم‌افزار','۱۹۴','۳ روز پیش','پیش‌نویس']] },
  learners: { title: 'مدیریت هنرجویان', subtitle: 'اطلاعات کاربران و وضعیت فعالیت آن‌ها را مدیریت کنید.', action: 'افزودن هنرجو', total: '۲,۸۴۰ هنرجو', columns: ['نام و نام خانوادگی','ایمیل','دوره‌های فعال','تاریخ عضویت','وضعیت'], rows: [['محمد کریمی','m.karimi@example.com','۳','۱۴۰۵/۰۹/۲۸','فعال'],['سارا محمدی','s.mohammadi@example.com','۲','۱۴۰۵/۰۹/۲۷','فعال'],['علی رضایی','a.rezaei@example.com','۱','۱۴۰۵/۰۹/۲۵','فعال'],['نگار احمدی','n.ahmadi@example.com','۴','۱۴۰۵/۰۹/۲۰','تعلیق‌شده']] },
  lessons: { title: 'محتوای آموزشی', subtitle: 'درس‌ها و محتوای هر دوره را سازمان‌دهی کنید.', action: 'ایجاد درس', total: '۳۶۲ درس', columns: ['عنوان درس','دوره','ترتیب','آخرین بروزرسانی','وضعیت'], rows: [['آشنایی با متغیرها','جاوااسکریپت مقدماتی','۰۱','امروز','منتشرشده'],['اصول طراحی بصری','طراحی رابط کاربری','۰۲','دیروز','منتشرشده'],['کار با DataFrame','پایتون برای تحلیل داده','۰۳','۲ روز پیش','پیش‌نویس']] },
  enrollments: { title: 'ثبت‌نام‌های آموزشی', subtitle: 'ثبت‌نام‌ها و میزان پیشرفت یادگیری هنرجویان.', action: 'ثبت‌نام جدید', total: '۳۶۷ ثبت‌نام این ماه', columns: ['هنرجو','دوره','تاریخ ثبت‌نام','پیشرفت','وضعیت'], rows: [['محمد کریمی','مبانی برنامه‌نویسی','۱۴۰۵/۱۰/۰۲','۷۲٪','فعال'],['سارا محمدی','طراحی تجربه کاربری','۱۴۰۵/۱۰/۰۱','۴۸٪','فعال'],['علی رضایی','جاوااسکریپت پیشرفته','۱۴۰۵/۰۹/۳۰','۱۰۰٪','تکمیل‌شده']] },
  assessments: { title: 'مدیریت آزمون‌ها', subtitle: 'آزمون‌ها، تلاش‌ها و نتایج یادگیری را مدیریت کنید.', action: 'ایجاد آزمون', total: '۲۶ آزمون', columns: ['عنوان آزمون','دوره','تعداد سؤال','شرکت‌کنندگان','وضعیت'], rows: [['آزمون فصل اول','جاوااسکریپت مقدماتی','۲۰','۱۸۴','منتشرشده'],['ارزیابی مبانی UX','طراحی رابط کاربری','۱۵','۹۶','منتشرشده'],['آزمون پایانی پایتون','پایتون برای تحلیل داده','۳۰','۰','پیش‌نویس']] },
  billing: { title: 'امور مالی و صورتحساب', subtitle: 'صورتحساب‌ها و وضعیت پرداخت‌ها را مشاهده کنید.', action: 'ایجاد صورتحساب', total: '۱۸۶.۴ میلیون تومان', columns: ['شماره صورتحساب','هنرجو','مبلغ','تاریخ','وضعیت'], rows: [['PR-1405-0084','محمد کریمی','۱,۸۰۰,۰۰۰ تومان','۱۴۰۵/۱۰/۰۲','پرداخت‌شده'],['PR-1405-0083','سارا محمدی','۲,۴۰۰,۰۰۰ تومان','۱۴۰۵/۱۰/۰۱','صادرشده'],['PR-1405-0082','علی رضایی','۱,۲۰۰,۰۰۰ تومان','۱۴۰۵/۰۹/۳۰','باطل‌شده']] },
  analytics: { title: 'گزارش‌ها و تحلیل‌ها', subtitle: 'شاخص‌های کلیدی و رویدادهای پلتفرم را بررسی کنید.', action: 'دریافت گزارش', total: '۱۲,۴۸۰ رویداد', columns: ['نوع رویداد','تعداد','بازه زمانی','آخرین رخداد','وضعیت'], rows: [['ثبت‌نام دوره','۳۶۷','این ماه','۱۰ دقیقه پیش','فعال'],['شروع آزمون','۲۱۴','این ماه','۲۵ دقیقه پیش','فعال'],['پیشرفت درس','۱,۸۴۲','این ماه','۳۵ دقیقه پیش','فعال']] },
  notifications: { title: 'مرکز اعلان‌ها', subtitle: 'درخواست‌ها و وضعیت اعلان‌های کاربران را پیگیری کنید.', action: 'ارسال اعلان', total: '۸۴ اعلان', columns: ['گیرنده','کانال','عنوان','زمان ایجاد','وضعیت'], rows: [['محمد کریمی','درون‌برنامه‌ای','ثبت‌نام شما تأیید شد','۱۰ دقیقه پیش','در انتظار'],['سارا محمدی','ایمیل','درس جدید منتشر شد','۳۵ دقیقه پیش','ارسال‌شده'],['علی رضایی','پیامک','یادآوری آزمون','۱ ساعت پیش','ناموفق']] }
};

@Component({
  selector: 'pz-resource-page',
  standalone: true,
  template: `
    <div class="page-heading">
      <div><div class="eyebrow">مدیریت پروزال</div><h1>{{ config().title }}</h1><p>{{ config().subtitle }}</p></div>
      <div class="heading-actions"><button class="btn btn-quiet">↓ خروجی اکسل</button><button class="btn btn-primary" (click)="showDemoNotice()">＋ {{ config().action }}</button></div>
    </div>
    <section class="panel resource-panel">
      <div class="resource-toolbar">
        <label class="resource-search"><span>⌕</span><input [value]="query()" (input)="query.set($any($event.target).value)" placeholder="جست‌وجو در فهرست..." /></label>
        <div class="toolbar-actions"><button class="btn btn-quiet" (click)="showDemoNotice()">☷ فیلترها</button><button class="btn btn-quiet">↕ مرتب‌سازی</button><span class="record-count">{{ config().total }}</span></div>
      </div>
      <div class="table-scroll"><table><thead><tr>@for (column of config().columns; track column) { <th>{{ column }}</th> }<th>عملیات</th></tr></thead>
      <tbody>
        @for (row of filteredRows(); track $index) {
          <tr>@for (cell of row; track $index) { <td>{{ cell }}</td> }<td><button class="row-action" aria-label="نمایش جزئیات" (click)="showDemoNotice()">•••</button></td></tr>
        } @empty { <tr><td class="empty-state" [attr.colspan]="config().columns.length + 1">موردی مطابق جست‌وجوی شما پیدا نشد.</td></tr> }
      </tbody></table></div>
      <div class="table-pagination"><span>نمایش {{ filteredRows().length }} مورد از {{ config().total }}</span><div><button disabled>→</button><button class="current-page">۱</button><button>۲</button><button>۳</button><button>←</button></div><label>تعداد در صفحه <select><option>۱۰</option><option>۲۰</option><option>۵۰</option></select></label></div>
    </section>
    <div class="demo-note"><span>ⓘ</span> داده‌ها نمایشی هستند. این بخش به API مستقل بک‌اند متصل نشده و عملیات نوشتن تا زمان تعریف قرارداد API غیرفعال است.</div>
    @if (notice()) { <div class="toast" role="status">{{ notice() }}</div> }
  `
})
export class ResourcePageComponent {
  private readonly route = inject(ActivatedRoute);
  readonly query = signal('');
  readonly notice = signal('');
  readonly config = computed(() => RESOURCES[this.route.snapshot.data['key'] as ResourceKey] ?? RESOURCES.courses);
  readonly filteredRows = computed(() => {
    const term = this.query().trim().toLocaleLowerCase('fa');
    return this.config().rows.filter(row => !term || row.join(' ').toLocaleLowerCase('fa').includes(term));
  });
  showDemoNotice(): void {
    this.notice.set('این عملیات در نسخه نمایشی غیرفعال است و پس از اتصال API فعال خواهد شد.');
    window.setTimeout(() => this.notice.set(''), 2800);
  }
}