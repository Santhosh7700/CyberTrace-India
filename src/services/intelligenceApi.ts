import { apiRequest } from './apiClient';

export interface BackendIntelligenceOverview {
  totalReportsAnalyzed: number;
  totalUniqueIndicators: number;
  totalMatchedIndicators: number;
  totalLinkedReports: number;
}

export interface BackendMatchedIndicator {
  indicatorId: number;
  identifierType: string;
  normalizedValue: string;
  linkedReportCount: number;
  caseReferences: string[];
  scamCategories: string[];
}

export interface BackendPagedResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface BackendLinkedReportSummary {
  reportId: number;
  caseReference: string;
  scamCategory: string;
  status: string;
  submittedAt: string;
  financialLoss: number;
}

export interface BackendIndicatorDetail {
  indicatorId: number;
  identifierType: string;
  normalizedValue: string;
  linkedReportCount: number;
  scamCategories: string[];
  linkedReports: BackendLinkedReportSummary[];
}

export interface BackendCategoryIntelligence {
  scamCategory: string;
  totalReports: number;
  linkedReports: number;
  matchedIndicatorCount: number;
}

export async function fetchIntelligenceOverview(): Promise<BackendIntelligenceOverview> {
  return apiRequest<BackendIntelligenceOverview>('/api/intelligence/overview');
}

export async function fetchMatchedIndicators(params?: {
  type?: string;
  category?: string;
  page?: number;
  size?: number;
}): Promise<BackendPagedResponse<BackendMatchedIndicator>> {
  const search = new URLSearchParams();
  if (params?.type) search.set('type', params.type);
  if (params?.category) search.set('category', params.category);
  search.set('page', String(params?.page ?? 0));
  search.set('size', String(params?.size ?? 20));
  const query = search.toString();
  return apiRequest<BackendPagedResponse<BackendMatchedIndicator>>(
    `/api/intelligence/indicators${query ? `?${query}` : ''}`
  );
}

export async function fetchIndicatorDetail(
  type: string,
  indicatorId: number | string
): Promise<BackendIndicatorDetail> {
  return apiRequest<BackendIndicatorDetail>(
    `/api/intelligence/indicators/${encodeURIComponent(type)}/${encodeURIComponent(
      String(indicatorId)
    )}`
  );
}

export async function fetchCategoryIntelligence(): Promise<BackendCategoryIntelligence[]> {
  return apiRequest<BackendCategoryIntelligence[]>('/api/intelligence/categories');
}
