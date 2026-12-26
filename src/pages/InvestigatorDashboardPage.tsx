import { useState, useEffect, useCallback } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../context/useAuth';
import type { CasePriority, InvestigatorCase } from '../types/investigator';
import type { ScamCategory } from '../types/dashboard';
import {
  fetchAssignedCases,
  mapBackendStatusToFrontend,
  type BackendInvestigatorCaseSummary,
} from '../services/investigatorApi';
import { ApiError } from '../services/apiClient';
import InvestigatorSidebar, { type InvestigatorTab } from '../components/investigator/InvestigatorSidebar';
import InvestigatorHeader from '../components/investigator/InvestigatorHeader';
import AssignedCasesTable from '../components/investigator/AssignedCasesTable';
import CaseDetailModal from '../components/investigator/CaseDetailModal';
import EvidenceReviewSection from '../components/investigator/EvidenceReviewSection';
import InvestigationHistorySection from '../components/investigator/InvestigationHistorySection';
import InvestigatorProfileSection from '../components/investigator/InvestigatorProfileSection';
import FraudIntelligencePage from './FraudIntelligencePage';

function mapPriority(priority?: string | null): CasePriority {
  switch (priority?.trim().toUpperCase()) {
    case 'CRITICAL':
      return 'Critical';
    case 'HIGH':
      return 'High';
    case 'LOW':
      return 'Low';
    default:
      return 'Medium';
  }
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

function mapCategory(category?: string | null): ScamCategory {
  if (category && VALID_CATEGORIES.includes(category as ScamCategory)) {
    return category as ScamCategory;
  }
  return 'Other';
}

function mapBackendCaseToFrontend(
  item: BackendInvestigatorCaseSummary,
  officerLabel: string
): InvestigatorCase {
  return {
    id: String(item.reportId),
    referenceId: item.caseReference,
    assignedInvestigatorId: officerLabel,
    victimName: 'Protected Citizen',
    category: mapCategory(item.scamCategory),
    reportedDate: item.submittedAt ? item.submittedAt.split('T')[0] : item.incidentDate || '',
    amountLost: Number(item.financialLoss ?? 0),
    priority: mapPriority(item.priority),
    status: mapBackendStatusToFrontend(item.status),
    suspectIdentifiers: [],
    platform: item.platform || 'Not specified',
    description: item.description || '',
    assignedOfficer: officerLabel,
    evidenceFiles: [],
    timeline: [],
  };
}

export default function InvestigatorDashboardPage({
  initialTab = 'overview',
}: {
  initialTab?: InvestigatorTab;
}) {
  const { currentUser, logout } = useAuth();
  const navigate = useNavigate();

  // Active navigation tab
  const [activeTab, setActiveTab] = useState<InvestigatorTab>(initialTab);
  const [isMobileSidebarOpen, setIsMobileSidebarOpen] = useState(false);

  useEffect(() => {
    setActiveTab(initialTab);
  }, [initialTab]);

  // Assigned cases loaded from backend
  const [cases, setCases] = useState<InvestigatorCase[]>([]);
  const [isLoadingCases, setIsLoadingCases] = useState<boolean>(true);
  const [casesError, setCasesError] = useState<string | null>(null);

  // Active modal inspection case
  const [inspectedCaseId, setInspectedCaseId] = useState<string | null>(null);

  const investigatorEmail = currentUser?.email ?? null;
  const officerLabel =
    currentUser && 'name' in currentUser
      ? currentUser.name
      : investigatorEmail || 'Assigned Investigator';

  const loadCases = useCallback(async () => {
    if (!investigatorEmail) {
      setCases([]);
      setIsLoadingCases(false);
      setCasesError(null);
      return;
    }

    setCases([]);
    setIsLoadingCases(true);
    setCasesError(null);
    try {
      const data = await fetchAssignedCases();
      setCases(data.map((item) => mapBackendCaseToFrontend(item, officerLabel)));
    } catch (err) {
      const message =
        err instanceof ApiError
          ? err.message
          : 'Failed to load assigned cases. Please try again.';
      setCasesError(message);
    } finally {
      setIsLoadingCases(false);
    }
  }, [investigatorEmail, officerLabel]);

  useEffect(() => {
    setInspectedCaseId(null);
    void loadCases();
  }, [loadCases]);

  const inspectedCase = inspectedCaseId
    ? cases.find((c) => c.id === inspectedCaseId) || null
    : null;

  // Statistics
  const totalAssignedCases = cases.length;
  const pendingReviewCount = cases.filter((c) => c.status === 'Submitted' || c.status === 'Under Review').length;
  const underInvestigationCount = cases.filter((c) => c.status === 'Under Investigation').length;
  const evidenceVerificationCount = cases.filter((c) => c.status === 'Evidence Verification').length;
  const casesResolvedCount = cases.filter((c) => c.status === 'Resolved' || c.status === 'Closed').length;

  // Flattened evidence list count
  const totalEvidenceCount = cases.reduce((acc, c) => acc + c.evidenceFiles.length, 0);

  const handleLogout = () => {
    logout();
    navigate('/login');
  };

  const handleCaseUpdated = (updatedSummary: BackendInvestigatorCaseSummary) => {
    const mapped = mapBackendCaseToFrontend(updatedSummary, officerLabel);
    setCases((prev) => prev.map((c) => (c.id === mapped.id ? mapped : c)));
  };

  return (
    <div className="min-h-screen bg-slate-50 flex flex-col lg:flex-row text-slate-800 font-sans">
      {/* Investigator Sidebar */}
      <InvestigatorSidebar
        activeTab={activeTab}
        onSelectTab={(tab) => {
          setActiveTab(tab);
        }}
        onLogout={handleLogout}
        isOpenMobile={isMobileSidebarOpen}
        onCloseMobile={() => setIsMobileSidebarOpen(false)}
        badgeCounts={{
          assigned: pendingReviewCount,
          evidence: totalEvidenceCount,
        }}
      />

      {/* Main Content Area */}
      <div className="flex-1 flex flex-col min-w-0">
        {/* Header */}
        <InvestigatorHeader
          currentUser={currentUser}
          onOpenMobileMenu={() => setIsMobileSidebarOpen(true)}
          pendingReviewCount={pendingReviewCount}
        />

        {/* Dynamic Workspace Container */}
        <main className="flex-1 p-4 sm:p-6 lg:p-8 max-w-[1400px] w-full mx-auto space-y-6">
          
          {/* Investigator Workspace Banner */}
          <div className="p-3 bg-indigo-50 border border-indigo-200 rounded-xl flex items-center justify-between text-xs text-indigo-950 flex-wrap gap-2">
            <div className="flex items-center space-x-2">
              <span className="w-2 h-2 rounded-full bg-indigo-600 shrink-0"></span>
              <span>
                <strong>Investigator Workspace:</strong> Authenticated as{' '}
                <span className="font-bold">{officerLabel}</span>
                {investigatorEmail ? ` (${investigatorEmail})` : ''}.
              </span>
            </div>
          </div>

          {/* TAB 1: OVERVIEW DASHBOARD */}
          {activeTab === 'overview' && (
            <div className="space-y-6">
              {/* Statistics Cards */}
              <div>
                <h2 className="text-lg font-bold text-slate-900 mb-1">Investigation Unit Statistics</h2>
                <p className="text-xs text-slate-500 mb-4">
                  Real-time caseload metrics across Unit 4 assigned cyber complaints
                </p>

                <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-4">
                  {/* Card 1: Total */}
                  <div className="bg-white p-4 rounded-xl border border-slate-200 shadow-2xs">
                    <span className="text-[10px] font-bold text-slate-400 uppercase tracking-wider block">
                      Total Assigned Cases
                    </span>
                    <p className="text-2xl font-black text-slate-900 font-mono mt-1">{totalAssignedCases}</p>
                    <span className="text-[11px] text-slate-500 mt-1 block">Active desk portfolio</span>
                  </div>

                  {/* Card 2: Pending Review */}
                  <div className="bg-white p-4 rounded-xl border border-amber-200 shadow-2xs bg-amber-50/20">
                    <span className="text-[10px] font-bold text-amber-700 uppercase tracking-wider block">
                      Pending Review
                    </span>
                    <p className="text-2xl font-black text-amber-900 font-mono mt-1">{pendingReviewCount}</p>
                    <span className="text-[11px] text-amber-700 mt-1 block">Awaiting preliminary assessment</span>
                  </div>

                  {/* Card 3: Under Investigation */}
                  <div className="bg-white p-4 rounded-xl border border-indigo-200 shadow-2xs bg-indigo-50/20">
                    <span className="text-[10px] font-bold text-indigo-700 uppercase tracking-wider block">
                      Under Investigation
                    </span>
                    <p className="text-2xl font-black text-indigo-900 font-mono mt-1">{underInvestigationCount}</p>
                    <span className="text-[11px] text-indigo-700 mt-1 block">Forensic analysis in progress</span>
                  </div>

                  {/* Card 4: Evidence Verification */}
                  <div className="bg-white p-4 rounded-xl border border-blue-200 shadow-2xs bg-blue-50/20">
                    <span className="text-[10px] font-bold text-blue-700 uppercase tracking-wider block">
                      Evidence Verification
                    </span>
                    <p className="text-2xl font-black text-blue-900 font-mono mt-1">{evidenceVerificationCount}</p>
                    <span className="text-[11px] text-blue-700 mt-1 block">Bank &amp; ISP notices dispatched</span>
                  </div>

                  {/* Card 5: Resolved */}
                  <div className="bg-white p-4 rounded-xl border border-emerald-200 shadow-2xs bg-emerald-50/20">
                    <span className="text-[10px] font-bold text-emerald-700 uppercase tracking-wider block">
                      Cases Resolved
                    </span>
                    <p className="text-2xl font-black text-emerald-900 font-mono mt-1">{casesResolvedCount}</p>
                    <span className="text-[11px] text-emerald-700 mt-1 block">Funds frozen / refund completed</span>
                  </div>
                </div>
              </div>

              {/* Assigned Cases Table */}
              <AssignedCasesTable
                cases={cases}
                isLoading={isLoadingCases}
                error={casesError}
                onRetry={() => void loadCases()}
                onInspectCase={(c) => setInspectedCaseId(c.id)}
              />
            </div>
          )}

          {/* TAB 2: ASSIGNED CASES */}
          {activeTab === 'assigned-cases' && (
            <div className="space-y-6">
              <AssignedCasesTable
                cases={cases}
                isLoading={isLoadingCases}
                error={casesError}
                onRetry={() => void loadCases()}
                onInspectCase={(c) => setInspectedCaseId(c.id)}
              />
            </div>
          )}

          {/* TAB 3: EVIDENCE REVIEW */}
          {activeTab === 'evidence-review' && (
            <EvidenceReviewSection
              cases={cases}
              onInspectCase={(c) => setInspectedCaseId(c.id)}
            />
          )}

          {/* TAB 4: FRAUD INTELLIGENCE (embedded in Investigator layout) */}
          {activeTab === 'fraud-intelligence' && (
            <FraudIntelligencePage embedded />
          )}

          {/* TAB 5: INVESTIGATION HISTORY */}
          {activeTab === 'history' && (
            <InvestigationHistorySection
              cases={cases}
              onInspectCase={(c) => setInspectedCaseId(c.id)}
            />
          )}

          {/* TAB 6: OFFICER PROFILE */}
          {activeTab === 'profile' && (
            <InvestigatorProfileSection
              currentUser={currentUser}
              assignedCount={totalAssignedCases}
              resolvedCount={casesResolvedCount}
            />
          )}
        </main>
      </div>

      {/* Case Details Inspection Dossier Modal */}
      {inspectedCase && (
        <CaseDetailModal
          caseItem={inspectedCase}
          onClose={() => setInspectedCaseId(null)}
          onCaseUpdated={handleCaseUpdated}
        />
      )}
    </div>
  );
}
