import { Routes } from '@angular/router';
import { DashboardComponent } from './pages/dashboard.component';
import { ResourcePageComponent } from './pages/resource-page.component';

export const routes: Routes = [
  { path: '', component: DashboardComponent, title: 'نمای کلی | پروزال' },
  { path: 'courses', component: ResourcePageComponent, data: { key: 'courses' }, title: 'دوره‌ها | پروزال' },
  { path: 'learners', component: ResourcePageComponent, data: { key: 'learners' }, title: 'هنرجویان | پروزال' },
  { path: 'lessons', component: ResourcePageComponent, data: { key: 'lessons' }, title: 'محتوای آموزشی | پروزال' },
  { path: 'enrollments', component: ResourcePageComponent, data: { key: 'enrollments' }, title: 'ثبت‌نام‌ها | پروزال' },
  { path: 'assessments', component: ResourcePageComponent, data: { key: 'assessments' }, title: 'آزمون‌ها | پروزال' },
  { path: 'billing', component: ResourcePageComponent, data: { key: 'billing' }, title: 'مالی | پروزال' },
  { path: 'analytics', component: ResourcePageComponent, data: { key: 'analytics' }, title: 'گزارش‌ها | پروزال' },
  { path: 'notifications', component: ResourcePageComponent, data: { key: 'notifications' }, title: 'اعلان‌ها | پروزال' },
  { path: '**', redirectTo: '' }
];