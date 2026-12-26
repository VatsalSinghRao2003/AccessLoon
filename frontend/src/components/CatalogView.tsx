import React, { useState } from 'react';
import { api } from '../api';
import { AccessRole, DirectoryUser, ManagedApp, SodRule } from '../types';
import { StatusBadge, formatLabel } from './StatusBadge';

interface Props {
  apps: ManagedApp[];
  roles: AccessRole[];
  sodRules: SodRule[];
  users: DirectoryUser[];
  isAdmin: boolean;
  canEditSod: boolean;
  onRefresh: () => Promise<void>;
  onFlash: (msg: string, isErr?: boolean) => void;
}

export const CatalogView: React.FC<Props> = ({
  apps, roles, sodRules, users, isAdmin, canEditSod, onRefresh, onFlash,
}) => {
  const [subTab, setSubTab] = useState<'apps' | 'roles' | 'sod' | 'users'>('apps');

  const [appCode, setAppCode] = useState('');
  const [appName, setAppName] = useState('');
  const [appCat, setAppCat] = useState('');

  const [roleAppId, setRoleAppId] = useState(apps[0]?.id || '');
  const [roleCode, setRoleCode] = useState('');
  const [roleName, setRoleName] = useState('');
  const [roleSens, setRoleSens] = useState<'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL'>('MEDIUM');

  const [sodCode, setSodCode] = useState('');
  const [sodA, setSodA] = useState('');
  const [sodB, setSodB] = useState('');
  const [sodDesc, setSodDesc] = useState('');

  return (
    <div>
      <div className="tab-bar">
        <button className={`tab-btn ${subTab === 'apps' ? 'active' : ''}`} onClick={() => setSubTab('apps')}>
          Applications ({apps.length})
        </button>
        <button className={`tab-btn ${subTab === 'roles' ? 'active' : ''}`} onClick={() => setSubTab('roles')}>
          Roles ({roles.length})
        </button>
        <button className={`tab-btn ${subTab === 'sod' ? 'active' : ''}`} onClick={() => setSubTab('sod')}>
          SoD Rules ({sodRules.length})
        </button>
        <button className={`tab-btn ${subTab === 'users' ? 'active' : ''}`} onClick={() => setSubTab('users')}>
          Directory ({users.length})
        </button>
      </div>

      {subTab === 'apps' && (
        <div className="panel">
          {isAdmin && (
            <form
              className="panel-header"
              style={{ flexWrap: 'wrap' }}
              onSubmit={async (e) => {
                e.preventDefault();
                try {
                  await api('/catalog/applications', { method: 'POST', body: JSON.stringify({ code: appCode, name: appName, category: appCat }) });
                  setAppCode(''); setAppName(''); setAppCat('');
                  await onRefresh();
                  onFlash('Application added.');
                } catch (err: unknown) { onFlash((err as Error).message, true); }
              }}
            >
              <div className="row" style={{ flex: 1 }}>
                <input style={{ width: 120 }} value={appCode} onChange={(e) => setAppCode(e.target.value)} placeholder="APP_CODE" required />
                <input style={{ width: 200 }} value={appName} onChange={(e) => setAppName(e.target.value)} placeholder="Application name" required />
                <input style={{ width: 150 }} value={appCat} onChange={(e) => setAppCat(e.target.value)} placeholder="Category" />
              </div>
              <button className="btn btn-primary btn-sm" type="submit">Add application</button>
            </form>
          )}
          <div className="table-wrap">
            <table>
              <thead><tr><th>Code</th><th>Name</th><th>Category</th><th>Description</th></tr></thead>
              <tbody>
                {apps.map((a) => (
                  <tr key={a.id}>
                    <td className="mono cell-primary">{a.code}</td>
                    <td className="cell-primary">{a.name}</td>
                    <td className="small">{a.category || '—'}</td>
                    <td className="small muted">{a.description || '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {subTab === 'roles' && (
        <div className="panel">
          {isAdmin && (
            <form
              className="panel-header"
              style={{ flexWrap: 'wrap' }}
              onSubmit={async (e) => {
                e.preventDefault();
                try {
                  await api('/catalog/roles', {
                    method: 'POST',
                    body: JSON.stringify({
                      applicationId: roleAppId || apps[0]?.id,
                      code: roleCode,
                      name: roleName,
                      sensitivity: roleSens,
                      maxDurationDays: 90,
                      requiresSecurityApproval: roleSens === 'HIGH' || roleSens === 'CRITICAL',
                    }),
                  });
                  setRoleCode(''); setRoleName('');
                  await onRefresh();
                  onFlash('Role added.');
                } catch (err: unknown) { onFlash((err as Error).message, true); }
              }}
            >
              <div className="row" style={{ flex: 1 }}>
                <select style={{ width: 160 }} value={roleAppId || apps[0]?.id || ''} onChange={(e) => setRoleAppId(e.target.value)}>
                  {apps.map((a) => <option key={a.id} value={a.id}>{a.name}</option>)}
                </select>
                <input style={{ width: 150 }} value={roleCode} onChange={(e) => setRoleCode(e.target.value)} placeholder="ROLE_CODE" required />
                <input style={{ width: 180 }} value={roleName} onChange={(e) => setRoleName(e.target.value)} placeholder="Role display name" required />
                <select style={{ width: 115 }} value={roleSens} onChange={(e) => setRoleSens(e.target.value as 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL')}>
                  <option value="LOW">Low</option>
                  <option value="MEDIUM">Medium</option>
                  <option value="HIGH">High</option>
                  <option value="CRITICAL">Critical</option>
                </select>
              </div>
              <button className="btn btn-primary btn-sm" type="submit">Add role</button>
            </form>
          )}
          <div className="table-wrap">
            <table>
              <thead><tr><th>Code</th><th>Name</th><th>Sensitivity</th><th>Max Duration</th><th>Security Review</th></tr></thead>
              <tbody>
                {roles.map((r) => (
                  <tr key={r.id}>
                    <td className="mono cell-primary">{r.code}</td>
                    <td>{r.name}</td>
                    <td><StatusBadge value={r.sensitivity} /></td>
                    <td className="mono small">{r.maxDurationDays}d</td>
                    <td className="small">{r.requiresSecurityApproval ? 'Required' : 'Manager only'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {subTab === 'sod' && (
        <div className="panel">
          {canEditSod && (
            <form
              className="panel-header"
              style={{ flexWrap: 'wrap' }}
              onSubmit={async (e) => {
                e.preventDefault();
                try {
                  await api('/catalog/sod-rules', {
                    method: 'POST',
                    body: JSON.stringify({ ruleCode: sodCode, roleCodeA: sodA, roleCodeB: sodB, severity: 'CRITICAL', description: sodDesc }),
                  });
                  setSodCode(''); setSodA(''); setSodB(''); setSodDesc('');
                  await onRefresh();
                  onFlash('SoD rule created.');
                } catch (err: unknown) { onFlash((err as Error).message, true); }
              }}
            >
              <div className="row" style={{ flex: 1 }}>
                <input style={{ width: 115 }} value={sodCode} onChange={(e) => setSodCode(e.target.value)} placeholder="SOD-004" required />
                <input style={{ width: 150 }} value={sodA} onChange={(e) => setSodA(e.target.value)} placeholder="ROLE_A" required />
                <input style={{ width: 150 }} value={sodB} onChange={(e) => setSodB(e.target.value)} placeholder="ROLE_B" required />
                <input style={{ flex: 1, minWidth: 180 }} value={sodDesc} onChange={(e) => setSodDesc(e.target.value)} placeholder="Conflict description" required />
              </div>
              <button className="btn btn-primary btn-sm" type="submit">Add rule</button>
            </form>
          )}
          <div className="table-wrap">
            <table>
              <thead><tr><th>Rule</th><th>Conflicting Roles</th><th>Severity</th><th>Description</th></tr></thead>
              <tbody>
                {sodRules.map((s) => (
                  <tr key={s.id}>
                    <td className="mono cell-primary">{s.ruleCode}</td>
                    <td className="mono small">{s.roleCodeA} ↔ {s.roleCodeB}</td>
                    <td><StatusBadge value={s.severity} /></td>
                    <td className="small">{s.description}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {subTab === 'users' && (
        <div className="panel">
          <div className="table-wrap">
            <table>
              <thead><tr><th>Name</th><th>Department</th><th>Role</th><th>Active Entitlements</th></tr></thead>
              <tbody>
                {users.map((u) => (
                  <tr key={u.id}>
                    <td>
                      <div className="cell-primary">{u.displayName}</div>
                      <div className="cell-sub">{u.email}</div>
                    </td>
                    <td className="small">{u.department}</td>
                    <td><StatusBadge value="NEUTRAL" label={formatLabel(u.role)} dot={false} /></td>
                    <td className="mono xs">
                      {u.activeGrants.length ? u.activeGrants.join(', ') : <span className="muted">None</span>}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
};
