import { useState, useMemo, useEffect, useCallback } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../context/useAuth';
import {
  fetchCategoryIntelligence,
  fetchIndicatorDetail,
  fetchIntelligenceOverview,
  fetchMatchedIndicators,
  type BackendCategoryIntelligence,
  type BackendIndicatorDetail,
  type BackendIntelligenceOverview,
  type BackendMatchedIndicator,
} from '../services/intelligenceApi';
import {
  fetchAssignedCases,
  type BackendInvestigatorCaseSummary,
} from '../services/investigatorApi';
import { ApiError } from '../services/apiClient';
import type {
  FraudPattern,
  IndicatorType,
  IntelligenceSummary,
  MatchedIndicator,
  NetworkGraphData,
  SyntheticReport,
} from '../types/intelligence';
import type { ScamCategory } from '../types/dashboard';
import IntelligenceOverviewCards from '../components/intelligence/IntelligenceOverviewCards';
import IndicatorAnalysisSection from '../components/intelligence/IndicatorAnalysisSection';
import type { IndicatorFilter } from '../components/intelligence/IndicatorAnalysisSection';
import PatternDetectionSection from '../components/intelligence/PatternDetectionSection';
import InteractiveNetworkGraph from '../components/intelligence/InteractiveNetworkGraph';
import AnalyticsVisualizations from '../components/intelligence/AnalyticsVisualizations';
import MatchedReportsExplorer from '../components/intelligence/MatchedReportsExplorer';
import CategorySummaryWidget from '../components/intelligence/CategorySummaryWidget';

const MASK_PREF_KEY = 'cybertrace_mask_sensitive';

function getInitialMaskPref(): boolean {
  try {
    const stored = localStorage.getItem(MASK_PREF_KEY);
    if (stored !== null) return stored === 'true';
  } catch {
    // localStorage unavailable — fall through to default
  }
  return true; // default: masked
}

