import React, { useState, useEffect, useCallback, useRef } from 'react';
import type { InvestigatorCase, InvestigationStatus } from '../../types/investigator';
import type { EvidenceFileItem } from '../../types/dashboard';
import { CaseStatusBadge, CasePriorityBadge } from './CaseStatusBadge';
import {
  addCaseNote,
  fetchCaseActivity,
  fetchCaseDetail,
  fetchCaseEvidence,
  fetchCaseEvidenceBlob,
  mapBackendStatusToFrontend,
  updateCaseStatus,
  type BackendActivityLog,
  type BackendInvestigatorCaseSummary,
  type BackendInvestigatorEvidenceMetadata,
} from '../../services/investigatorApi';
import {
  fetchAdminEvidenceBlob,
  fetchAdminReportEvidence,
  type BackendAdminEvidenceMetadata,
} from '../../services/adminApi';
import { ApiError } from '../../services/apiClient';

interface CaseDetailModalProps {
  caseItem: InvestigatorCase;
  onClose: () => void;
  isAdminView?: boolean;
  onCaseUpdated?: (updated: BackendInvestigatorCaseSummary) => void;
  onUpdateStatus?: (caseId: string, newStatus: InvestigationStatus, statusNote: string) => void;
}

function mapEvidenceMetadata(
  ev: BackendAdminEvidenceMetadata | BackendInvestigatorEvidenceMetadata
): EvidenceFileItem {
  return {
    id: String(ev.id),
    name: ev.originalFilename,
    size: Number(ev.fileSize ?? 0),
    type: ev.fileType || 'application/octet-stream',
    selectedAt: ev.uploadedAt ? new Date(ev.uploadedAt).toLocaleString('en-IN') : '',
    reportRef: ev.caseReference,
  };
}

