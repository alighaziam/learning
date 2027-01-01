import { Routes } from '@angular/router';
import { DashboardComponent } from './pages/dashboard.component';
import { ResourcePageComponent } from './pages/resource-page.component';
import { authGuard } from './core/auth.guard';
import { AccessManagementComponent } from './pages/access-management.component';
import { AcademicManagementComponent } from './pages/academic-management.component';
import { GamesComponent } from './pages/games.component';
import { TutorComponent } from './pages/tutor.component';
import { MyLessonsComponent } from './pages/my-lessons.component';
import { LoginComponent } from './pages/login.component';
import { MyAssessmentsComponent } from './pages/my-assessments.component';
import { HomeworkComponent } from './pages/homework.component';
import { TeacherHomeworkComponent } from './pages/teacher-homework.component';
import { TeacherScheduleComponent } from './pages/teacher-schedule.component';
import { TeacherAttendanceComponent } from './pages/teacher-attendance.component';
import { TeacherGradebookComponent } from './pages/teacher-gradebook.component';
import { MyGradebookComponent } from './pages/my-gradebook.component';
import { MyProgressComponent } from './pages/my-progress.component';
import { MyCertificatesComponent } from './pages/my-certificates.component';
import { EducationalCalendarComponent } from './pages/educational-calendar.component';
import { MyAttendanceComponent } from './pages/my-attendance.component';
import { OnlineClassComponent } from './pages/online-class.component';
import { MyNotificationsComponent } from './pages/my-notifications.component';
import { AnalyticsDashboardComponent } from './pages/analytics-dashboard.component';
import { FamilyLinksComponent } from './pages/family-links.component';
import { GuardianPortalComponent } from './pages/guardian-portal.component';
import { MyProfileComponent } from './pages/my-profile.component';
import { CourseCatalogComponent } from './pages/course-catalog.component';
import { AdminAuditEventsComponent } from './pages/admin-audit-events.component';

const protectedRoutes: Routes = [
  { path: 'my-profile', component: MyProfileComponent, title: 'پروفایل من | پروزال' },
  { path: 'my-lessons', component: MyLessonsComponent, title: 'درس‌های من | پروزال' },
  { path: 'my-assessments', component: MyAssessmentsComponent, title: 'آزمون‌های من | پروزال' },
  { path: 'my-gradebook', component: MyGradebookComponent, title: 'کارنامه من | پروزال' },
  { path: 'my-progress', component: MyProgressComponent, title: 'پیشرفت یادگیری من | پروزال' },
  { path: 'my-certificates', component: MyCertificatesComponent, title: 'گواهی‌های من | پروزال' },
  { path: 'calendar', component: EducationalCalendarComponent, title: 'تقویم آموزشی | پروزال' },
  { path: 'family-links', component: FamilyLinksComponent, title: 'ارتباط والد و هنرجو | پروزال' },
  { path: 'guardian-portal', component: GuardianPortalComponent, title: 'پنل والدین | پروزال' },
  { path: 'my-attendance', component: MyAttendanceComponent, title: 'حضور و غیاب من | پروزال' },
  { path: 'my-notifications', component: MyNotificationsComponent, title: 'اعلان‌های من | پروزال' },
  { path: 'online-class', component: OnlineClassComponent, title: 'کلاس آنلاین | پروزال' },
  { path: 'homework', component: HomeworkComponent, title: 'تکلیف‌ها | پروزال' },
  { path: 'teacher/homework', component: TeacherHomeworkComponent, title: 'کلاس‌ها و تکالیف من | پروزال' },
  { path: 'teacher/attendance', component: TeacherAttendanceComponent, title: 'حضور و غیاب کلاس‌ها | پروزال' },
  { path: 'teacher/gradebook', component: TeacherGradebookComponent, title: 'دفتر نمرات کلاس | پروزال' },
  { path: 'teacher/schedule', component: TeacherScheduleComponent, title: 'برنامه هفتگی من | پروزال' },
  { path: 'academic', component: AcademicManagementComponent, title: 'سال تحصیلی و کلاس‌ها | پروزال' },
  { path: 'games', component: GamesComponent, title: 'شهر بازی | پروزال' },
  { path: 'lesson-studio', loadComponent: () => import('./pages/lesson-studio.component').then(module => module.LessonStudioComponent), title: 'کارگاه آموزش | پروزال' },
  { path: 'tutor', component: TutorComponent, title: 'یار تمرین ریاضی | پروزال' },
  { path: 'access', component: AccessManagementComponent, title: 'کاربران و دسترسی‌ها | پروزال' },
  { path: 'audit-events', component: AdminAuditEventsComponent, title: 'گزارش رویدادهای مدیریتی | پروزال' },
  { path: '', component: DashboardComponent, title: 'نمای کلی | پروزال' },
  { path: 'courses', component: ResourcePageComponent, data: { key: 'courses' }, title: 'دوره‌ها | پروزال' },
  { path: 'learners', component: ResourcePageComponent, data: { key: 'learners' }, title: 'هنرجویان | پروزال' },
  { path: 'lessons', component: ResourcePageComponent, data: { key: 'lessons' }, title: 'محتوای آموزشی | پروزال' },
  { path: 'enrollments', component: ResourcePageComponent, data: { key: 'enrollments' }, title: 'ثبت‌نام‌ها | پروزال' },
  { path: 'assessments', component: ResourcePageComponent, data: { key: 'assessments' }, title: 'آزمون‌ها | پروزال' },
  { path: 'billing', component: ResourcePageComponent, data: { key: 'billing' }, title: 'مالی | پروزال' },
  { path: 'notifications', component: ResourcePageComponent, data: { key: 'notifications' }, title: 'اعلان‌ها | پروزال' },
  { path: 'analytics', component: AnalyticsDashboardComponent, title: 'گزارش‌ها و تحلیل‌ها | پروزال' },
  { path: '**', redirectTo: '' }
];

export const routes: Routes = [{ path: 'login', component: LoginComponent, title: 'ورود | پروزال' }, { path: 'catalog', component: CourseCatalogComponent, title: 'دوره‌های آموزشی | پروزال' }, ...protectedRoutes.map(route =>
  route.redirectTo ? route : { ...route, canActivate: [authGuard] })];
