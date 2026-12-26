import { API_BASE_URL, ApiError, apiRequest, getToken } from './apiClient';
import type { InvestigationStatus } from '../types/investigator';

export interface BackendInvestigatorCaseSummary {
  reportId: number;
  caseReference: string;
  scamCategory: string;
  description?: string;
  platform: string;
  incidentDate: string;
  submittedAt: string;
  priority: string;
  status: string;
  updatedAt: string;
  financialLoss: number;
  assignedAt: string;
}

export interface BackendInvestigatorEvidenceMetadata {
  id: number;
  reportId: number;
  caseReference: string;
  originalFilename: string;
  fileType: string;
  fileSize: number;
  uploadedAt: string;
}

export interface BackendActivityLog {
  id: number;
  reportId: number;
  caseReference: string;
  actorUserId: number | null;
  actorRole: string;
  activityType: string;
  description: string;
  createdAt: string;
}

export interface BackendInvestigatorHistoryItem {
  historyId: number;
  reportId: number;
  caseReference: string;
  scamCategory: string;
  status: string;
  actionType: string;
  currentlyAssigned: boolean;
  assignedAt: string;
  notes: string | null;
}

export interface UpdateCaseStatusPayload {
  status: string;
  reason: string;
}

export interface AddNotePayload {
  content: string;
}

export function mapBackendStatusToFrontend(status?: string | null): InvestigationStatus {
  switch (status?.trim().toUpperCase()) {
    case 'SUBMITTED':
      return 'Submitted';
    case 'UNDER_REVIEW':
      return 'Under Review';
    case 'UNDER_INVESTIGATION':
      return 'Under Investigation';
    case 'EVIDENCE_VERIFICATION':
      return 'Evidence Verification';
    case 'RESOLVED':
      return 'Resolved';
    case 'CLOSED':
      return 'Closed';
    default:
      return 'Submitted';
  }
}

export function mapFrontendStatusToBackend(status: InvestigationStatus): string {
  switch (status) {
    case 'Submitted':
      return 'SUBMITTED';
    case 'Under Review':
      return 'UNDER_REVIEW';
    case 'Under Investigation':
      return 'UNDER_INVESTIGATION';
    case 'Evidence Verification':
      return 'EVIDENCE_VERIFICATION';
    case 'Resolved':
      return 'RESOLVED';
    case 'Closed':
      return 'CLOSED';
  }
}

export async function fetchAssignedCases(): Promise<BackendInvestigatorCaseSummary[]> {
  return apiRequest<BackendInvestigatorCaseSummary[]>('/api/investigator/cases');
}

export async function fetchCaseDetail(
  reportId: number | string
): Promise<BackendInvestigatorCaseSummary> {
  return apiRequest<BackendInvestigatorCaseSummary>(
    `/api/investigator/cases/${encodeURIComponent(String(reportId))}`
  );
}

export async function fetchCaseEvidence(
  reportId: number | string
): Promise<BackendInvestigatorEvidenceMetadata[]> {
  return apiRequest<BackendInvestigatorEvidenceMetadata[]>(
    `/api/investigator/cases/${encodeURIComponent(String(reportId))}/evidence`
  );
}

export async function fetchCaseEvidenceBlob(
  reportId: number | string,
  evidenceId: number | string,
  disposition: 'inline' | 'attachment' = 'inline'
): Promise<Blob> {
  const token = getToken();
  const headers = new Headers();
  if (token) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  const url = `${API_BASE_URL}/api/investigator/cases/${encodeURIComponent(
    String(reportId)
  )}/evidence/${encodeURIComponent(String(evidenceId))}/download?disposition=${encodeURIComponent(
    disposition
  )}`;

  const response = await fetch(url, { headers });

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

export async function updateCaseStatus(
  reportId: number | string,
  status: InvestigationStatus | string,
  reason: string
): Promise<BackendInvestigatorCaseSummary> {
  const backendStatus =
    status in
    {
      Submitted: 1,
      'Under Review': 1,
      'Under Investigation': 1,
      'Evidence Verification': 1,
      Resolved: 1,
      Closed: 1,
    }
      ? mapFrontendStatusToBackend(status as InvestigationStatus)
      : status;

  return apiRequest<BackendInvestigatorCaseSummary>(
    `/api/investigator/cases/${encodeURIComponent(String(reportId))}/status`,
    {
      method: 'PATCH',
      body: JSON.stringify({
        status: backendStatus,
        reason: reason.trim(),
      } satisfies UpdateCaseStatusPayload),
    }
  );
}

export async function addCaseNote(
  reportId: number | string,
  content: string
): Promise<BackendActivityLog> {
  return apiRequest<BackendActivityLog>(
    `/api/investigator/cases/${encodeURIComponent(String(reportId))}/notes`,
    {
      method: 'POST',
      body: JSON.stringify({ content } satisfies AddNotePayload),
    }
  );
}

export async function fetchCaseActivity(
  reportId: number | string
): Promise<BackendActivityLog[]> {
  return apiRequest<BackendActivityLog[]>(
    `/api/investigator/cases/${encodeURIComponent(String(reportId))}/activity`
  );
}

export async function fetchInvestigatorHistory(): Promise<BackendInvestigatorHistoryItem[]> {
  return apiRequest<BackendInvestigatorHistoryItem[]>('/api/investigator/history');
}
