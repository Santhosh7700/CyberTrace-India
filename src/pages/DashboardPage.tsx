import { useState, useMemo, useEffect, useCallback } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../context/useAuth';
import { useCaseAllocation } from '../context/useCaseAllocation';
import type { ScamReport } from '../types/dashboard';
import { fetchMyReports } from '../services/citizenApi';
import { ApiError } from '../services/apiClient';
import DashboardSidebar, { type DashboardTab } from '../components/dashboard/DashboardSidebar';
import DashboardHeader from '../components/dashboard/DashboardHeader';
import StatsCard from '../components/dashboard/StatsCard';
import QuickActions from '../components/dashboard/QuickActions';
import RecentReports from '../components/dashboard/RecentReports';
import ReportForm from '../components/dashboard/ReportForm';
import EvidenceManager from '../components/dashboard/EvidenceManager';
import MyReports from '../components/dashboard/MyReports';
import CitizenProfile from '../components/dashboard/CitizenProfile';

export default function DashboardPage() {
  const { currentUser, logout } = useAuth();
  const navigate = useNavigate();
  const { addCitizenReport } = useCaseAllocation();

  // Active navigation tab
  const [activeTab, setActiveTab] = useState<DashboardTab>('dashboard');
  const [isMobileSidebarOpen, setIsMobileSidebarOpen] = useState(false);

  // Reports state loaded from backend
  const [reports, setReports] = useState<ScamReport[]>([]);
  const [isLoadingReports, setIsLoadingReports] = useState<boolean>(true);
  const [reportsError, setReportsError] = useState<string | null>(null);

  // Selected report for timeline / details view
  const [selectedReportForDetails, setSelectedReportForDetails] = useState<ScamReport | null>(null);

  const citizenEmail = currentUser?.email ?? null;

  const loadReports = useCallback(async () => {
    if (!citizenEmail) {
      setReports([]);
      setIsLoadingReports(false);
      setReportsError(null);
      return;
    }

    setReports([]);
    setIsLoadingReports(true);
    setReportsError(null);
    try {
      const data = await fetchMyReports();
      setReports(data);
    } catch (err) {
      const message =
        err instanceof ApiError ? err.message : 'Failed to load your reports. Please try again.';
      setReportsError(message);
    } finally {
      setIsLoadingReports(false);
    }
  }, [citizenEmail]);

  useEffect(() => {
    setSelectedReportForDetails(null);
    void loadReports();
  }, [loadReports]);

  // Dynamic statistics calculations
  const totalReportsCount = reports.length;
  const underReviewCount = reports.filter((r) => r.status === 'Under Review').length;
  const underInvestigationCount = reports.filter((r) => r.status === 'Under Investigation').length;
  const resolvedCount = reports.filter((r) => r.status === 'Resolved').length;

  // Flattened evidence list derived from all submitted reports, ensuring scamCategory & reportRef are tied to parent report
  const allEvidenceFiles = useMemo(() => {
    return reports.flatMap((rep) =>
      (rep.evidenceFiles || []).map((file) => ({
        ...file,
        reportRef: file.reportRef || rep.referenceId,
        scamCategory: file.scamCategory || rep.category,
      }))
    );
  }, [reports]);

  const handleLogout = () => {
    logout();
    navigate('/');
  };

  const handleNewReportSubmitted = (newReport: ScamReport) => {
    // Add newly submitted complaint at the front of the citizen reports list (deduplicated by id)
    setReports((prev) => [newReport, ...prev.filter((r) => r.id !== newReport.id)]);

    // Also sync into the centralized Case Allocation repository so Admin & Investigators can triage it
    const victimName = currentUser && 'fullName' in currentUser ? currentUser.fullName : undefined;
    addCitizenReport(newReport, victimName);
  };

  const handleViewReportDetails = (report: ScamReport) => {
    setSelectedReportForDetails(report);
    setActiveTab('my-reports');
  };

  return (
    <div className="min-h-screen bg-slate-50 flex flex-col lg:flex-row text-slate-800 font-sans">
      {/* Sidebar Navigation */}
      <DashboardSidebar
        activeTab={activeTab}
        onSelectTab={(tab) => {
          setActiveTab(tab);
          if (tab !== 'my-reports') {
            setSelectedReportForDetails(null);
          }
        }}
        onLogout={handleLogout}
        isOpenMobile={isMobileSidebarOpen}
        onCloseMobile={() => setIsMobileSidebarOpen(false)}
      />

      {/* Main Content Area */}
      <div className="flex-1 flex flex-col min-w-0">
        {/* Header Bar */}
        <DashboardHeader
          currentUser={currentUser}
          onOpenMobileMenu={() => setIsMobileSidebarOpen(true)}
          unreadCount={2}
        />

        {/* Dynamic Section Container */}
        <main className="flex-1 p-4 sm:p-6 lg:p-8 max-w-[1400px] w-full mx-auto">
          {/* TAB 1: Overview Dashboard */}
          {activeTab === 'dashboard' && (
            <div className="space-y-6">
              {/* Overview Statistics */}
              <div>
                <h2 className="text-lg font-bold text-slate-900 mb-1">Incident Overview Statistics</h2>
                <p className="text-xs text-slate-500 mb-4">
                  Aggregated status of cyber incidents lodged under your citizen profile
                </p>
                <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
                  <StatsCard
                    title="Total Reports"
                    value={totalReportsCount}
                    subtitle="All lodged incidents"
                    iconType="total"
                  />
                  <StatsCard
                    title="Under Review"
                    value={underReviewCount}
                    subtitle="Document verification"
                    iconType="review"
                  />
                  <StatsCard
                    title="Investigation"
                    value={underInvestigationCount}
                    subtitle="Assigned to Cyber Cell"
                    iconType="investigation"
                  />
                  <StatsCard
                    title="Resolved Cases"
                    value={resolvedCount}
                    subtitle="Funds held / closed"
                    iconType="resolved"
                  />
                </div>
              </div>

              {/* Quick Actions */}
              <QuickActions onNavigate={(tab) => setActiveTab(tab)} />

              {/* Recent Reports Table */}
              <RecentReports
                reports={reports}
                isLoading={isLoadingReports}
                error={reportsError}
                onRetry={() => void loadReports()}
                onViewDetails={handleViewReportDetails}
                onViewAll={() => setActiveTab('my-reports')}
              />
            </div>
          )}

          {/* TAB 2: Report a Scam with Integrated Evidence Attachment */}
          {activeTab === 'report' && (
            <ReportForm
              onSubmitSuccess={handleNewReportSubmitted}
              onCancel={() => setActiveTab('my-reports')}
            />
          )}

          {/* TAB 3: My Reports / Case Tracking & Associated Evidence */}
          {activeTab === 'my-reports' && (
            <MyReports
              reports={reports}
              isLoading={isLoadingReports}
              error={reportsError}
              onRetry={() => void loadReports()}
              selectedReportForDetails={selectedReportForDetails}
              onSelectReport={setSelectedReportForDetails}
              onNewReportClick={() => setActiveTab('report')}
            />
          )}

          {/* TAB 4: Evidence Management Repository */}
          {activeTab === 'evidence' && (
            <EvidenceManager
              evidenceList={allEvidenceFiles}
              isLoading={isLoadingReports}
              error={reportsError}
              onRetry={() => void loadReports()}
              onNavigateToReport={() => setActiveTab('report')}
            />
          )}

          {/* TAB 5: Profile */}
          {activeTab === 'profile' && <CitizenProfile currentUser={currentUser} />}
        </main>
      </div>
    </div>
  );
}
