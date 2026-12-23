import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { PageQuery, PageResponse } from './api.models';

/**
 * Thin HTTP boundary for versioned REST resources.
 * Domain screens depend on DTO contracts, never on backend persistence models.
 */
@Injectable({ providedIn: 'root' })
export class ResourceApiService {
  private readonly http = inject(HttpClient);

  getPage<T>(resourcePath: string, query: PageQuery): Observable<PageResponse<T>> {
    let params = new HttpParams()
      .set('page', query.page)
      .set('size', query.size);
    if (query.sort) params = params.set('sort', query.sort);
    if (query.q?.trim()) params = params.set('q', query.q.trim());
    return this.http.get<PageResponse<T>>(resourcePath, { params });
  }

  getById<T>(resourcePath: string, id: string): Observable<T> {
    return this.http.get<T>(`${resourcePath.replace(/\/$/, '')}/${encodeURIComponent(id)}`);
  }

  create<TRequest, TResponse>(resourcePath: string, body: TRequest): Observable<TResponse> {
    return this.http.post<TResponse>(resourcePath, body);
  }

  update<TRequest, TResponse>(resourcePath: string, id: string, body: TRequest): Observable<TResponse> {
    return this.http.put<TResponse>(`${resourcePath.replace(/\/$/, '')}/${encodeURIComponent(id)}`, body);
  }

  delete(resourcePath: string, id: string): Observable<void> {
    return this.http.delete<void>(`${resourcePath.replace(/\/$/, '')}/${encodeURIComponent(id)}`);
  }
}