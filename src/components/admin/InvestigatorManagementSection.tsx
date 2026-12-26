import React, { useState } from 'react';
import type { DemoInvestigator } from '../../types/allocation';
import type { InvestigatorCase } from '../../types/investigator';
import {
  createInvestigator,
  updateInvestigator,
  updateInvestigatorStatus,
  type BackendAdminInvestigator,
} from '../../services/adminApi';
import { ApiError } from '../../services/apiClient';

interface InvestigatorManagementSectionProps {
  investigators: DemoInvestigator[];
  backendInvestigators?: BackendAdminInvestigator[];
  cases: InvestigatorCase[];
  onInspectCase: (caseItem: InvestigatorCase) => void;
  onAllocateNewCase: (investigator: DemoInvestigator) => void;
  onRefreshInvestigators?: () => Promise<void>;
}

export default function InvestigatorManagementSection({
  investigators,
  backendInvestigators = [],
  cases,
  onInspectCase,
  onAllocateNewCase,
  onRefreshInvestigators,
}: InvestigatorManagementSectionProps) {
  const [selectedOfficerCyberId, setSelectedOfficerCyberId] = useState<string>(
    investigators[0]?.cyberId || ''
  );

  const [showCreateForm, setShowCreateForm] = useState(false);
  const [createForm, setCreateForm] = useState({
    email: '',
    password: '',
    cyberId: '',
    badgeNumber: '',
    displayName: '',
    rankTitle: '',
    department: '',
  });
  const [editingInvestigator, setEditingInvestigator] = useState<BackendAdminInvestigator | null>(null);
  const [editForm, setEditForm] = useState({
    displayName: '',
    rankTitle: '',
    department: '',
    availabilityStatus: 'AVAILABLE',
  });
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [actionError, setActionError] = useState<string | null>(null);
  const [actionSuccess, setActionSuccess] = useState<string | null>(null);

  const handleCreateSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (isSubmitting) return;
    setIsSubmitting(true);
    setActionError(null);
    setActionSuccess(null);
    try {
      await createInvestigator({
        email: createForm.email.trim(),
        password: createForm.password,
        cyberId: createForm.cyberId.trim(),
        badgeNumber: createForm.badgeNumber.trim(),
        displayName: createForm.displayName.trim(),
        rankTitle: createForm.rankTitle.trim() || undefined,
        department: createForm.department.trim(),
      });
      setShowCreateForm(false);
      setCreateForm({
        email: '',
        password: '',
        cyberId: '',
        badgeNumber: '',
        displayName: '',
        rankTitle: '',
        department: '',
      });
      setActionSuccess('Investigator account created successfully.');
      await onRefreshInvestigators?.();
    } catch (err) {
      setActionError(err instanceof ApiError ? err.message : 'Failed to create investigator.');
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleOpenEdit = (inv: BackendAdminInvestigator) => {
    setEditingInvestigator(inv);
    setEditForm({
      displayName: inv.displayName,
      rankTitle: inv.rankTitle || '',
      department: inv.department,
      availabilityStatus: inv.availabilityStatus || 'AVAILABLE',
    });
    setActionError(null);
    setActionSuccess(null);
  };

  const handleEditSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editingInvestigator || isSubmitting) return;
    setIsSubmitting(true);
    setActionError(null);
    setActionSuccess(null);
    try {
      await updateInvestigator(editingInvestigator.id, {
        displayName: editForm.displayName.trim(),
        rankTitle: editForm.rankTitle.trim() || undefined,
        department: editForm.department.trim(),
        availabilityStatus: editForm.availabilityStatus,
      });
      setEditingInvestigator(null);
      setActionSuccess('Investigator profile updated successfully.');
      await onRefreshInvestigators?.();
    } catch (err) {
      setActionError(err instanceof ApiError ? err.message : 'Failed to update investigator.');
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleToggleStatus = async (inv: BackendAdminInvestigator) => {
    if (isSubmitting) return;
    const nextStatus = inv.accountStatus === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE';
    setIsSubmitting(true);
    setActionError(null);
    setActionSuccess(null);
    try {
      await updateInvestigatorStatus(inv.id, nextStatus);
      setActionSuccess(`Investigator ${inv.displayName} marked ${nextStatus}.`);
      await onRefreshInvestigators?.();
    } catch (err) {
      setActionError(err instanceof ApiError ? err.message : 'Failed to update status.');
    } finally {
      setIsSubmitting(false);
    }
  };

  const selectedOfficer = investigators.find((inv) => inv.cyberId === selectedOfficerCyberId);
  const officerCases = cases.filter((c) => c.assignedInvestigatorId === selectedOfficerCyberId);

  const getStats = (cyberId: string) => {
    const assigned = cases.filter((c) => c.assignedInvestigatorId === cyberId);
    const active = assigned.filter(
      (c) => c.status === 'Under Review' || c.status === 'Under Investigation' || c.status === 'Evidence Verification'
    ).length;
    const resolved = assigned.filter((c) => c.status === 'Resolved' || c.status === 'Closed').length;
    return { total: assigned.length, active, resolved };
  };

  return (
    <div className="space-y-6">
      {/* Top Header Card */}
      <div className="bg-white rounded-xl border border-slate-200/90 p-5 shadow-2xs flex flex-col md:flex-row items-start md:items-center justify-between gap-4">
        <div>
          <div className="flex items-center space-x-2 text-xs font-bold text-emerald-700 uppercase tracking-wider mb-1">
            <span className="w-2 h-2 rounded-full bg-emerald-500"></span>
            <span>Roster &amp; Workload Monitoring</span>
          </div>
          <h2 className="text-lg font-bold text-slate-900">Cyber Investigative Officers &amp; Analysts</h2>
          <p className="text-xs text-slate-500">
            View active officers, real-time docket workloads, case resolution metrics, and assigned cases.
          </p>
        </div>
        <div className="flex items-center gap-2">
          <div className="px-3 py-1.5 bg-slate-100 rounded-lg text-xs font-mono font-bold text-slate-700">
            Total Officers: {investigators.length}
          </div>
          <button
            type="button"
            onClick={() => {
              setShowCreateForm((v) => !v);
              setActionError(null);
              setActionSuccess(null);
            }}
            className="px-3 py-1.5 bg-emerald-600 hover:bg-emerald-700 text-white rounded-lg text-xs font-bold transition-colors"
          >
            {showCreateForm ? 'Cancel' : '+ Add Investigator'}
          </button>
        </div>
      </div>

      {actionError && (
        <div className="p-3 rounded-lg bg-rose-50 border border-rose-200 text-xs text-rose-700 font-medium">
          {actionError}
        </div>
      )}
      {actionSuccess && (
        <div className="p-3 rounded-lg bg-emerald-50 border border-emerald-200 text-xs text-emerald-800 font-medium">
          {actionSuccess}
        </div>
      )}

      {showCreateForm && (
        <form onSubmit={(e) => void handleCreateSubmit(e)} className="bg-white rounded-xl border border-slate-200 p-5 shadow-2xs space-y-4">
          <h3 className="text-sm font-bold text-slate-900">Register New Investigator</h3>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3 text-xs">
            <input required type="email" placeholder="Official Email" value={createForm.email} onChange={(e) => setCreateForm({ ...createForm, email: e.target.value })} className="px-3 py-2 border border-slate-200 rounded-lg" />
            <input required type="password" minLength={8} placeholder="Password (min 8 chars)" value={createForm.password} onChange={(e) => setCreateForm({ ...createForm, password: e.target.value })} className="px-3 py-2 border border-slate-200 rounded-lg" />
            <input required type="text" placeholder="Display Name" value={createForm.displayName} onChange={(e) => setCreateForm({ ...createForm, displayName: e.target.value })} className="px-3 py-2 border border-slate-200 rounded-lg" />
            <input required type="text" placeholder="Cyber ID (e.g. CYB-IN-20482)" value={createForm.cyberId} onChange={(e) => setCreateForm({ ...createForm, cyberId: e.target.value })} className="px-3 py-2 border border-slate-200 rounded-lg" />
            <input required type="text" placeholder="Badge Number" value={createForm.badgeNumber} onChange={(e) => setCreateForm({ ...createForm, badgeNumber: e.target.value })} className="px-3 py-2 border border-slate-200 rounded-lg" />
            <input required type="text" placeholder="Department" value={createForm.department} onChange={(e) => setCreateForm({ ...createForm, department: e.target.value })} className="px-3 py-2 border border-slate-200 rounded-lg" />
            <input type="text" placeholder="Rank Title (optional)" value={createForm.rankTitle} onChange={(e) => setCreateForm({ ...createForm, rankTitle: e.target.value })} className="px-3 py-2 border border-slate-200 rounded-lg" />
          </div>
          <div className="flex justify-end">
            <button type="submit" disabled={isSubmitting} className="px-4 py-2 bg-emerald-600 hover:bg-emerald-700 disabled:opacity-50 text-white rounded-lg text-xs font-bold">
              {isSubmitting ? 'Creating...' : 'Create Investigator'}
            </button>
          </div>
        </form>
      )}

      {editingInvestigator && (
        <form onSubmit={(e) => void handleEditSubmit(e)} className="bg-white rounded-xl border border-indigo-200 p-5 shadow-2xs space-y-4">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-bold text-slate-900">Edit Investigator: {editingInvestigator.cyberId}</h3>
            <button type="button" onClick={() => setEditingInvestigator(null)} className="text-xs text-slate-500 hover:text-slate-800 font-semibold">Cancel</button>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 text-xs">
            <input required type="text" placeholder="Display Name" value={editForm.displayName} onChange={(e) => setEditForm({ ...editForm, displayName: e.target.value })} className="px-3 py-2 border border-slate-200 rounded-lg" />
            <input type="text" placeholder="Rank Title" value={editForm.rankTitle} onChange={(e) => setEditForm({ ...editForm, rankTitle: e.target.value })} className="px-3 py-2 border border-slate-200 rounded-lg" />
            <input required type="text" placeholder="Department" value={editForm.department} onChange={(e) => setEditForm({ ...editForm, department: e.target.value })} className="px-3 py-2 border border-slate-200 rounded-lg" />
            <select value={editForm.availabilityStatus} onChange={(e) => setEditForm({ ...editForm, availabilityStatus: e.target.value })} className="px-3 py-2 border border-slate-200 rounded-lg bg-white">
              <option value="AVAILABLE">AVAILABLE</option>
              <option value="BUSY">BUSY</option>
              <option value="ON_LEAVE">ON_LEAVE</option>
            </select>
          </div>
          <div className="flex justify-end">
            <button type="submit" disabled={isSubmitting} className="px-4 py-2 bg-indigo-600 hover:bg-indigo-700 disabled:opacity-50 text-white rounded-lg text-xs font-bold">
              {isSubmitting ? 'Saving...' : 'Save Changes'}
            </button>
          </div>
        </form>
      )}

      {/* Officers Grid */}
      <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-4">
        {investigators.map((inv) => {
          const stats = getStats(inv.cyberId);
          const isSelected = selectedOfficerCyberId === inv.cyberId;

          return (
            <div
              key={inv.cyberId}
              onClick={() => setSelectedOfficerCyberId(inv.cyberId)}
              className={`bg-white rounded-xl p-5 border cursor-pointer transition-all shadow-2xs ${
                isSelected
                  ? 'border-emerald-600 ring-2 ring-emerald-500/20'
                  : 'border-slate-200 hover:border-slate-300'
              }`}
            >
              <div className="flex items-start justify-between mb-3 gap-2">
                <div className="w-11 h-11 rounded-xl bg-slate-900 text-white font-extrabold flex items-center justify-center text-sm shadow-xs border border-slate-700 shrink-0">
                  {inv.avatarInitials}
                </div>
                {(() => {
                  const backendInv = backendInvestigators.find((b) => b.cyberId === inv.cyberId);
                  const accountStatus = backendInv?.accountStatus || 'ACTIVE';
                  const availabilityStatus = backendInv?.availabilityStatus || 'AVAILABLE';
                  const availabilityLabel =
                    availabilityStatus === 'ON_LEAVE'
                      ? 'ON LEAVE'
                      : availabilityStatus === 'BUSY'
                      ? 'BUSY'
                      : 'AVAILABLE';
                  return (
                    <div className="flex flex-col items-end gap-1">
                      <span
                        className={`text-[10px] font-bold px-2 py-0.5 rounded-full ${
                          accountStatus === 'ACTIVE'
                            ? 'bg-emerald-100 text-emerald-800'
                            : 'bg-rose-100 text-rose-800'
                        }`}
                      >
                        {accountStatus}
                      </span>
                      <span
                        className={`text-[10px] font-bold px-2 py-0.5 rounded-full ${
                          availabilityStatus === 'AVAILABLE'
                            ? 'bg-blue-100 text-blue-800'
                            : availabilityStatus === 'BUSY'
                            ? 'bg-amber-100 text-amber-800'
                            : 'bg-slate-200 text-slate-700'
                        }`}
                      >
                        {availabilityLabel}
                      </span>
                    </div>
                  );
                })()}
              </div>

              <h3 className="font-bold text-slate-900 text-sm">{inv.name}</h3>
              <p className="text-[11px] text-slate-500 font-mono mt-0.5">{inv.cyberId}</p>
              <p className="text-[11px] text-indigo-700 font-medium mt-1 truncate">{inv.rank}</p>

              <div className="mt-4 pt-3 border-t border-slate-100 grid grid-cols-3 gap-1 text-center">
                <div className="p-1.5 bg-slate-50 rounded-lg">
                  <span className="text-[10px] text-slate-400 font-bold block uppercase">Total</span>
                  <span className="text-xs font-black text-slate-800">{stats.total}</span>
                </div>
                <div className="p-1.5 bg-amber-50 rounded-lg">
                  <span className="text-[10px] text-amber-700 font-bold block uppercase">Active</span>
                  <span className="text-xs font-black text-amber-800">{stats.active}</span>
                </div>
                <div className="p-1.5 bg-emerald-50 rounded-lg">
                  <span className="text-[10px] text-emerald-700 font-bold block uppercase">Resolved</span>
                  <span className="text-xs font-black text-emerald-800">{stats.resolved}</span>
                </div>
              </div>
            </div>
          );
        })}
      </div>

      {/* Selected Officer Detailed Case Docket */}
      {selectedOfficer && (
        <div className="bg-white rounded-xl border border-slate-200/90 shadow-2xs overflow-hidden">
          <div className="p-5 border-b border-slate-100 bg-slate-50/50 flex flex-col sm:flex-row items-start sm:items-center justify-between gap-3">
            <div>
              <div className="flex items-center space-x-2 text-[10px] font-bold uppercase tracking-wider text-slate-500 mb-0.5">
                <span>Selected Officer Docket</span>
                <span>•</span>
                <span className="text-emerald-700 font-mono">{selectedOfficer.badgeNumber}</span>
              </div>
              <h3 className="text-base font-bold text-slate-900">
                {selectedOfficer.name} — Assigned Cases ({officerCases.length})
              </h3>
              <p className="text-xs text-slate-500">
                Unit: {selectedOfficer.unit} • {selectedOfficer.department}
              </p>
            </div>
            <div className="flex items-center space-x-2 flex-wrap gap-2">
              {(() => {
                const backendInv = backendInvestigators.find((b) => b.cyberId === selectedOfficer.cyberId);
                if (!backendInv) return null;
                return (
                  <>
                    <button
                      type="button"
                      onClick={() => handleOpenEdit(backendInv)}
                      className="px-3 py-1.5 bg-slate-100 hover:bg-slate-200 text-slate-700 rounded-lg text-xs font-bold transition-colors"
                    >
                      Edit Profile
                    </button>
                    <button
                      type="button"
                      disabled={isSubmitting}
                      onClick={() => void handleToggleStatus(backendInv)}
                      className={`px-3 py-1.5 rounded-lg text-xs font-bold transition-colors ${
                        backendInv.accountStatus === 'ACTIVE'
                          ? 'bg-amber-50 hover:bg-amber-100 text-amber-800 border border-amber-200'
                          : 'bg-emerald-50 hover:bg-emerald-100 text-emerald-800 border border-emerald-200'
                      }`}
                    >
                      {backendInv.accountStatus === 'ACTIVE' ? 'Deactivate' : 'Activate'}
                    </button>
                  </>
                );
              })()}
              <button
                type="button"
                onClick={() => onAllocateNewCase(selectedOfficer)}
                className="px-3.5 py-1.5 bg-emerald-600 hover:bg-emerald-700 text-white rounded-lg text-xs font-bold shadow-2xs transition-colors flex items-center space-x-1.5"
              >
                <span>+ Allocate Case to this Officer</span>
              </button>
            </div>
          </div>

          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="bg-slate-50 border-b border-slate-200 text-slate-600 font-bold uppercase tracking-wider text-[11px]">
                <tr>
                  <th className="py-3 px-4">Case Reference ID</th>
                  <th className="py-3 px-4">Category</th>
                  <th className="py-3 px-4">Status</th>
                  <th className="py-3 px-4">Loss Amount</th>
                  <th className="py-3 px-4">Reported Date</th>
                  <th className="py-3 px-4 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {officerCases.length === 0 ? (
                  <tr>
                    <td colSpan={6} className="py-8 text-center text-slate-400">
                      No cases are currently assigned to this investigator.
                    </td>
                  </tr>
                ) : (
                  officerCases.map((c) => (
                    <tr key={c.id} className="hover:bg-slate-50/80 transition-colors">
                      <td className="py-3 px-4 font-mono font-bold text-slate-900">
                        {c.referenceId}
                      </td>
                      <td className="py-3 px-4 font-medium text-slate-700">{c.category}</td>
                      <td className="py-3 px-4">
                        <span className="inline-flex px-2 py-0.5 rounded-full text-[11px] font-bold bg-slate-100 text-slate-800">
                          {c.status}
                        </span>
                      </td>
                      <td className="py-3 px-4 font-bold text-slate-900">
                        {c.amountLost > 0 ? `₹${c.amountLost.toLocaleString('en-IN')}` : '₹0'}
                      </td>
                      <td className="py-3 px-4 text-slate-500 font-mono text-[11px]">{c.reportedDate}</td>
                      <td className="py-3 px-4 text-right">
                        <button
                          type="button"
                          onClick={() => onInspectCase(c)}
                          className="px-2.5 py-1 text-slate-700 bg-slate-100 hover:bg-slate-200 rounded font-semibold text-[11px] transition-colors"
                        >
                          View Details
                        </button>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
