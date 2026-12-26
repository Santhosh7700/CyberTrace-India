import { useState, useEffect, useRef, useCallback } from 'react';
import type { InvestigatorCase } from '../../types/investigator';
import type { EvidenceFileItem } from '../../types/dashboard';
import {
  fetchCaseEvidence,
  fetchCaseEvidenceBlob,
  type BackendInvestigatorEvidenceMetadata,
} from '../../services/investigatorApi';
import { ApiError } from '../../services/apiClient';

interface EvidenceReviewSectionProps {
  cases: InvestigatorCase[];
  onInspectCase: (caseItem: InvestigatorCase) => void;
}

interface EvidenceEntry {
  evidence: EvidenceFileItem;
  parentCase: InvestigatorCase;
}

function mapEvidenceMetadata(
  ev: BackendInvestigatorEvidenceMetadata,
  parentCase: InvestigatorCase
): EvidenceFileItem {
  return {
    id: String(ev.id),
    name: ev.originalFilename,
    size: Number(ev.fileSize ?? 0),
    type: ev.fileType || 'application/octet-stream',
    selectedAt: ev.uploadedAt
      ? new Date(ev.uploadedAt).toLocaleString('en-IN')
      : parentCase.reportedDate,
    reportRef: ev.caseReference || parentCase.referenceId,
    scamCategory: parentCase.category,
  };
}