export default function CaseDetailModal({
  caseItem,
  onClose,
  isAdminView = false,
  onCaseUpdated,
  onUpdateStatus,
}: CaseDetailModalProps) {
  const [detail, setDetail] = useState<BackendInvestigatorCaseSummary | null>(null);
  const [selectedStatus, setSelectedStatus] = useState<InvestigationStatus>(caseItem.status);
  const [statusReason, setStatusReason] = useState('');
  const [noteContent, setNoteContent] = useState('');
  const [isUpdating, setIsUpdating] = useState(false);
  const [isAddingNote, setIsAddingNote] = useState(false);
  const [previewFile, setPreviewFile] = useState<EvidenceFileItem | null>(null);
  const [previewObjectUrl, setPreviewObjectUrl] = useState<string | null>(null);
  const [isLoadingPreview, setIsLoadingPreview] = useState(false);
  const [previewError, setPreviewError] = useState<string | null>(null);
  const [downloadingId, setDownloadingId] = useState<string | null>(null);
  const [downloadError, setDownloadError] = useState<string | null>(null);
  const previewUrlRef = useRef<string | null>(null);

  const [evidenceItems, setEvidenceItems] = useState<EvidenceFileItem[]>([]);
  const [isLoadingEvidence, setIsLoadingEvidence] = useState<boolean>(true);
  const [evidenceError, setEvidenceError] = useState<string | null>(null);

  const [statusUpdateMessage, setStatusUpdateMessage] = useState<string | null>(null);
  const [statusUpdateError, setStatusUpdateError] = useState<string | null>(null);
  const [noteMessage, setNoteMessage] = useState<string | null>(null);
  const [noteError, setNoteError] = useState<string | null>(null);
  const [activityLogs, setActivityLogs] = useState<BackendActivityLog[]>([]);
  const [isLoadingDetails, setIsLoadingDetails] = useState(!isAdminView);
  const [detailsError, setDetailsError] = useState<string | null>(null);

  const revokePreviewUrl = useCallback(() => {
    if (previewUrlRef.current) {
      URL.revokeObjectURL(previewUrlRef.current);
      previewUrlRef.current = null;
    }
    setPreviewObjectUrl(null);
  }, []);

  useEffect(() => {
    return () => {
      revokePreviewUrl();
    };
  }, [revokePreviewUrl]);

  const loadEvidence = useCallback(async () => {
    setIsLoadingEvidence(true);
    setEvidenceError(null);
    setDownloadError(null);
    revokePreviewUrl();
    setPreviewFile(null);
    try {
      const items = isAdminView
        ? await fetchAdminReportEvidence(caseItem.id)
        : await fetchCaseEvidence(caseItem.id);
      setEvidenceItems(items.map(mapEvidenceMetadata));
    } catch (err) {
      setEvidenceItems([]);
      setEvidenceError(err instanceof ApiError ? err.message : 'Failed to load evidence metadata.');
    } finally {
      setIsLoadingEvidence(false);
    }
  }, [isAdminView, caseItem.id, revokePreviewUrl]);

  useEffect(() => {
    void loadEvidence();
  }, [loadEvidence]);

  const loadCaseDetails = useCallback(async () => {
    if (isAdminView) {
      setIsLoadingDetails(false);
      return;
    }
    setIsLoadingDetails(true);
    setDetailsError(null);
    try {
      const [caseDetail, activity] = await Promise.all([
        fetchCaseDetail(caseItem.id),
        fetchCaseActivity(caseItem.id),
      ]);
      setDetail(caseDetail);
      setSelectedStatus(mapBackendStatusToFrontend(caseDetail.status));
      setActivityLogs(activity);
    } catch (err) {
      const message =
        err instanceof ApiError ? err.message : 'Failed to load case details and activity.';
      setDetailsError(message);
    } finally {
      setIsLoadingDetails(false);
    }
  }, [caseItem.id, isAdminView]);

  const isImageFile = (type: string, name: string) =>
    type.startsWith('image/') || /\.(png|jpe?g|webp|gif|svg)$/i.test(name);

  const isPdfFile = (type: string, name: string) =>
    type === 'application/pdf' || name.toLowerCase().endsWith('.pdf');

  const fetchEvidenceBlobForView = useCallback(
    async (evidenceId: string, disposition: 'inline' | 'attachment') =>
      isAdminView
        ? fetchAdminEvidenceBlob(caseItem.id, evidenceId, disposition)
        : fetchCaseEvidenceBlob(caseItem.id, evidenceId, disposition),
    [isAdminView, caseItem.id]
  );

  const handleOpenPreview = async (ev: EvidenceFileItem) => {
    revokePreviewUrl();
    setPreviewFile(ev);
    setPreviewError(null);
    if (!isImageFile(ev.type, ev.name) && !isPdfFile(ev.type, ev.name)) {
      return;
    }
    setIsLoadingPreview(true);
    try {
      const blob = await fetchEvidenceBlobForView(ev.id, 'inline');
      const url = URL.createObjectURL(blob);
      previewUrlRef.current = url;
      setPreviewObjectUrl(url);
    } catch (err) {
      setPreviewError(err instanceof ApiError ? err.message : 'Unable to load evidence preview.');
    } finally {
      setIsLoadingPreview(false);
    }
  };

  const handleClosePreview = () => {
    setPreviewFile(null);
    setPreviewError(null);
    revokePreviewUrl();
  };

  const handleDownloadEvidence = async (ev: EvidenceFileItem) => {
    if (downloadingId) return;
    setDownloadingId(ev.id);
    setDownloadError(null);
    try {
      const blob = await fetchEvidenceBlobForView(ev.id, 'attachment');
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.download = ev.name;
      document.body.appendChild(link);
      link.click();
      document.body.removeChild(link);
      URL.revokeObjectURL(url);
    } catch (err) {
      setDownloadError(err instanceof ApiError ? err.message : `Failed to download "${ev.name}".`);
    } finally {
      setDownloadingId(null);
    }
  };

  const displayedEvidence = evidenceItems;

  useEffect(() => {
    void loadCaseDetails();
  }, [loadCaseDetails]);

  const availableStatuses: InvestigationStatus[] = [
    'Under Review',
    'Under Investigation',
    'Evidence Verification',
    'Resolved',
  ];

  const handleApplyStatusChange = async (e: React.FormEvent) => {
    e.preventDefault();
    const currentStatus = detail ? mapBackendStatusToFrontend(detail.status) : caseItem.status;
    if (isUpdating || selectedStatus === currentStatus) return;

    const trimmedReason = statusReason.trim();
    if (!trimmedReason) {
      setStatusUpdateError('Please provide a reason for the status change.');
      setStatusUpdateMessage(null);
      return;
    }
    if (trimmedReason.length > 1000) {
      setStatusUpdateError('Reason for status change must not exceed 1000 characters.');
      setStatusUpdateMessage(null);
      return;
    }

    setIsUpdating(true);
    setStatusUpdateError(null);
    setStatusUpdateMessage(null);
    try {
      if (onCaseUpdated) {
        const updated = await updateCaseStatus(caseItem.id, selectedStatus, trimmedReason);
        setDetail(updated);
        setSelectedStatus(mapBackendStatusToFrontend(updated.status));
        setStatusReason('');
        onCaseUpdated(updated);
        setStatusUpdateMessage(`Investigation status updated to "${selectedStatus}".`);
        const refreshedActivity = await fetchCaseActivity(caseItem.id);
        setActivityLogs(refreshedActivity);
      } else if (onUpdateStatus) {
        onUpdateStatus(caseItem.id, selectedStatus, trimmedReason);
        setStatusReason('');
        setStatusUpdateMessage(`Investigation status updated to "${selectedStatus}".`);
      }
    } catch (err) {
      const message =
        err instanceof ApiError ? err.message : 'Failed to update investigation status.';
      setStatusUpdateError(message);
    } finally {
      setIsUpdating(false);
    }
  };

  const handleAddNoteSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = noteContent.trim();
    if (!trimmed) {
      setNoteError('Please enter an investigation note before submitting.');
      return;
    }
    if (isAddingNote) return;

    setIsAddingNote(true);
    setNoteError(null);
    setNoteMessage(null);
    try {
      await addCaseNote(caseItem.id, trimmed);
      setNoteContent('');
      setNoteMessage('Investigation note added.');
      const refreshedActivity = await fetchCaseActivity(caseItem.id);
      setActivityLogs(refreshedActivity);
    } catch (err) {
      const message =
        err instanceof ApiError ? err.message : 'Failed to add investigation note.';
      setNoteError(message);
    } finally {
      setIsAddingNote(false);
    }
  };

  const formatFileSize = (bytes: number) => {
    if (bytes < 1024) return `${bytes} B`;
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
    return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
  };

  return (
    <div
      role="button"
      tabIndex={0}
      aria-label="Close Case Inspection Dossier"
      className="fixed inset-0 z-50 bg-black/75 backdrop-blur-xs flex items-center justify-center p-3 sm:p-5 cursor-pointer overflow-y-auto"
      onClick={onClose}
      onKeyDown={(e) => {
        if (e.key === 'Escape') onClose();
      }}
    >
      <div
        className="bg-white rounded-2xl max-w-4xl w-full shadow-2xl overflow-hidden relative cursor-auto max-h-[92vh] flex flex-col my-auto border border-slate-200"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Modal Top Header */}
        <div className="p-5 sm:p-6 bg-slate-900 text-white flex items-start justify-between border-b border-slate-800 shrink-0">
          <div>
            <div className="flex items-center space-x-2 text-indigo-400 text-xs font-mono uppercase font-bold tracking-wider mb-1">
              <span>Official Forensic Case Dossier</span>
              <span>•</span>
              <CasePriorityBadge priority={caseItem.priority} />
            </div>
            <h3 className="text-xl sm:text-2xl font-black font-mono text-white tracking-tight flex items-center gap-3">
              {caseItem.referenceId}
              <CaseStatusBadge status={caseItem.status} />
            </h3>
            <p className="text-xs text-slate-400 mt-1">
              Assigned Investigator: <strong className="text-slate-200">{caseItem.assignedOfficer}</strong> • Reported: {caseItem.reportedDate}
            </p>
          </div>

          <button
            type="button"
            onClick={onClose}
            className="w-8 h-8 rounded-lg bg-slate-800 text-slate-400 hover:text-white hover:bg-slate-700 flex items-center justify-center font-bold text-sm transition-colors"
          >
            ✕
          </button>
        </div>

        {/* Modal Scrollable Body */}
        <div className="p-5 sm:p-6 overflow-y-auto space-y-6 text-xs text-slate-700 flex-1">
          {/* Status Update Confirmation Banner */}
          {statusUpdateMessage && (
            <div className="p-3 bg-emerald-50 border border-emerald-200 rounded-xl text-emerald-800 text-xs font-semibold flex items-center gap-2">
              <span className="w-2 h-2 rounded-full bg-emerald-600"></span>
              <span>{statusUpdateMessage}</span>
            </div>
          )}

          {/* Key Incident Metadata Grid */}
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 p-4 bg-slate-50 rounded-xl border border-slate-200/80">
            <div>
              <span className="text-[10px] text-slate-500 font-bold uppercase tracking-wider block">Victim Pseudonym</span>
              <p className="font-semibold text-slate-900 text-xs sm:text-sm mt-0.5">{caseItem.victimName}</p>
            </div>
            <div>
              <span className="text-[10px] text-slate-500 font-bold uppercase tracking-wider block">Scam Category</span>
              <p className="font-semibold text-indigo-700 text-xs sm:text-sm mt-0.5">{caseItem.category}</p>
            </div>
            <div>
              <span className="text-[10px] text-slate-500 font-bold uppercase tracking-wider block">Financial Loss (INR)</span>
              <p className="font-extrabold text-slate-900 text-sm sm:text-base mt-0.5">
                ₹{caseItem.amountLost.toLocaleString('en-IN')}
              </p>
            </div>
            <div>
              <span className="text-[10px] text-slate-500 font-bold uppercase tracking-wider block">Platform / Medium</span>
              <p className="font-semibold text-slate-800 text-xs sm:text-sm mt-0.5">{caseItem.platform}</p>
            </div>
            {caseItem.transactionId && (
              <div className="col-span-2 sm:col-span-4 pt-2 border-t border-slate-200">
                <span className="text-[10px] text-slate-500 font-bold uppercase tracking-wider block">Transaction / UTR Reference</span>
                <p className="font-mono text-slate-800 text-xs mt-0.5 font-bold">{caseItem.transactionId}</p>
              </div>
            )}
          </div>

          {/* Suspect Identifiers List */}
          <div className="p-4 bg-slate-50 rounded-xl border border-slate-200/80 space-y-2">
            <div className="flex items-center justify-between">
              <span className="text-[10px] text-slate-500 font-bold uppercase tracking-wider">
                Reported Suspect Identifiers ({caseItem.suspectIdentifiers.length})
              </span>
              <span className="text-[10px] text-indigo-700 font-semibold bg-indigo-50 px-2 py-0.5 rounded border border-indigo-200">
                Correlated with Intelligence Engine
              </span>
            </div>

            <div className="flex flex-wrap gap-2">
              {caseItem.suspectIdentifiers.map((ident, idx) => (
                <div
                  key={idx}
                  className="inline-flex items-center space-x-1.5 px-3 py-1.5 rounded-lg bg-white border border-slate-200 font-mono text-[11px] shadow-2xs"
                >
                  <span
                    className={`text-[9px] uppercase font-bold px-1.5 py-0.5 rounded ${
                      ident.type === 'upi'
                        ? 'bg-blue-100 text-blue-800'
                        : ident.type === 'phone'
                        ? 'bg-green-100 text-green-800'
                        : ident.type === 'email'
                        ? 'bg-purple-100 text-purple-800'
                        : 'bg-orange-100 text-orange-800'
                    }`}
                  >
                    {ident.type}
                  </span>
                  <span className="text-slate-800 font-bold">{ident.value}</span>
                </div>
              ))}
            </div>
          </div>

          {/* Incident Description */}
          <div>
            <span className="text-[10px] text-slate-500 font-bold uppercase tracking-wider block mb-1">
              Detailed Incident Statement
            </span>
            <div className="p-3.5 bg-slate-50 rounded-xl border border-slate-200 text-slate-700 leading-relaxed font-sans whitespace-pre-wrap">
              {detail?.description || caseItem.description || 'No incident description provided.'}
            </div>
          </div>

          {/* Attached Evidence Files Section */}
          <div>
            <div className="flex items-center justify-between mb-2">
              <span className="text-[10px] text-slate-500 font-bold uppercase tracking-wider">
                Attached Forensic Evidence ({displayedEvidence.length})
              </span>
              <span className="text-[10px] text-slate-400">Click to preview image / document</span>
            </div>

            {downloadError && (
              <div className="mb-2 p-2.5 rounded-lg bg-rose-50 border border-rose-200 text-xs text-rose-700 font-medium">
                {downloadError}
              </div>
            )}

            {isLoadingEvidence ? (
              <div className="p-4 rounded-xl bg-slate-50 border border-slate-200 text-slate-500 text-center flex items-center justify-center space-x-2">
                <div className="w-4 h-4 border-2 border-indigo-600 border-t-transparent rounded-full animate-spin" />
                <span>Loading evidence metadata...</span>
              </div>
            ) : evidenceError ? (
              <div className="p-4 rounded-xl bg-rose-50 border border-rose-200 text-rose-700 text-xs flex items-center justify-between">
                <span>{evidenceError}</span>
                <button
                  type="button"
                  onClick={() => void loadEvidence()}
                  className="px-2.5 py-1 rounded bg-white border border-rose-200 font-semibold hover:bg-rose-100"
                >
                  Retry
                </button>
              </div>
            ) : displayedEvidence.length === 0 ? (
              <div className="p-4 rounded-xl bg-slate-50 border border-slate-200 text-slate-400 text-center">
                No evidence attached.
              </div>
            ) : (
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                {displayedEvidence.map((ev) => (
                  <div
                    key={ev.id}
                    className="p-3 bg-white rounded-xl border border-slate-200 flex items-center justify-between shadow-2xs hover:border-indigo-300 transition-colors"
                  >
                    <div className="flex items-center space-x-3 min-w-0">
                      {ev.previewUrl && ev.type.startsWith('image/') ? (
                        <img
                          src={ev.previewUrl}
                          alt={ev.name}
                          onClick={() => void handleOpenPreview(ev)}
                          className="w-10 h-10 rounded-lg object-cover border border-slate-200 shrink-0 cursor-pointer hover:opacity-80"
                        />
                      ) : (
                        <div
                          onClick={() => void handleOpenPreview(ev)}
                          className="w-10 h-10 rounded-lg bg-indigo-50 text-indigo-700 font-bold text-[10px] font-mono flex items-center justify-center shrink-0 border border-indigo-200 cursor-pointer hover:bg-indigo-100"
                        >
                          {isPdfFile(ev.type, ev.name) ? 'PDF' : isImageFile(ev.type, ev.name) ? 'IMG' : 'DOC'}
                        </div>
                      )}
                      <div className="min-w-0">
                        <p className="font-semibold text-slate-800 text-xs truncate" title={ev.name}>
                          {ev.name}
                        </p>
                        <p className="text-[10px] text-slate-400 font-mono">
                          {formatFileSize(ev.size)} • {ev.selectedAt}
                        </p>
                      </div>
                    </div>

                    <div className="flex items-center space-x-1.5 shrink-0 ml-2">
                      <button
                        type="button"
                        onClick={() => void handleOpenPreview(ev)}
                        className="px-2.5 py-1 text-xs font-semibold text-indigo-700 bg-indigo-50 hover:bg-indigo-100 rounded-lg transition-colors"
                      >
                        Preview
                      </button>
                      <button
                        type="button"
                        disabled={downloadingId === ev.id}
                        onClick={() => void handleDownloadEvidence(ev)}
                        className="px-2.5 py-1 text-xs font-semibold text-slate-700 bg-slate-100 hover:bg-slate-200 disabled:opacity-50 rounded-lg transition-colors"
                      >
                        {downloadingId === ev.id ? '...' : 'Download'}
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Investigation Status Transition Panel (Investigator only) */}
          {!isAdminView && (
          <div className="p-4 bg-indigo-50/50 rounded-xl border border-indigo-200 space-y-3">
            <div className="flex items-center justify-between">
              <span className="text-[11px] font-bold uppercase tracking-wider text-indigo-900">
                Update Case Investigation Stage
              </span>
              <span className="text-[10px] text-indigo-700 font-mono">Current: {caseItem.status}</span>
            </div>

            <form onSubmit={(e) => void handleApplyStatusChange(e)} className="space-y-3">
              {statusUpdateError && (
                <div className="p-2.5 rounded-lg bg-rose-50 border border-rose-200 text-xs text-rose-700 font-medium">
                  {statusUpdateError}
                </div>
              )}
              <div className="flex flex-col sm:flex-row sm:items-end gap-3">
                <div className="flex-1">
                  <label htmlFor="new-status" className="block text-[11px] font-semibold text-slate-700 mb-1">
                    Select New Status
                  </label>
                  <select
                    id="new-status"
                    value={selectedStatus}
                    onChange={(e) => setSelectedStatus(e.target.value as InvestigationStatus)}
                    className="w-full px-3 py-2 bg-white rounded-lg border border-slate-300 font-semibold text-xs focus:outline-none focus:border-indigo-600 focus:ring-1 focus:ring-indigo-100"
                  >
                    {availableStatuses.map((st) => (
                      <option key={st} value={st}>
                        {st}
                      </option>
                    ))}
                  </select>
                </div>

                <button
                  type="submit"
                  disabled={
                    isUpdating ||
                    selectedStatus ===
                      (detail ? mapBackendStatusToFrontend(detail.status) : caseItem.status)
                  }
                  className="px-4 py-2 bg-indigo-600 hover:bg-indigo-700 disabled:opacity-50 text-white rounded-lg text-xs font-bold transition-colors shadow-xs shrink-0"
                >
                  {isUpdating ? 'Saving...' : 'Apply Status Update'}
                </button>
              </div>

              <div>
                <div className="flex items-center justify-between mb-1">
                  <label htmlFor="status-reason" className="block text-[11px] font-semibold text-slate-700">
                    Reason for Status Change <span className="text-rose-600">*</span>
                  </label>
                  <span className="text-[10px] text-slate-400 font-mono">
                    {statusReason.length}/1000
                  </span>
                </div>
                <textarea
                  id="status-reason"
                  rows={2}
                  maxLength={1000}
                  value={statusReason}
                  onChange={(e) => {
                    setStatusReason(e.target.value);
                    if (statusUpdateError) setStatusUpdateError(null);
                  }}
                  placeholder="Provide a clear reason for this status transition (recorded in investigation history)..."
                  className="w-full px-3 py-2 bg-white rounded-lg border border-slate-300 text-xs focus:outline-none focus:border-indigo-600 focus:ring-1 focus:ring-indigo-100 resize-y"
                  required
                />
              </div>
            </form>

            <form onSubmit={(e) => void handleAddNoteSubmit(e)} className="mt-4 pt-4 border-t border-indigo-200/70 space-y-2">
              <label htmlFor="status-note" className="block text-[11px] font-semibold text-slate-700">
                Add Investigation Note
              </label>
              {noteError && (
                <div className="p-2 rounded-lg bg-rose-50 border border-rose-200 text-xs text-rose-700 font-medium">
                  {noteError}
                </div>
              )}
              {noteMessage && (
                <div className="p-2 rounded-lg bg-emerald-50 border border-emerald-200 text-xs text-emerald-800 font-medium">
                  {noteMessage}
                </div>
              )}
              <div className="flex flex-col sm:flex-row gap-2">
                <input
                  id="status-note"
                  type="text"
                  value={noteContent}
                  onChange={(e) => setNoteContent(e.target.value)}
                  placeholder="e.g. Bank freeze requisition sent under Section 91 CrPC"
                  className="flex-1 px-3 py-2 bg-white rounded-lg border border-slate-300 text-xs focus:outline-none focus:border-indigo-600 focus:ring-1 focus:ring-indigo-100"
                />
                <button
                  type="submit"
                  disabled={isAddingNote}
                  className="px-4 py-2 bg-slate-800 hover:bg-slate-900 disabled:opacity-50 text-white rounded-lg text-xs font-bold transition-colors shadow-xs shrink-0"
                >
                  {isAddingNote ? 'Adding...' : 'Add Note'}
                </button>
              </div>
            </form>
          </div>
          )}

          {/* Investigation Chronological Timeline */}
          <div>
            <span className="text-[10px] text-slate-500 font-bold uppercase tracking-wider block mb-2">
              Investigation Chronology &amp; Officer Remarks
            </span>

            {isLoadingDetails ? (
              <p className="text-xs text-slate-500 py-3">Loading case activity...</p>
            ) : detailsError ? (
              <div className="p-3 rounded-lg bg-rose-50 border border-rose-200 text-xs text-rose-700 flex items-center justify-between">
                <span>{detailsError}</span>
                <button
                  type="button"
                  onClick={() => void loadCaseDetails()}
                  className="px-2.5 py-1 rounded bg-white border border-rose-200 font-semibold hover:bg-rose-100"
                >
                  Retry
                </button>
              </div>
            ) : activityLogs.length === 0 ? (
              <p className="text-xs text-slate-400 py-2">No activity logged for this case yet.</p>
            ) : (
              <div className="space-y-3 pl-2 border-l-2 border-indigo-200">
                {activityLogs.map((entry) => {
                  const statusChangeMatch = entry.description.match(
                    /^Investigation status changed from (.+?) to (.+?)\.\s*Reason:\s*([\s\S]+)$/
                  );
                  const actorLabel = entry.actorUserId
                    ? `${entry.actorRole} (ID #${entry.actorUserId})`
                    : entry.actorRole;

                  return (
                    <div key={entry.id} className="relative pl-4">
                      <div className="absolute -left-[21px] top-1 w-3 h-3 rounded-full bg-indigo-600 border-2 border-white"></div>
                      <div className="flex flex-wrap items-center gap-x-2 gap-y-0.5">
                        <span className="font-bold text-slate-900 text-xs">{entry.activityType}</span>
                        <span className="text-[10px] text-indigo-700 font-semibold">{actorLabel}</span>
                        <span className="text-[10px] text-slate-400 font-mono">
                          {new Date(entry.createdAt).toLocaleString('en-IN')}
                        </span>
                      </div>
                      {statusChangeMatch ? (
                        <div className="mt-1 space-y-1 text-xs text-slate-700">
                          <div className="flex flex-wrap items-center gap-1.5">
                            <span className="px-1.5 py-0.5 rounded bg-slate-100 text-slate-700 font-mono text-[10px] font-semibold">
                              {statusChangeMatch[1]}
                            </span>
                            <span className="text-slate-400">→</span>
                            <span className="px-1.5 py-0.5 rounded bg-indigo-50 text-indigo-700 font-mono text-[10px] font-semibold border border-indigo-200">
                              {statusChangeMatch[2]}
                            </span>
                          </div>
                          <p className="text-slate-600">
                            <span className="font-semibold text-slate-800">Reason:</span>{' '}
                            {statusChangeMatch[3]}
                          </p>
                        </div>
                      ) : (
                        <p className="text-slate-600 text-xs mt-0.5">{entry.description}</p>
                      )}
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        </div>

        {/* Modal Bottom Footer */}
        <div className="p-4 bg-slate-50 border-t border-slate-200 flex flex-col sm:flex-row items-center justify-between gap-3 shrink-0">
          <div className="flex items-center space-x-3 w-full sm:w-auto">
            <span className="text-[10px] text-slate-400 font-mono hidden md:inline">
              Dossier ID: {caseItem.id} • Officer: {caseItem.assignedOfficer}
            </span>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="w-full sm:w-auto px-4 py-2 bg-slate-200 hover:bg-slate-300 text-slate-800 rounded-lg text-xs font-bold transition-colors"
          >
            Close Dossier
          </button>
        </div>

        {/* Nested Evidence Preview Modal */}
        {previewFile && (
          <div
            role="button"
            tabIndex={0}
            aria-label="Close evidence preview"
            className="fixed inset-0 z-60 bg-black/80 flex items-center justify-center p-4 cursor-pointer"
            onClick={handleClosePreview}
            onKeyDown={(e) => {
              if (e.key === 'Escape') handleClosePreview();
            }}
          >
            <div
              className="bg-white rounded-2xl max-w-2xl w-full p-4 overflow-hidden relative cursor-auto"
              onClick={(e) => e.stopPropagation()}
            >
              <div className="flex items-center justify-between pb-3 border-b border-slate-200 mb-3">
                <span className="text-xs font-bold text-slate-800 truncate">{previewFile.name}</span>
                <button
                  type="button"
                  onClick={handleClosePreview}
                  className="text-slate-400 hover:text-slate-700 text-sm font-bold"
                >
                  ✕
                </button>
              </div>

              <div className="max-h-[65vh] overflow-auto flex items-center justify-center bg-slate-900 rounded-xl p-2 min-h-[240px]">
                {isLoadingPreview ? (
                  <div className="p-8 text-center text-slate-200 text-xs flex flex-col items-center gap-2">
                    <div className="w-6 h-6 border-2 border-indigo-400 border-t-transparent rounded-full animate-spin" />
                    <span>Loading authenticated preview...</span>
                  </div>
                ) : previewError ? (
                  <div className="p-8 text-center text-rose-300 text-xs space-y-2">
                    <p>{previewError}</p>
                    <button
                      type="button"
                      onClick={() => void handleOpenPreview(previewFile)}
                      className="px-3 py-1 rounded bg-white text-slate-800 font-semibold"
                    >
                      Retry Preview
                    </button>
                  </div>
                ) : previewObjectUrl && isImageFile(previewFile.type, previewFile.name) ? (
                  <img
                    src={previewObjectUrl}
                    alt={previewFile.name}
                    className="max-h-[60vh] max-w-full rounded object-contain"
                  />
                ) : previewObjectUrl && isPdfFile(previewFile.type, previewFile.name) ? (
                  <iframe
                    src={previewObjectUrl}
                    title={previewFile.name}
                    className="w-full h-[60vh] rounded bg-white"
                  />
                ) : (
                  <div className="p-8 text-center text-slate-300">
                    <p className="font-mono text-sm font-bold mb-2">Forensic Document Record</p>
                    <p className="text-xs text-slate-400">{previewFile.name}</p>
                    <p className="text-[11px] text-slate-500 mt-2">
                      In-browser preview is not available for this format. Use Download to inspect locally.
                    </p>
                  </div>
                )}
              </div>

              <div className="pt-3 mt-3 border-t border-slate-200 flex justify-end gap-2">
                <button
                  type="button"
                  disabled={downloadingId === previewFile.id}
                  onClick={() => void handleDownloadEvidence(previewFile)}
                  className="px-4 py-1.5 bg-indigo-600 hover:bg-indigo-700 disabled:opacity-50 text-white rounded-lg text-xs font-bold"
                >
                  {downloadingId === previewFile.id ? 'Downloading...' : 'Download'}
                </button>
                <button
                  type="button"
                  onClick={handleClosePreview}
                  className="px-4 py-1.5 bg-slate-100 hover:bg-slate-200 text-slate-700 rounded-lg text-xs font-semibold"
                >
                  Close
                </button>
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
