import { useState, useEffect, useCallback } from 'react';
import type { InvestigatorCase } from '../../types/investigator';
import { CaseStatusBadge } from './CaseStatusBadge';
import {
  fetchInvestigatorHistory,
  mapBackendStatusToFrontend,
  type BackendInvestigatorHistoryItem,
} from '../../services/investigatorApi';
import { ApiError } from '../../services/apiClient';

interface InvestigationHistorySectionProps {
  cases: InvestigatorCase[];
  onInspectCase: (caseItem: InvestigatorCase) => void;
}

export default function InvestigationHistorySection({
  cases,
  onInspectCase,
}: InvestigationHistorySectionProps) {
  const [historyEntries, setHistoryEntries] = useState<BackendInvestigatorHistoryItem[]>([]);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [error, setError] = useState<string | null>(null);

  const loadHistory = useCallback(async () => {
    setIsLoading(true);
    setError(null);
    try {
      const data = await fetchInvestigatorHistory();
      setHistoryEntries(data);
    } catch (err) {
      const message =
        err instanceof ApiError ? err.message : 'Failed to load investigation history.';
      setError(message);
    } finally {
      setIsLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadHistory();
  }, [loadHistory, cases]);

  return (
    <div className="bg-white rounded-xl border border-slate-200/90 shadow-2xs overflow-hidden">
      <div className="p-5 border-b border-slate-100 flex items-center justify-between">
        <div>
          <div className="flex items-center space-x-2 text-indigo-700 text-xs font-bold uppercase tracking-wider mb-0.5">
            <span className="w-2 h-2 rounded-full bg-indigo-600"></span>
            <span>Audit Trail &amp; Case Progression</span>
          </div>
          <h3 className="text-base font-bold text-slate-900">Investigation Chronological History</h3>
          <p className="text-xs text-slate-500">
            System audit trail documenting state transitions, judicial notices, and investigative notes.
          </p>
        </div>
        <span className="text-xs text-slate-500 font-mono font-semibold">
          {historyEntries.length} logged events
        </span>
      </div>

      <div className="p-6">
        {isLoading ? (
          <div className="py-10 text-center">
            <div className="w-8 h-8 border-2 border-indigo-600 border-t-transparent rounded-full animate-spin mx-auto mb-3" />
            <p className="text-xs font-medium text-slate-500">Loading investigation history...</p>
          </div>
        ) : error ? (
          <div className="py-8 text-center">
            <p className="text-xs font-semibold text-rose-600 mb-3">{error}</p>
            <button
              type="button"
              onClick={() => void loadHistory()}
              className="px-4 py-1.5 rounded-lg bg-indigo-50 text-indigo-700 hover:bg-indigo-100 text-xs font-semibold transition-colors"
            >
              Retry
            </button>
          </div>
        ) : historyEntries.length === 0 ? (
          <div className="py-10 text-center">
            <p className="text-sm font-semibold text-slate-700">No investigation history recorded yet</p>
            <p className="text-xs text-slate-500 mt-1">
              Case assignments and investigation actions will appear here.
            </p>
          </div>
        ) : (
        <div className="space-y-6 relative before:absolute before:inset-0 before:left-5 before:w-0.5 before:bg-slate-200">
          {historyEntries.map((entry) => {
            const matchedCase = cases.find((c) => c.id === String(entry.reportId));
            return (
            <div key={entry.historyId} className="relative flex items-start space-x-4 pl-2">
              {/* Dot Icon */}
              <div className="w-6 h-6 rounded-full bg-white border-2 border-indigo-600 flex items-center justify-center shrink-0 z-10 shadow-xs">
                <span className="w-2 h-2 rounded-full bg-indigo-600"></span>
              </div>

              {/* Event Content */}
              <div className="flex-1 bg-slate-50 p-4 rounded-xl border border-slate-200/80">
                <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-1 mb-1.5">
                  <div className="flex items-center space-x-2">
                    <span className="font-mono font-bold text-indigo-700 text-xs">
                      {entry.caseReference}
                    </span>
                    <CaseStatusBadge status={mapBackendStatusToFrontend(entry.status)} />
                  </div>
                  <div className="flex items-center space-x-2">
                    <span className="text-[11px] font-semibold text-slate-600 bg-slate-200/70 px-2 py-0.5 rounded">
                      {entry.actionType}
                    </span>
                    <span className="text-[11px] text-slate-400 font-mono">
                      {new Date(entry.assignedAt).toLocaleString('en-IN')}
                    </span>
                  </div>
                </div>

                <p className="text-xs text-slate-700 font-medium">
                  {entry.notes || (entry.currentlyAssigned ? 'Currently assigned to your desk.' : 'Previous assignment record.')}
                </p>

                <div className="mt-2 pt-2 border-t border-slate-200/60 flex items-center justify-between text-[11px]">
                  <span className="text-slate-500">
                    Category: <strong className="text-slate-700">{entry.scamCategory}</strong>
                  </span>
                  {matchedCase && (
                    <button
                      type="button"
                      onClick={() => onInspectCase(matchedCase)}
                      className="text-indigo-600 hover:text-indigo-800 font-bold"
                    >
                      Open Case Dossier →
                    </button>
                  )}
                </div>
              </div>
            </div>
            );
          })}
        </div>
        )}
      </div>
    </div>
  );
}