export default function EvidenceReviewSection({ cases, onInspectCase }: EvidenceReviewSectionProps) {
  const [selectedCategory, setSelectedCategory] = useState<string>('ALL');
  const [allEvidenceEntries, setAllEvidenceEntries] = useState<EvidenceEntry[]>([]);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [error, setError] = useState<string | null>(null);

  const [previewFile, setPreviewFile] = useState<{ file: EvidenceFileItem; caseItem: InvestigatorCase } | null>(null);
  const [previewObjectUrl, setPreviewObjectUrl] = useState<string | null>(null);
  const [isLoadingPreview, setIsLoadingPreview] = useState(false);
  const [previewError, setPreviewError] = useState<string | null>(null);
  const [downloadingId, setDownloadingId] = useState<string | null>(null);
  const [downloadError, setDownloadError] = useState<string | null>(null);
  const previewUrlRef = useRef<string | null>(null);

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

  const loadAllEvidence = useCallback(async () => {
    setPreviewFile(null);
    revokePreviewUrl();
    setPreviewError(null);
    setDownloadError(null);

    if (cases.length === 0) {
      setAllEvidenceEntries([]);
      setIsLoading(false);
      setError(null);
      return;
    }

    setIsLoading(true);
    setError(null);
    try {
      const results = await Promise.all(
        cases.map(async (c) => {
          const items = await fetchCaseEvidence(c.id);
          return items.map((ev) => ({
            evidence: mapEvidenceMetadata(ev, c),
            parentCase: c,
          }));
        })
      );
      setAllEvidenceEntries(results.flat());
    } catch (err) {
      const message =
        err instanceof ApiError ? err.message : 'Failed to load evidence metadata.';
      setError(message);
    } finally {
      setIsLoading(false);
    }
  }, [cases, revokePreviewUrl]);

  useEffect(() => {
    void loadAllEvidence();
  }, [loadAllEvidence]);

  const isImageFile = (type: string, name: string) =>
    type.startsWith('image/') || /\.(png|jpe?g|webp|gif|svg)$/i.test(name);

  const isPdfFile = (type: string, name: string) =>
    type === 'application/pdf' || name.toLowerCase().endsWith('.pdf');

  const handleOpenPreview = async (file: EvidenceFileItem, caseItem: InvestigatorCase) => {
    revokePreviewUrl();
    setPreviewFile({ file, caseItem });
    setPreviewError(null);

    if (!isImageFile(file.type, file.name) && !isPdfFile(file.type, file.name)) {
      return;
    }

    setIsLoadingPreview(true);
    try {
      const blob = await fetchCaseEvidenceBlob(caseItem.id, file.id, 'inline');
      const url = URL.createObjectURL(blob);
      previewUrlRef.current = url;
      setPreviewObjectUrl(url);
    } catch (err) {
      const message =
        err instanceof ApiError ? err.message : 'Unable to load authenticated preview.';
      setPreviewError(message);
    } finally {
      setIsLoadingPreview(false);
    }
  };

  const handleClosePreview = () => {
    setPreviewFile(null);
    setPreviewError(null);
    revokePreviewUrl();
  };

  const handleDownload = async (file: EvidenceFileItem, caseItem: InvestigatorCase) => {
    if (downloadingId) return;
    setDownloadingId(file.id);
    setDownloadError(null);
    try {
      const blob = await fetchCaseEvidenceBlob(caseItem.id, file.id, 'attachment');
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.download = file.name;
      document.body.appendChild(link);
      link.click();
      document.body.removeChild(link);
      URL.revokeObjectURL(url);
    } catch (err) {
      const message =
        err instanceof ApiError ? err.message : `Failed to download "${file.name}".`;
      setDownloadError(message);
    } finally {
      setDownloadingId(null);
    }
  };

  const filteredEntries = allEvidenceEntries.filter((item) => {
    if (selectedCategory !== 'ALL' && item.parentCase.category !== selectedCategory) return false;
    return true;
  });

  const formatFileSize = (bytes: number) => {
    if (bytes < 1024) return `${bytes} B`;
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
    return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
  };

  return (
    <div className="space-y-6">
      {/* Header bar */}
      <div className="bg-white rounded-xl border border-slate-200/90 p-5 shadow-2xs flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <div>
          <div className="flex items-center space-x-2 text-indigo-700 text-xs font-bold uppercase tracking-wider mb-0.5">
            <span className="w-2 h-2 rounded-full bg-indigo-600"></span>
            <span>Digital Evidence Custody &amp; Review</span>
          </div>
          <h3 className="text-base font-bold text-slate-900">Forensic Evidence Repository</h3>
          <p className="text-xs text-slate-500">
            Audit attached payment slips, chat transcripts, and phishing captures across assigned complaints.
          </p>
        </div>

        {/* Category filter */}
        <div className="flex items-center space-x-2">
          <span className="text-xs text-slate-500 font-medium">Filter Category:</span>
          <select
            value={selectedCategory}
            onChange={(e) => setSelectedCategory(e.target.value)}
            className="text-xs border border-slate-200 rounded-lg px-3 py-1.5 bg-white focus:outline-none focus:border-indigo-600"
          >
            <option value="ALL">All Scam Types</option>
            <option value="UPI Fraud">UPI Fraud</option>
            <option value="Fake Investment">Fake Investment</option>
            <option value="Phishing">Phishing</option>
            <option value="Job Scam">Job Scam</option>
            <option value="Online Shopping Fraud">Online Shopping Fraud</option>
          </select>
        </div>
      </div>

      {downloadError && (
        <div className="p-3 rounded-lg bg-rose-50 border border-rose-200 text-xs text-rose-700 font-medium">
          {downloadError}
        </div>
      )}

      {/* Grid of Evidence Cards */}
      {isLoading ? (
        <div className="bg-white rounded-xl border border-slate-200 p-12 text-center">
          <div className="w-8 h-8 border-2 border-indigo-600 border-t-transparent rounded-full animate-spin mx-auto mb-3" />
          <p className="text-xs font-medium text-slate-500">Loading forensic evidence metadata...</p>
        </div>
      ) : error ? (
        <div className="bg-white rounded-xl border border-slate-200 p-10 text-center">
          <p className="text-xs font-semibold text-rose-600 mb-3">{error}</p>
          <button
            type="button"
            onClick={() => void loadAllEvidence()}
            className="px-4 py-1.5 rounded-lg bg-indigo-50 text-indigo-700 hover:bg-indigo-100 text-xs font-semibold transition-colors"
          >
            Retry
          </button>
        </div>
      ) : filteredEntries.length === 0 ? (
        <div className="bg-white rounded-xl border border-slate-200 p-12 text-center">
          <p className="text-sm font-semibold text-slate-700">No evidence files found</p>
          <p className="text-xs text-slate-500 mt-1">
            No uploaded evidence matches your assigned cases or selected category filter.
          </p>
        </div>
      ) : (
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
        {filteredEntries.map((item) => {
          const { evidence, parentCase } = item;

          return (
            <div
              key={evidence.id}
              className="bg-white rounded-xl border border-slate-200 p-4 shadow-2xs hover:border-indigo-300 transition-all flex flex-col justify-between"
            >
              <div>
                {/* Top badges */}
                <div className="flex items-center justify-between mb-2.5">
                  <span className="font-mono text-xs font-bold text-indigo-700">{parentCase.referenceId}</span>
                  <span className="text-[10px] font-semibold px-2 py-0.5 rounded bg-slate-100 text-slate-700">
                    {parentCase.category}
                  </span>
                </div>

                {/* Thumbnail / Placeholder */}
                <div
                  onClick={() => void handleOpenPreview(evidence, parentCase)}
                  className="w-full h-36 rounded-lg bg-slate-100 border border-slate-200 flex items-center justify-center cursor-pointer overflow-hidden mb-3 group hover:border-indigo-400"
                >
                  <div className="text-center p-3">
                    <span className="text-xs font-mono font-bold text-indigo-700 block">
                      {isImageFile(evidence.type, evidence.name)
                        ? 'IMAGE EVIDENCE'
                        : isPdfFile(evidence.type, evidence.name)
                        ? 'PDF DOCUMENT'
                        : 'ATTACHMENT'}
                    </span>
                    <span className="text-[11px] text-slate-500 truncate max-w-[200px] block mt-1">
                      {evidence.name}
                    </span>
                  </div>
                </div>

                {/* Evidence Metadata */}
                <div>
                  <p className="font-semibold text-slate-800 text-xs truncate" title={evidence.name}>
                    {evidence.name}
                  </p>
                  <p className="text-[10px] text-slate-400 font-mono mt-0.5">
                    {formatFileSize(evidence.size)} • Lodged {evidence.selectedAt}
                  </p>
                </div>
              </div>

              {/* Action Buttons */}
              <div className="pt-3 mt-3 border-t border-slate-100 flex items-center justify-between gap-2">
                <button
                  type="button"
                  onClick={() => void handleOpenPreview(evidence, parentCase)}
                  className="text-xs font-semibold text-indigo-700 hover:text-indigo-900"
                >
                  Preview
                </button>
                <div className="flex items-center space-x-2">
                  <button
                    type="button"
                    disabled={downloadingId === evidence.id}
                    onClick={() => void handleDownload(evidence, parentCase)}
                    className="px-2.5 py-1 bg-indigo-50 hover:bg-indigo-100 disabled:opacity-50 text-indigo-700 rounded text-xs font-semibold transition-colors"
                  >
                    {downloadingId === evidence.id ? '...' : 'Download'}
                  </button>
                  <button
                    type="button"
                    onClick={() => onInspectCase(parentCase)}
                    className="px-2.5 py-1 bg-slate-100 hover:bg-slate-200 text-slate-700 rounded text-xs font-semibold transition-colors"
                  >
                    View Case
                  </button>
                </div>
              </div>
            </div>
          );
        })}
      </div>
      )}

      {/* Preview Modal */}
      {previewFile && (
        <div
          role="button"
          tabIndex={0}
          aria-label="Close evidence preview"
          className="fixed inset-0 z-50 bg-black/80 flex items-center justify-center p-4 cursor-pointer"
          onClick={handleClosePreview}
          onKeyDown={(e) => {
            if (e.key === 'Escape') handleClosePreview();
          }}
        >
          <div
            className="bg-white rounded-2xl max-w-3xl w-full p-4 overflow-hidden relative cursor-auto flex flex-col max-h-[90vh]"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between pb-3 border-b border-slate-200 mb-3">
              <div>
                <span className="text-xs font-mono font-bold text-indigo-700">
                  {previewFile.caseItem.referenceId}
                </span>
                <h4 className="text-xs font-bold text-slate-800 truncate">{previewFile.file.name}</h4>
              </div>
              <button
                type="button"
                onClick={handleClosePreview}
                className="text-slate-400 hover:text-slate-700 text-sm font-bold"
              >
                ✕
              </button>
            </div>

            <div className="flex-1 overflow-auto flex items-center justify-center bg-slate-50 rounded-xl p-2 min-h-[300px]">
              {isLoadingPreview ? (
                <div className="text-center p-8">
                  <div className="w-8 h-8 border-2 border-indigo-600 border-t-transparent rounded-full animate-spin mx-auto mb-3" />
                  <p className="text-xs font-medium text-slate-500">Loading authenticated preview...</p>
                </div>
              ) : previewError ? (
                <div className="text-center p-8">
                  <p className="text-sm font-semibold text-rose-600 mb-2">Preview failed</p>
                  <p className="text-xs text-slate-500 mb-3">{previewError}</p>
                  <button
                    type="button"
                    onClick={() => void handleOpenPreview(previewFile.file, previewFile.caseItem)}
                    className="px-4 py-1.5 rounded-lg bg-indigo-50 text-indigo-700 hover:bg-indigo-100 text-xs font-semibold"
                  >
                    Retry Preview
                  </button>
                </div>
              ) : isImageFile(previewFile.file.type, previewFile.file.name) && previewObjectUrl ? (
                <img
                  src={previewObjectUrl}
                  alt={previewFile.file.name}
                  className="max-h-[60vh] max-w-full rounded object-contain"
                />
              ) : isPdfFile(previewFile.file.type, previewFile.file.name) && previewObjectUrl ? (
                <iframe
                  src={previewObjectUrl}
                  title={previewFile.file.name}
                  className="w-full h-[60vh] rounded border border-slate-300 bg-white"
                />
              ) : (
                <div className="p-8 text-center text-slate-500">
                  <p className="font-mono text-sm font-bold text-slate-800 mb-1">Preview Unavailable</p>
                  <p className="text-xs text-slate-500">
                    In-browser preview is not supported for ({previewFile.file.type}). Use Download to inspect locally.
                  </p>
                </div>
              )}
            </div>

            <div className="pt-3 mt-3 border-t border-slate-200 flex justify-end space-x-2">
              <button
                type="button"
                disabled={downloadingId === previewFile.file.id}
                onClick={() => void handleDownload(previewFile.file, previewFile.caseItem)}
                className="px-4 py-1.5 bg-indigo-600 hover:bg-indigo-700 disabled:opacity-50 text-white rounded-lg text-xs font-bold"
              >
                {downloadingId === previewFile.file.id ? 'Downloading...' : 'Download'}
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
  );
}
