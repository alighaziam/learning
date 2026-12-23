import { HttpInterceptorFn } from '@angular/common/http';
import { environment } from '../../environments/environment';

export const apiBaseUrlInterceptor: HttpInterceptorFn = (request, next) => {
  if (/^https?:\/\//i.test(request.url)) return next(request);
  const base = environment.apiBaseUrl.replace(/\/$/, '');
  const path = request.url.startsWith('/') ? request.url : `/${request.url}`;
  return next(request.clone({ url: `${base}${path}` }));
};