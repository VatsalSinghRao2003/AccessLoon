import React, { useEffect, useMemo, useState } from 'react';
import { CheckCircle2, XCircle, ShieldAlert, Users, UserCheck } from 'lucide-react';
import { api } from '../api';
import { AdminUserItem, RegistrationItem, Role } from '../types';
import { StatusBadge, formatLabel } from './StatusBadge';

interface Props {
  currentUserRole: Role;
  currentUserId: string;
  onFlash: (msg: string, isErr?: boolean) => void;
}

const ASSIGNABLE_ROLES: Role[] = ['EMPLOYEE', 'MANAGER', 'SECURITY_REVIEWER', 'POLICY_ADMIN', 'AUDITOR', 'PLATFORM_OWNER'];
const PRIVILEGED_ROLES: Role[] = ['SECURITY_REVIEWER', 'POLICY_ADMIN', 'PLATFORM_OWNER'];

export const AdminAccountsView: React.FC<Props> = ({ currentUserRole, currentUserId, onFlash }) => {
  const [subTab, setSubTab] = useState<'registrations' | 'users'>('registrations');
  const [regs, setRegs] = useState<RegistrationItem[]>([]);
  const [users, setUsers] = useState<AdminUserItem[]>([]);
  const [selected, setSelected] = useState<RegistrationItem | null>(null);
  const [approvedRole, setApprovedRole] = useState<Role>('EMPLOYEE');
  const [rejectReason, setRejectReason] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [search, setSearch] = useState('');
  const [busy, setBusy] = useState(false);

  const allowedRoles = currentUserRole === 'PLATFORM_OWNER'
    ? ASSIGNABLE_ROLES
    : ASSIGNABLE_ROLES.filter((r) => r !== 'PLATFORM_OWNER');

  async function loadAll() {
    try {
      const [r, u] = await Promise.all([
        api<RegistrationItem[]>('/admin/registrations'),
        api<AdminUserItem[]>('/admin/users'),
      ]);
      setRegs(r);
      setUsers(u);
      if (selected) {
        const refreshed = r.find((it) => it.id === selected.id) || null;
        setSelected(refreshed);
      }
    } catch (e: unknown) {
      onFlash((e as Error).message, true);
    }
  }

  useEffect(() => {
    loadAll();
  }, []);

  const filteredRegs = useMemo(() => {
    const q = search.trim().toLowerCase();
    return regs.filter((r) => {
      if (statusFilter !== 'ALL' && r.status !== statusFilter) return false;
      if (!q) return true;
      return r.fullName.toLowerCase().includes(q) || r.email.toLowerCase().includes(q) || r.department.toLowerCase().includes(q);
    });
  }, [regs, statusFilter, search]);

  const pendingCount = regs.filter((r) => r.status === 'PENDING_APPROVAL').length;

  async function handleApprove() {
    if (!selected) return;
    setBusy(true);
    try {
      await api(`/admin/registrations/${selected.id}/approve`, {
        method: 'POST',
        body: JSON.stringify({ approvedRole }),
      });
      onFlash(`Approved ${selected.fullName} as ${formatLabel(approvedRole)}. Activation email queued.`);
      await loadAll();
    } catch (e: unknown) {
      onFlash((e as Error).message, true);
    } finally {
      setBusy(false);
    }
  }

  async function handleReject() {
    if (!selected || !rejectReason.trim()) {
      onFlash('Provide a clear rejection reason.', true);
      return;
    }
    setBusy(true);
    try {
      await api(`/admin/registrations/${selected.id}/reject`, {
        method: 'POST',
        body: JSON.stringify({ reason: rejectReason.trim() }),
      });
      setRejectReason('');
      onFlash(`Rejected registration for ${selected.fullName}.`);
      await loadAll();
    } catch (e: unknown) {
      onFlash((e as Error).message, true);
    } finally {
      setBusy(false);
    }
  }

  async function toggleUserStatus(u: AdminUserItem) {
    setBusy(true);
    try {
      await api(`/admin/users/${u.id}/status`, {
        method: 'PATCH',
        body: JSON.stringify({ active: !u.active }),
      });
      onFlash(`${u.displayName} ${u.active ? 'suspended' : 'reactivated'}.`);
      await loadAll();
    } catch (e: unknown) {
      onFlash((e as Error).message, true);
    } finally {
      setBusy(false);
    }
  }

  async function changeUserRole(u: AdminUserItem, role: Role) {
    setBusy(true);
    try {
      await api(`/admin/users/${u.id}/role`, {
        method: 'PATCH',
        body: JSON.stringify({ role }),
      });
      onFlash(`Updated ${u.displayName}'s role to ${formatLabel(role)}.`);
      await loadAll();
    } catch (e: unknown) {
      onFlash((e as Error).message, true);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="grid" style={{ gap: 16 }}>
      <div className="row" style={{ gap: 8 }}>
        <button
          type="button"
          className={`btn btn-sm ${subTab === 'registrations' ? 'btn-primary' : 'btn-secondary'}`}
          onClick={() => setSubTab('registrations')}
        >
          <UserCheck size={14} /> Account Approvals ({pendingCount} pending)
        </button>
        <button
          type="button"
          className={`btn btn-sm ${subTab === 'users' ? 'btn-primary' : 'btn-secondary'}`}
          onClick={() => setSubTab('users')}
        >
          <Users size={14} /> User Directory ({users.length})
        </button>
      </div>

      {subTab === 'registrations' ? (
        <>
          <div className="filter-bar">
            <div className="row" style={{ gap: 8 }}>
              <input
                style={{ width: 220, height: 32 }}
                placeholder="Search name, email, department…"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
              />
              <select style={{ width: 190, height: 32 }} value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}>
                <option value="ALL">All statuses</option>
                <option value="PENDING_EMAIL_VERIFICATION">Pending Email Verification</option>
                <option value="PENDING_APPROVAL">Pending Approval</option>
                <option value="APPROVED_PENDING_ACTIVATION">Approved (Pending Activation)</option>
                <option value="ACTIVE">Active</option>
                <option value="REJECTED">Rejected</option>
              </select>
            </div>
            <span className="xs muted">{filteredRegs.length} record{filteredRegs.length === 1 ? '' : 's'}</span>
          </div>

          <div className="grid" style={{ gridTemplateColumns: 'minmax(0, 1.2fr) minmax(0, 1fr)', gap: 16 }}>
            <div className="panel">
              {filteredRegs.length === 0 ? (
                <div className="empty-state">No registration requests match the current filter.</div>
              ) : (
                <div className="table-wrap">
                  <table>
                    <thead>
                      <tr><th>Applicant</th><th>Requested Role</th><th>Status</th></tr>
                    </thead>
                    <tbody>
                      {filteredRegs.map((r) => (
                        <tr
                          key={r.id}
                          className="clickable"
                          onClick={() => {
                            setSelected(r);
                            setApprovedRole(allowedRoles.includes(r.requestedRole) ? r.requestedRole : 'EMPLOYEE');
                          }}
                          style={selected?.id === r.id ? { background: 'var(--accent-soft)' } : undefined}
                        >
                          <td>
                            <div className="cell-primary">{r.fullName}</div>
                            <div className="cell-sub">{r.email} · {r.department || '—'}</div>
                          </td>
                          <td className="mono xs">{r.requestedRole}</td>
                          <td><StatusBadge value={r.status} dot={false} /></td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>

            <div className="panel panel-pad">
              {!selected ? (
                <div className="empty-state">Select a registration request to review details and assign a role.</div>
              ) : (
                <div className="grid" style={{ gap: 12 }}>
                  <div>
                    <h3 style={{ fontSize: 15 }}>{selected.fullName}</h3>
                    <div className="xs muted">{selected.email} · {selected.department || 'No department'}</div>
                  </div>
                  <div className="row" style={{ gap: 8, flexWrap: 'wrap' }}>
                    <StatusBadge value={selected.status} />
                    <span className="status-pill tone-neutral">Requested: {formatLabel(selected.requestedRole)}</span>
                  </div>
                  <div className="small" style={{ padding: 10, background: 'var(--surface-inset)', border: '1px solid var(--border)', borderRadius: 'var(--radius-sm)' }}>
                    {selected.justification}
                  </div>

                  {selected.status === 'PENDING_APPROVAL' && (
                    <>
                      <div className="field" style={{ marginBottom: 0 }}>
                        <label className="label">Final authorized role to assign</label>
                        <select value={approvedRole} onChange={(e) => setApprovedRole(e.target.value as Role)}>
                          {allowedRoles.map((role) => (
                            <option key={role} value={role}>{formatLabel(role)}</option>
                          ))}
                        </select>
                        {PRIVILEGED_ROLES.includes(approvedRole) && (
                          <div className="xs" style={{ marginTop: 6, color: 'var(--amber-text)' }}>
                            <ShieldAlert size={13} style={{ verticalAlign: 'middle', marginRight: 4 }} />
                            Privileged role: verify business need before approving.
                          </div>
                        )}
                      </div>
                      <button type="button" className="btn btn-approve" disabled={busy} onClick={handleApprove}>
                        <CheckCircle2 size={14} /> Approve &amp; Send Activation Link
                      </button>

                      <div style={{ borderTop: '1px solid var(--border)', paddingTop: 10 }}>
                        <label className="label">Reject with reason</label>
                        <input
                          placeholder="Reason for rejecting request…"
                          value={rejectReason}
                          onChange={(e) => setRejectReason(e.target.value)}
                          style={{ marginBottom: 8 }}
                        />
                        <button type="button" className="btn btn-reject btn-sm" disabled={busy} onClick={handleReject}>
                          <XCircle size={14} /> Reject Registration
                        </button>
                      </div>
                    </>
                  )}
                  {selected.rejectionReason && (
                    <div className="xs muted"><strong>Rejection reason:</strong> {selected.rejectionReason}</div>
                  )}
                  {selected.reviewedByEmail && (
                    <div className="xs muted">Reviewed by {selected.reviewedByEmail}</div>
                  )}
                </div>
              )}
            </div>
          </div>
        </>
      ) : (
        <div className="panel">
          <div className="table-wrap">
            <table>
              <thead>
                <tr><th>User</th><th>Department</th><th>Role</th><th>Status</th><th>Action</th></tr>
              </thead>
              <tbody>
                {users.map((u) => {
                  const isSelf = u.id === currentUserId;
                  const canTouch = !isSelf && (u.role !== 'PLATFORM_OWNER' || currentUserRole === 'PLATFORM_OWNER');
                  return (
                    <tr key={u.id}>
                      <td>
                        <div className="cell-primary">{u.displayName} {isSelf && <span className="xs muted">(you)</span>}</div>
                        <div className="cell-sub">{u.email}</div>
                      </td>
                      <td className="small muted">{u.department || '—'}</td>
                      <td>
                        {canTouch ? (
                          <select
                            style={{ width: 170, height: 28, fontSize: 12 }}
                            value={u.role}
                            disabled={busy}
                            onChange={(e) => changeUserRole(u, e.target.value as Role)}
                          >
                            {allowedRoles.map((role) => (
                              <option key={role} value={role}>{formatLabel(role)}</option>
                            ))}
                          </select>
                        ) : (
                          <span className="mono xs">{u.role}</span>
                        )}
                      </td>
                      <td>
                        <StatusBadge value={u.active ? 'APPROVED' : 'REJECTED'} label={u.active ? 'Active' : 'Suspended'} />
                      </td>
                      <td>
                        {canTouch && (
                          <button
                            type="button"
                            className={`btn btn-sm ${u.active ? 'btn-reject' : 'btn-approve'}`}
                            disabled={busy}
                            onClick={() => toggleUserStatus(u)}
                          >
                            {u.active ? 'Suspend' : 'Reactivate'}
                          </button>
                        )}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
};
