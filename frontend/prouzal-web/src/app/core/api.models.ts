export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}

export interface PageQuery {
  page: number;
  size: number;
  sort?: string;
  q?: string;
}

export interface ApiError {
  timestamp?: string;
  status: number;
  code?: string;
  message: string;
  path?: string;
}