export default function FraudIntelligencePage({
  embedded = false,
}: {
  embedded?: boolean;
} = {}) {
  const [activeTab, setActiveTab] = useState<'overview' | 'graph' | 'indicators' | 'explorer' | 'analytics'>(
    'overview'
  );

  // ── Shared Mask Sensitive Data preference (persisted to localStorage) ──────
  const [maskSensitive, setMaskSensitive] = useState<boolean>(getInitialMaskPref);

  const handleMaskChange = (checked: boolean) => {
    setMaskSensitive(checked);
    try {
      localStorage.setItem(MASK_PREF_KEY, String(checked));
    } catch {
      // ignore if localStorage is unavailable
    }
  };

  // Legacy cluster filter — set by PatternDetectionSection or category widget
  const [selectedClusterRefs, setSelectedClusterRefs] = useState<string[] | undefined>(undefined);

  // Precise indicator filter — set by IndicatorAnalysisSection "View X Cases" button
  const [activeIndicatorFilter, setActiveIndicatorFilter] = useState<IndicatorFilter | undefined>(undefined);

  const [selectedCategoryFilter, setSelectedCategoryFilter] = useState<string>('ALL');

  const { currentUser } = useAuth();
  const userEmail = currentUser?.email ?? null;

  const [overview, setOverview] = useState<BackendIntelligenceOverview | null>(null);
  const [assignedCases, setAssignedCases] = useState<BackendInvestigatorCaseSummary[]>([]);
  const [matchedIndicators, setMatchedIndicators] = useState<BackendMatchedIndicator[]>([]);
  const [indicatorDetails, setIndicatorDetails] = useState<BackendIndicatorDetail[]>([]);
  const [categories, setCategories] = useState<BackendCategoryIntelligence[]>([]);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [error, setError] = useState<string | null>(null);

  const loadIntelligence = useCallback(async () => {
    if (!userEmail) {
      setOverview(null);
      setAssignedCases([]);
      setMatchedIndicators([]);
      setIndicatorDetails([]);
      setCategories([]);
      setIsLoading(false);
      setError(null);
      return;
    }

    setIsLoading(true);
    setError(null);
    try {
      const [assigned, ov, indPage, cats] = await Promise.all([
        fetchAssignedCases(),
        fetchIntelligenceOverview(),
        fetchMatchedIndicators({ page: 0, size: 50 }),
        fetchCategoryIntelligence(),
      ]);
      const indicatorsList = indPage.content || [];
      setAssignedCases(assigned || []);
      setOverview(ov);
      setMatchedIndicators(indicatorsList);
      setCategories(cats || []);

      if (indicatorsList.length > 0) {
        const details = await Promise.all(
          indicatorsList.map((ind) =>
            fetchIndicatorDetail(ind.identifierType, ind.indicatorId)
          )
        );
        setIndicatorDetails(details);
      } else {
        setIndicatorDetails([]);
      }
    } catch (err) {
      const message =
        err instanceof ApiError ? err.message : 'Failed to load fraud intelligence data.';
      setError(message);
    } finally {
      setIsLoading(false);
    }
  }, [userEmail]);

  useEffect(() => {
    void loadIntelligence();
  }, [loadIntelligence]);

  // Merge ALL assigned cases (matched + isolated) with real backend indicator details
  const analysisResult = useMemo(() => {
    const reportsById = new Map<string, SyntheticReport>();

    for (const c of assignedCases) {
      const key = String(c.reportId);
      reportsById.set(key, {
        id: key,
        referenceId: c.caseReference,
        victimName: 'Protected Citizen',
        category: c.scamCategory as ScamCategory,
        reportedDate: c.submittedAt ? c.submittedAt.split('T')[0] : c.incidentDate || '',
        amountLost: Number(c.financialLoss ?? 0),
        suspectIdentifiers: [],
        platform: c.platform || '',
        description: c.description || '',
      });
    }

    for (const detail of indicatorDetails) {
      const lowerType = detail.identifierType.toLowerCase() as IndicatorType;
      for (const lr of detail.linkedReports || []) {
        const key = String(lr.reportId);
        let rep = reportsById.get(key);
        if (!rep) {
          rep = {
            id: key,
            referenceId: lr.caseReference,
            victimName: 'Protected Citizen',
            category: lr.scamCategory as ScamCategory,
            reportedDate: lr.submittedAt ? lr.submittedAt.split('T')[0] : '',
            amountLost: Number(lr.financialLoss ?? 0),
            suspectIdentifiers: [],
            platform: '',
            description: '',
          };
          reportsById.set(key, rep);
        }
        const alreadyHas = rep.suspectIdentifiers.some(
          (i) => i.type === lowerType && i.normalized === detail.normalizedValue
        );
        if (!alreadyHas) {
          rep.suspectIdentifiers.push({
            type: lowerType,
            value: detail.normalizedValue,
            normalized: detail.normalizedValue,
          });
        }
      }
    }

    const reports: SyntheticReport[] = Array.from(reportsById.values());

    const mappedIndicators: MatchedIndicator[] = matchedIndicators.map((ind) => {
      const lowerType = ind.identifierType.toLowerCase() as IndicatorType;
      const count = ind.linkedReportCount;
      const status: MatchedIndicator['status'] =
        count >= 3 ? 'High Match' : count >= 2 ? 'Medium Match' : 'Isolated';
      const matchedDetail = indicatorDetails.find(
        (d) =>
          d.indicatorId === ind.indicatorId &&
          d.identifierType.toUpperCase() === ind.identifierType.toUpperCase()
      );
      const detailDates = matchedDetail?.linkedReports
        .map((r) => (r.submittedAt ? r.submittedAt.split('T')[0] : ''))
        .filter(Boolean)
        .sort();
      const numericReportIds = matchedDetail
        ? matchedDetail.linkedReports.map((r) => String(r.reportId))
        : [];
      return {
        type: lowerType,
        value: ind.normalizedValue,
        displayValue: ind.normalizedValue,
        count,
        reportIds: numericReportIds,
        reportRefs: ind.caseReferences || [],
        categories: (ind.scamCategories || []) as ScamCategory[],
        firstReportedDate: detailDates && detailDates.length > 0 ? detailDates[0] : '',
        lastReportedDate:
          detailDates && detailDates.length > 0 ? detailDates[detailDates.length - 1] : '',
        status,
      };
    });

    const summary: IntelligenceSummary = {
      totalReports: overview?.totalReportsAnalyzed ?? 0,
      uniqueUpis: mappedIndicators.filter((i) => i.type === 'upi').length,
      repeatedPhones: mappedIndicators.filter((i) => i.type === 'phone').length,
      suspiciousUrls: mappedIndicators.filter((i) => i.type === 'url').length,
      patternsCount: overview?.totalMatchedIndicators ?? mappedIndicators.length,
      requiresReviewCount: overview?.totalLinkedReports ?? 0,
    };

    const patterns: FraudPattern[] = mappedIndicators.map((ind, idx) => {
      const linked = reports.filter((r) => ind.reportRefs.includes(r.referenceId));
      const totalFinancialLoss = linked.reduce((acc, r) => acc + Number(r.amountLost ?? 0), 0);
      return {
        id: `pat-${idx}`,
        title: `Repeated ${ind.type.toUpperCase()} Indicator`,
        type: ind.type,
        indicatorValue: ind.value,
        connectedReportsCount: ind.count,
        reportRefs: ind.reportRefs,
        categories: ind.categories,
        totalFinancialLoss,
        firstReportedDate: ind.firstReportedDate,
        lastReportedDate: ind.lastReportedDate,
        summary: `Linked across ${ind.count} distinct citizen reports.`,
        riskScore: ind.count >= 3 ? 'High' : 'Medium',
      };
    });

    const matchedReportIdSet = new Set<string>(
      mappedIndicators.flatMap((ind) => ind.reportIds)
    );
    const matchedReports = reports.filter((r) => matchedReportIdSet.has(r.id));

    const graph: NetworkGraphData = { nodes: [], edges: [] };

    return {
      summary,
      indicators: mappedIndicators,
      matchedIndicators: mappedIndicators,
      patterns,
      graph,
      reports,
      matchedReports,
    };
  }, [assignedCases, overview, matchedIndicators, indicatorDetails]);

  /** Called by PatternDetectionSection "View Pattern" button */
  const handleSelectCluster = (refs: string[]) => {
    setActiveIndicatorFilter(undefined); // clear precise filter
    setSelectedClusterRefs(refs);
    setActiveTab('explorer');
  };

  /** Called by IndicatorAnalysisSection "View X Cases" button — passes full indicator context */
  const handleSelectIndicatorFilter = (filter: IndicatorFilter) => {
    setSelectedClusterRefs(undefined);  // clear legacy cluster filter
    setActiveIndicatorFilter(filter);
    setActiveTab('explorer');
  };

  const handleCategoryWidgetSelect = (category: string) => {
    setSelectedCategoryFilter(category);
    setActiveIndicatorFilter(undefined);
    if (category !== 'ALL') {
      const matchingRefs = analysisResult.reports
        .filter((r) => r.category === category)
        .map((r) => r.referenceId);
      setSelectedClusterRefs(Array.from(new Set(matchingRefs)));
      setActiveTab('explorer');
    } else {
      setSelectedClusterRefs(undefined);
    }
  };

  return (
    <div className={embedded ? 'text-slate-800 font-sans flex flex-col space-y-4' : 'min-h-screen bg-slate-50 text-slate-800 font-sans flex flex-col'}>
      {/* Top Intelligence Navbar (standalone mode only) */}
      {!embedded ? (
        <header className="bg-slate-900 border-b border-slate-800 text-white sticky top-0 z-40 shadow-md">
          <div className="max-w-[1400px] mx-auto px-4 sm:px-6 lg:px-10 flex items-center justify-between h-16">
            {/* Brand & Live Pill */}
            <div className="flex items-center space-x-3">
              <Link to="/" className="flex items-center space-x-2 text-white font-bold text-lg tracking-tight">
                <div className="w-8 h-8 rounded-lg bg-blue-600 flex items-center justify-center text-white">
                  <svg className="w-5 h-5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
                    <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M9 12l2 2 4-4m5.618-4.016A11.955 11.955 0 0112 2.944a11.955 11.955 0 01-8.618 3.04A12.02 12.02 0 003 9c0 5.591 3.824 10.29 9 11.622 5.176-1.332 9-6.03 9-11.622 0-1.042-.133-2.052-.382-3.016z" />
                  </svg>
                </div>
                <span>CyberTrace</span>
              </Link>
              <span className="text-slate-500 text-sm hidden sm:inline">|</span>
              <div className="flex items-center space-x-2">
                <span className="text-xs font-bold text-blue-400 uppercase tracking-wider">Fraud Intelligence Engine</span>
                <span className="text-[10px] font-bold px-2 py-0.5 rounded-full bg-emerald-500/20 text-emerald-300 border border-emerald-500/40">
                  LIVE BACKEND INTELLIGENCE
                </span>
              </div>
            </div>

            {/* Quick Exit to Investigator Portal */}
            <div className="flex items-center space-x-3">
              <label className="flex items-center space-x-2 text-xs font-medium text-slate-300 cursor-pointer select-none">
                <input
                  type="checkbox"
                  checked={maskSensitive}
                  onChange={(e) => handleMaskChange(e.target.checked)}
                  className="rounded text-blue-500 focus:ring-blue-500 w-3.5 h-3.5"
                />
                <span>Mask Sensitive Data</span>
              </label>
              <Link
                to="/investigator"
                className="text-xs font-semibold px-3 py-1.5 rounded-lg bg-indigo-700 text-white hover:bg-indigo-600 transition-colors flex items-center space-x-1"
              >
                <span>← Return to Investigator Console</span>
              </Link>
            </div>
          </div>
        </header>
      ) : (
        <div className="bg-white rounded-xl border border-slate-200 px-4 py-3 flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center space-x-2">
            <span className="text-sm font-bold text-slate-900">Fraud Intelligence Engine</span>
            <span className="text-[10px] font-bold px-2 py-0.5 rounded-full bg-emerald-50 text-emerald-700 border border-emerald-200">
              LIVE BACKEND INTELLIGENCE
            </span>
          </div>
          <label className="flex items-center space-x-2 text-xs font-medium text-slate-600 cursor-pointer select-none">
            <input
              type="checkbox"
              checked={maskSensitive}
              onChange={(e) => handleMaskChange(e.target.checked)}
              className="rounded text-blue-600 focus:ring-blue-500 w-3.5 h-3.5"
            />
            <span>Mask Sensitive Data</span>
          </label>
        </div>
      )}

      {/* Intelligence Advisory */}
      <div className="bg-blue-900/90 text-blue-100 text-xs px-4 py-2 border-b border-blue-800 text-center rounded-lg">
        <strong>Investigative Intelligence Notice:</strong> Cross-incident indicator matching across {overview?.totalReportsAnalyzed ?? 0} analyzed reports ({categories.length} categories). Matching indicators provide investigative leads and do not constitute legal proof of culpability.
      </div>
      {!isLoading && !error && assignedCases.length === 0 && (
        <div className="bg-slate-50 border border-slate-200 rounded-xl px-4 py-3 text-xs text-slate-700">
          <strong>No Assigned Cases Yet:</strong> You currently have no cases assigned. Once cases are assigned to you, their analytics, categories, and any cross-report indicator matches will appear here.
        </div>
      )}
      {!isLoading && !error && assignedCases.length > 0 && matchedIndicators.length === 0 && (
        <div className="bg-amber-50 border border-amber-200 rounded-xl px-4 py-3 text-xs text-amber-900">
          <strong>No Cross-Report Matches Yet:</strong> All {assignedCases.length} assigned case(s) are included in the summary and graph as isolated cases. Cross-incident matching requires the exact same normalized indicator (Phone, UPI, Email, or URL) to appear in at least <strong>two distinct assigned reports</strong>.
        </div>
      )}
      {isLoading && (
        <div className="max-w-[1400px] mx-auto w-full px-4 sm:px-6 lg:px-10 pt-4">
          <div className="bg-white rounded-xl border border-slate-200 p-4 text-xs text-slate-600 flex items-center space-x-2">
            <div className="w-4 h-4 border-2 border-blue-600 border-t-transparent rounded-full animate-spin" />
            <span>Loading live fraud intelligence from backend...</span>
          </div>
        </div>
      )}
      {error && (
        <div className="max-w-[1400px] mx-auto w-full px-4 sm:px-6 lg:px-10 pt-4">
          <div className="bg-rose-50 rounded-xl border border-rose-200 p-4 text-xs text-rose-700 flex items-center justify-between">
            <span>{error}</span>
            <button
              type="button"
              onClick={() => void loadIntelligence()}
              className="px-3 py-1 rounded bg-white border border-rose-200 font-semibold hover:bg-rose-100"
            >
              Retry
            </button>
          </div>
        </div>
      )}

      {/* Navigation Sub-Tabs */}
      <div className="bg-white border-b border-slate-200">
        <div className="max-w-[1400px] mx-auto px-4 sm:px-6 lg:px-10 flex space-x-6 overflow-x-auto">
          {[
            { id: 'overview', label: 'Intelligence Overview & Patterns' },
            { id: 'graph', label: 'Relationship Network Graph' },
            { id: 'indicators', label: 'Indicator Analysis' },
            { id: 'explorer', label: 'Matched Reports Dossier' },
            { id: 'analytics', label: 'Visual Analytics (6 Dimensions)' },
          ].map((tab) => (
            <button
              key={tab.id}
              onClick={() => setActiveTab(tab.id as typeof activeTab)}
              className={`py-3.5 text-xs font-bold border-b-2 whitespace-nowrap transition-colors ${
                activeTab === tab.id
                  ? 'border-blue-700 text-blue-700'
                  : 'border-transparent text-slate-600 hover:text-slate-900'
              }`}
            >
              {tab.label}
              {/* Badge when explorer has an active indicator filter */}
              {tab.id === 'explorer' && activeIndicatorFilter && (
                <span className="ml-1.5 text-[10px] px-1.5 py-0.5 rounded-full bg-indigo-100 text-indigo-800 font-semibold">
                  {activeIndicatorFilter.type.toUpperCase()} filter
                </span>
              )}
            </button>
          ))}
        </div>
      </div>

      {/* Main Workspace Body */}
      <main className="flex-1 p-4 sm:p-6 lg:p-10 max-w-[1400px] w-full mx-auto space-y-8">
        {/* COMPACT CATEGORY SUMMARY WIDGET (Parts 3 & 6) */}
        <CategorySummaryWidget
          reports={analysisResult.reports}
          selectedCategory={selectedCategoryFilter}
          onSelectCategory={handleCategoryWidgetSelect}
        />

        {/* TAB 1: OVERVIEW & DETECTED PATTERNS */}
        {activeTab === 'overview' && (
          <div className="space-y-8">
            <IntelligenceOverviewCards summary={analysisResult.summary} />
            <PatternDetectionSection
              patterns={analysisResult.patterns}
              onSelectPatternReportRefs={handleSelectCluster}
            />

            {/* Embedded interactive network graph preview */}
            <div className="space-y-3">
              <div className="flex items-center justify-between">
                <div>
                  <h3 className="text-base font-bold text-slate-900">Incident Relationship Network Graph</h3>
                  <p className="text-xs text-slate-500">Visual link topology connecting victim complaints to shared indicators</p>
                </div>
                <button
                  onClick={() => setActiveTab('graph')}
                  className="text-xs font-semibold text-blue-700 hover:text-blue-800"
                >
                  Full Graph View →
                </button>
              </div>
              <InteractiveNetworkGraph
                reports={analysisResult.reports}
                matchedIndicators={analysisResult.matchedIndicators}
                onOpenReportDetails={(ref: string) => {
                  setActiveIndicatorFilter(undefined);
                  setSelectedClusterRefs([ref]);
                  setActiveTab('explorer');
                }}
              />
            </div>
          </div>
        )}

        {/* TAB 2: INTERACTIVE NETWORK GRAPH (Full View) */}
        {activeTab === 'graph' && (
          <div className="space-y-4">
            <div>
              <h2 className="text-xl font-bold text-slate-900">Fraud Syndicate & Category Relationship Graph</h2>
              <p className="text-xs text-slate-500 mt-1">
                Deterministic bipartite link analysis: Inspect shared-indicator patterns or category-based incident classifications.
              </p>
            </div>
            <InteractiveNetworkGraph
              reports={analysisResult.reports}
              matchedIndicators={analysisResult.matchedIndicators}
              onOpenReportDetails={(ref: string) => {
                setActiveIndicatorFilter(undefined);
                setSelectedClusterRefs([ref]);
                setActiveTab('explorer');
              }}
            />
          </div>
        )}

        {/* TAB 3: INDICATOR ANALYSIS */}
        {activeTab === 'indicators' && (
          <div className="space-y-6">
            <IndicatorAnalysisSection
              indicators={analysisResult.matchedIndicators}
              onSelectIndicatorFilter={handleSelectIndicatorFilter}
              maskSensitive={maskSensitive}
            />
          </div>
        )}

        {/* TAB 4: MATCHED REPORTS EXPLORER */}
        {activeTab === 'explorer' && (
          <div className="space-y-6">
            <MatchedReportsExplorer
              reports={analysisResult.matchedReports}
              indicators={analysisResult.matchedIndicators}
              selectedRefsFilter={selectedClusterRefs}
              onClearRefsFilter={() => setSelectedClusterRefs(undefined)}
              activeIndicatorFilter={activeIndicatorFilter}
              onClearIndicatorFilter={() => setActiveIndicatorFilter(undefined)}
              maskSensitive={maskSensitive}
            />
          </div>
        )}

        {/* TAB 5: VISUAL ANALYTICS (6 COMPLETE DIMENSIONS) */}
        {activeTab === 'analytics' && (
          <div className="space-y-6">
            <AnalyticsVisualizations
              reports={analysisResult.reports}
              indicators={analysisResult.matchedIndicators}
            />
          </div>
        )}
      </main>
    </div>
  );
}
