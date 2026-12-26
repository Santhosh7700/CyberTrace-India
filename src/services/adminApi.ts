import { API_BASE_URL, ApiError, apiRequest, getToken } from './apiClient';

export interface BackendAdminInvestigator {
  id: number;
  userId: number;
  email: string;
  accountStatus: string;
  cyberId: string;
  badgeNumber: string;
  displayName: string;
  rankTitle: string | null;
  department: string;
  availabilityStatus: string;
  createdAt: string;
  updatedAt: string;
}

export interface CreateInvestigatorPayload {
  email: string;
  password: string;
  cyberId: string;
  badgeNumber: string;
  displayName: string;
  rankTitle?: string;
  department: string;
}

export interface UpdateInvestigatorPayload {
  displayName: string;
  rankTitle?: string;
  department: string;
  availabilityStatus?: string;
}

export interface UpdateInvestigatorStatusPayload {
  accountStatus: 'ACTIVE' | 'INACTIVE' | 'SUSPENDED' | string;
}

export interface BackendCaseAssignment {
  id: number;
  reportId: number;
  caseReference: string;
  investigatorId: number;
  investigatorName: string;
  cyberId: string;
  assignedByAdminId: number;
  assignedAt: string;
  assignmentStatus: string;
}

export interface BackendAdminReportSummary {
  id: number;
  caseReference: string;
  scamCategory: string;
  description: string;
  financialLoss: number;
  transactionId: string | null;
  platform: string;
  incidentDate: string;
  submittedAt: string;
  priority: string;
  status: string;
  updatedAt: string;
  currentAssignment: BackendCaseAssignment | null;
}

export interface AssignCasePayload {
  investigatorId: number;
  notes?: string;
}

export interface BackendAssignmentHistory {
  id: number;
  reportId: number;
  caseReference: string;
  previousInvestigatorId: number | null;
  previousInvestigatorName: string | null;
  newInvestigatorId: number;
  newInvestigatorName: string;
  adminUserId: number;
  actionType: string;
  notes: string | null;
  assignedAt: string;
}

// Investigator Management

export async function fetchInvestigators(): Promise<BackendAdminInvestigator[]> {
  return apiRequest<BackendAdminInvestigator[]>('/api/admin/investigators');
}

export async function fetchInvestigatorById(
  id: number | string
): Promise<BackendAdminInvestigator> {
  return apiRequest<BackendAdminInvestigator>(
    `/api/admin/investigators/${encodeURIComponent(String(id))}`
  );
}

export async function createInvestigator(
  payload: CreateInvestigatorPayload
): Promise<BackendAdminInvestigator> {
  return apiRequest<BackendAdminInvestigator>('/api/admin/investigators', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export async function updateInvestigator(
  id: number | string,
  payload: UpdateInvestigatorPayload
): Promise<BackendAdminInvestigator> {
  return apiRequest<BackendAdminInvestigator>(
    `/api/admin/investigators/${encodeURIComponent(String(id))}`,
    {
      method: 'PUT',
      body: JSON.stringify(payload),
    }
  );
}

export async function updateInvestigatorStatus(
  id: number | string,
  accountStatus: UpdateInvestigatorStatusPayload['accountStatus']
): Promise<BackendAdminInvestigator> {
  return apiRequest<BackendAdminInvestigator>(
    `/api/admin/investigators/${encodeURIComponent(String(id))}/status`,
    {
      method: 'PATCH',
      body: JSON.stringify({ accountStatus } satisfies UpdateInvestigatorStatusPayload),
    }
  );
}

// Reports & Case Allocation

export async function fetchAllAdminReports(): Promise<BackendAdminReportSummary[]> {
  return apiRequest<BackendAdminReportSummary[]>('/api/admin/reports');
}

export async function fetchUnassignedAdminReports(): Promise<BackendAdminReportSummary[]> {
  return apiRequest<BackendAdminReportSummary[]>('/api/admin/reports/unassigned');
}

export async function fetchAssignedAdminReports(): Promise<BackendAdminReportSummary[]> {
  return apiRequest<BackendAdminReportSummary[]>('/api/admin/reports/assigned');
}

export async function fetchAdminReportDetails(
  reportId: number | string
): Promise<BackendAdminReportSummary> {
  return apiRequest<BackendAdminReportSummary>(
    `/api/admin/reports/${encodeURIComponent(String(reportId))}`
  );
}

export async function assignReport(
  reportId: number | string,
  payload: AssignCasePayload
): Promise<BackendCaseAssignment> {
  return apiRequest<BackendCaseAssignment>(
    `/api/admin/reports/${encodeURIComponent(String(reportId))}/assign`,
    {
      method: 'POST',
      body: JSON.stringify(payload),
    }
  );
}

export async function reassignReport(
  reportId: number | string,
  payload: AssignCasePayload
): Promise<BackendCaseAssignment> {
  return apiRequest<BackendCaseAssignment>(
    `/api/admin/reports/${encodeURIComponent(String(reportId))}/reassign`,
    {
      method: 'PUT',
      body: JSON.stringify(payload),
    }
  );
}

export async function fetchReportAssignmentHistory(
  reportId: number | string
): Promise<BackendAssignmentHistory[]> {
  return apiRequest<BackendAssignmentHistory[]>(
    `/api/admin/reports/${encodeURIComponent(String(reportId))}/assignment-history`
  );
}

// Report Evidence (Admin)

export interface BackendAdminEvidenceMetadata {
  id: number;
  reportId: number;
  caseReference: string;
  originalFilename: string;
  fileType: string;
  fileSize: number;
  uploadedAt: string;
}

export async function fetchAdminReportEvidence(
  reportId: number | string
): Promise<BackendAdminEvidenceMetadata[]> {
  return apiRequest<BackendAdminEvidenceMetadata[]>(
    `/api/admin/reports/${encodeURIComponent(String(reportId))}/evidence`
  );
}

export async function fetchAdminEvidenceBlob(
  reportId: number | string,
  evidenceId: number | string,
  disposition: 'inline' | 'attachment' = 'inline'
): Promise<Blob> {
  const token = getToken();
  const headers = new Headers();
  if (token) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  const url = `${API_BASE_URL}/api/admin/reports/${encodeURIComponent(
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
