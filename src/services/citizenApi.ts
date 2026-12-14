import { API_BASE_URL, ApiError, apiRequest, getToken } from './apiClient';
import type {
  EvidenceFileItem,
  ReportStatus,
  ScamCategory,
  ScamReport,
} from '../types/dashboard';
import type { IndicatorType, SuspectIdentifier } from '../types/intelligence';

export interface BackendIdentifierResponse {
  id: number;
  type: string;
  originalValue: string;
  normalizedValue: string;
  createdAt: string;
}

export interface BackendEvidenceMetadataResponse {
  id: number;
  reportId: number;
  caseReference: string;
  originalFilename: string;
  fileType: string;
  fileSize: number;
  uploadedAt: string;
}

export interface BackendScamReportResponse {
  id: number;
  caseReference: string;
  scamCategory: string;
  description: string;
  financialLoss: number;
  transactionId?: string | null;
  platform: string;
  incidentDate: string;
  submittedAt: string;
  priority: string;
  status: string;
  updatedAt: string;
  identifiers?: BackendIdentifierResponse[] | null;
  evidenceFiles?: BackendEvidenceMetadataResponse[] | null;
}

export interface CreateScamReportPayload {
  scamCategory: string;
  description: string;
  financialLoss: number;
  transactionId?: string;
  platform: string;
  incidentDate: string;
  priority?: string;
  identifiers?: Array<{
    type: string;
    value: string;
  }>;
}

const VALID_CATEGORIES: ScamCategory[] = [
  'UPI Fraud',
  'Phishing',
  'Fake Investment',
  'Job Scam',
  'Online Shopping Fraud',
  'Social Media Scam',
  'Other',
];

function mapScamCategory(category: string): ScamCategory {
  if (VALID_CATEGORIES.includes(category as ScamCategory)) {
    return category as ScamCategory;
  }
  return 'Other';
}

function mapReportStatus(status: string): ReportStatus {
  switch (status?.trim().toUpperCase()) {
    case 'SUBMITTED':
      return 'Submitted';
    case 'UNDER_REVIEW':
      return 'Under Review';
    case 'UNDER_INVESTIGATION':
      return 'Under Investigation';
    case 'RESOLVED':
      return 'Resolved';
    default:
      return 'Submitted';
  }
}

function mapIndicatorType(type: string): IndicatorType {
  const lower = type?.trim().toLowerCase();
  if (lower === 'upi' || lower === 'phone' || lower === 'email' || lower === 'url') {
    return lower;
  }
  return 'upi';
}

function formatDateOnly(isoString?: string | null): string {
  if (!isoString) return '';
  return isoString.split('T')[0] || isoString;
}

function formatTimestamp(isoString?: string | null): string {
  if (!isoString) return '';
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return isoString;
  return date.toLocaleString('en-IN', {
    year: 'numeric',
    month: 'short',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function mapBackendEvidence(
  ev: BackendEvidenceMetadataResponse,
  scamCategory?: ScamCategory
): EvidenceFileItem {
  return {
    id: String(ev.id),
    name: ev.originalFilename,
    size: ev.fileSize ?? 0,
    type: ev.fileType || 'application/octet-stream',
    selectedAt: formatTimestamp(ev.uploadedAt),
    reportRef: ev.caseReference,
    scamCategory,
  };
}

export function mapBackendReport(report: BackendScamReportResponse): ScamReport {
  const category = mapScamCategory(report.scamCategory);
  const suspectIdentifiers: SuspectIdentifier[] = (report.identifiers || []).map((ident) => ({
    id: String(ident.id),
    type: mapIndicatorType(ident.type),
    value: ident.originalValue,
    normalized: ident.normalizedValue,
  }));

  const evidenceFiles: EvidenceFileItem[] = (report.evidenceFiles || []).map((ev) =>
    mapBackendEvidence(ev, category)
  );

  return {
    id: String(report.id),
    referenceId: report.caseReference,
    category,
    incidentDate: report.incidentDate,
    reportedDate: formatDateOnly(report.submittedAt),
    amountLost: Number(report.financialLoss ?? 0),
    transactionId: report.transactionId || undefined,
    suspectContact: suspectIdentifiers[0]?.value || '',
    suspectIdentifiers,
    platform: report.platform,
    description: report.description,
    status: mapReportStatus(report.status),
    evidenceFiles,
    statusTimeline: {
      submittedAt: formatTimestamp(report.submittedAt),
    },
  };
}

export async function fetchMyReports(): Promise<ScamReport[]> {
  const reports = await apiRequest<BackendScamReportResponse[]>('/api/citizen/reports');
  return reports.map(mapBackendReport);
}

export async function fetchReportById(reportId: number | string): Promise<ScamReport> {
  const report = await apiRequest<BackendScamReportResponse>(`/api/citizen/reports/${reportId}`);
  return mapBackendReport(report);
}

export async function submitReport(payload: CreateScamReportPayload): Promise<ScamReport> {
  const report = await apiRequest<BackendScamReportResponse>('/api/citizen/reports', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
  return mapBackendReport(report);
}

export async function uploadEvidence(
  reportId: number | string,
  file: File,
  scamCategory?: ScamCategory
): Promise<EvidenceFileItem> {
  const formData = new FormData();
  formData.append('file', file);

  const uploaded = await apiRequest<BackendEvidenceMetadataResponse>(
    `/api/citizen/reports/${reportId}/evidence`,
    {
      method: 'POST',
      body: formData,
    }
  );
  return mapBackendEvidence(uploaded, scamCategory);
}

export async function fetchEvidence(
  reportId: number | string,
  scamCategory?: ScamCategory
): Promise<EvidenceFileItem[]> {
  const items = await apiRequest<BackendEvidenceMetadataResponse[]>(
    `/api/citizen/reports/${reportId}/evidence`
  );
  return items.map((ev) => mapBackendEvidence(ev, scamCategory));
}

export async function fetchEvidenceBlob(
  evidenceId: number | string,
  disposition: 'inline' | 'attachment' = 'inline'
): Promise<Blob> {
  const token = getToken();
  const headers = new Headers();
  if (token) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  const response = await fetch(
    `${API_BASE_URL}/api/citizen/evidence/${evidenceId}/download?disposition=${disposition}`,
    { headers }
  );

  if (!response.ok) {
    let errorMessage = `Failed to download evidence (${response.status})`;
    try {
      const data = await response.json();
      if (data && typeof data.message === 'string' && data.message.trim()) {
        errorMessage = data.message;
      }
    } catch {
      // Response body was not JSON
    }
    throw new ApiError(errorMessage, response.status);
  }

  return response.blob();
}
