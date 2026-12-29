import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  LayoutDashboard, Inbox, BookOpen, Layers, ShieldCheck,
  History, LogOut, Plus, Download, Search, X, Sun, Moon, AlertTriangle, Sparkles,
  Menu, PanelLeftClose, PanelLeftOpen, UserCheck
} from 'lucide-react';
import { api, downloadCsv, getToken, setToken, setWakingListener, startKeepAlive } from './api';
import { AuthScreen, DemoAccount, Template } from './components/AuthScreen';
import { RequestDetail } from './components/RequestDetail';
import { PoliciesView } from './components/PoliciesView';
import { CatalogView } from './components/CatalogView';
import { GovernanceView } from './components/GovernanceView';
import { NewRequestModal } from './components/NewRequestModal';
import { IncidentsView } from './components/IncidentsView';
import { VoiceAssistant } from './components/VoiceAssistant';
import { CommandPalette } from './components/CommandPalette';
import { NotificationBell } from './components/NotificationBell';
import { AdminAccountsView } from './components/AdminAccountsView';
import { StatusBadge, formatLabel } from './components/StatusBadge';
import {
  AccessRequestItem, AccessRole, Analytics, AuditEvent, DirectoryUser,
  EvalReport, ManagedApp, PolicyDoc, Role, RoleBrief, SecurityIncident, SodRule, UserPrincipal
} from './types';

type Tab = 'overview' | 'requests' | 'detail' | 'incidents' | 'policies' | 'catalog' | 'governance' | 'audit' | 'admin-accounts';

export default function App() {
  const [theme, setTheme] = useState<'dark' | 'light'>(() => {
    const saved = localStorage.getItem('accessloom_theme');
    if (saved === 'light' || saved === 'dark') return saved;
    return window.matchMedia?.('(prefers-color-scheme: light)').matches ? 'light' : 'dark';
  });
  const [user, setUser] = useState<UserPrincipal | null>(null);
  const [companyName, setCompanyName] = useState('');
  const [tab, setTab] = useState<Tab>('overview');
  const [authMode, setAuthMode] = useState<'login' | 'onboard'>('login');
  const [demoAccounts, setDemoAccounts] = useState<DemoAccount[]>([]);
  const [templates, setTemplates] = useState<Template[]>([]);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  // Login / Onboarding state
  const [loginEmail, setLoginEmail] = useState('sam.security@example.test');
  const [loginPassword, setLoginPassword] = useState('demo1234');
  const [loginSlug, setLoginSlug] = useState('northstar');
  const [loginBusy, setLoginBusy] = useState(false);

  const [obCompany, setObCompany] = useState('');
  const [obIndustry, setObIndustry] = useState('Financial Services');
  const [obTemplate, setObTemplate] = useState('FINTECH_ENTERPRISE');
  const [obAdminName, setObAdminName] = useState('');
  const [obAdminEmail, setObAdminEmail] = useState('');
  const [obAdminPass, setObAdminPass] = useState('');

  // Domain state
  const [analytics, setAnalytics] = useState<Analytics | null>(null);
  const [requests, setRequests] = useState<AccessRequestItem[]>([]);
  const [selectedReq, setSelectedReq] = useState<AccessRequestItem | null>(null);
  const [policies, setPolicies] = useState<PolicyDoc[]>([]);
  const [apps, setApps] = useState<ManagedApp[]>([]);
  const [roles, setRoles] = useState<AccessRole[]>([]);
  const [sodRules, setSodRules] = useState<SodRule[]>([]);
  const [users, setUsers] = useState<DirectoryUser[]>([]);
  const [auditEvents, setAuditEvents] = useState<AuditEvent[]>([]);
  const [evalReport, setEvalReport] = useState<EvalReport | null>(null);
  const [evalBusy, setEvalBusy] = useState(false);
  const [incidents, setIncidents] = useState<SecurityIncident[]>([]);
  const [roleBrief, setRoleBrief] = useState<RoleBrief | null>(null);
  const [showRaiseIncident, setShowRaiseIncident] = useState(false);
  const [waking, setWaking] = useState(false);
  const [notifSignal, setNotifSignal] = useState(0);
  const sessionGenRef = useRef(0);

  // Filters & Shell state
  const [reqSearch, setReqSearch] = useState('');
  const [riskFilter, setRiskFilter] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [sortBy, setSortBy] = useState<'NEWEST' | 'RISK_DESC' | 'DURATION_DESC'>('NEWEST');
  const [cmdOpen, setCmdOpen] = useState(false);
  const [sidebarCollapsed, setSidebarCollapsed] = useState(false);
  const [mobileNavOpen, setMobileNavOpen] = useState(false);

  // New request modal
  const [showNewReq, setShowNewReq] = useState(false);
  const [nrAppId, setNrAppId] = useState('');
  const [nrRoleId, setNrRoleId] = useState('');
  const [nrJustification, setNrJustification] = useState('');
  const [nrDuration, setNrDuration] = useState(60);
  const [nrTicket, setNrTicket] = useState('');
  const [nrBusy, setNrBusy] = useState(false);

  // Decision panel
  const [decReason, setDecReason] = useState('');
  const [decHelpful, setDecHelpful] = useState('HELPFUL');
  const [decError, setDecError] = useState('');
  const [decBusy, setDecBusy] = useState(false);

  const isEmployee = user?.role === 'EMPLOYEE';
  const canApprove = !!user && (['MANAGER', 'SECURITY_REVIEWER', 'POLICY_ADMIN', 'PLATFORM_OWNER'] as Role[]).includes(user.role);
  const canAdmin = !!user && (['POLICY_ADMIN', 'SECURITY_REVIEWER', 'PLATFORM_OWNER'] as Role[]).includes(user.role);
  const canManageAccounts = !!user && (['POLICY_ADMIN', 'PLATFORM_OWNER'] as Role[]).includes(user.role);
  const canAudit = !!user && (['AUDITOR', 'POLICY_ADMIN', 'SECURITY_REVIEWER', 'PLATFORM_OWNER'] as Role[]).includes(user.role);

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme);
    localStorage.setItem('accessloom_theme', theme);
  }, [theme]);

  const toggleTheme = () => setTheme((prev) => (prev === 'dark' ? 'light' : 'dark'));

  useEffect(() => {
    setWakingListener(setWaking);
    const stopKeepAlive = startKeepAlive();
    api<DemoAccount[]>('/auth/demo-accounts').then(setDemoAccounts).catch(() => {});
    api<Template[]>('/onboarding/templates').then(setTemplates).catch(() => {});
    if (getToken()) {
      api<{ user: UserPrincipal; companyName: string }>('/auth/me')
        .then((res) => { setUser(res.user); setCompanyName(res.companyName); })
        .catch(() => setToken(null));
    }
    const onGlobalKey = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        setCmdOpen((prev) => !prev);
      }
    };
    window.addEventListener('keydown', onGlobalKey);
    return () => {
      stopKeepAlive();
      setWakingListener(null);
      window.removeEventListener('keydown', onGlobalKey);
    };
  }, []);

  useEffect(() => {
    if (user) refreshAll();
  }, [user]);

  const flash = (msg: string, isErr = false) => {
    if (isErr) { setError(msg); setNotice(''); }
    else { setNotice(msg); setError(''); }
  };

  async function refreshAll() {
    if (!user) return;
    const gen = sessionGenRef.current;
    const privileged = (['SECURITY_REVIEWER', 'POLICY_ADMIN', 'AUDITOR', 'PLATFORM_OWNER'] as Role[]).includes(user.role);
    const canSeeUsers = (['SECURITY_REVIEWER', 'POLICY_ADMIN', 'MANAGER', 'AUDITOR', 'PLATFORM_OWNER'] as Role[]).includes(user.role);
    try {
      const [an, reqs, pols, ap, rl, incs, brief] = await Promise.all([
        api<Analytics>('/analytics'),
        api<AccessRequestItem[]>('/access-requests'),
        api<PolicyDoc[]>('/policies'),
        api<ManagedApp[]>('/catalog/applications'),
        api<AccessRole[]>('/catalog/roles'),
        api<SecurityIncident[]>('/incidents').catch(() => [] as SecurityIncident[]),
        api<RoleBrief>('/incidents/ai-brief').catch(() => null),
      ]);
      // Discard stale responses if user logged out or switched accounts mid-flight
      if (gen !== sessionGenRef.current) return;
      setAnalytics(an);
      setRequests(reqs);
      setPolicies(pols);
      setApps(ap);
      setRoles(rl);
      setIncidents(incs);
      setRoleBrief(brief);
      setNotifSignal((s) => s + 1);
      if (privileged) api<SodRule[]>('/catalog/sod-rules').then((d) => { if (gen === sessionGenRef.current) setSodRules(d); }).catch(() => { if (gen === sessionGenRef.current) setSodRules([]); });
      else setSodRules([]);
      if (canSeeUsers) api<DirectoryUser[]>('/catalog/users').then((d) => { if (gen === sessionGenRef.current) setUsers(d); }).catch(() => { if (gen === sessionGenRef.current) setUsers([]); });
      else setUsers([]);
      if (ap.length && !nrAppId) setNrAppId(ap[0].id);
      if (rl.length && !nrRoleId) setNrRoleId(rl[0].id);
    } catch (e: unknown) {
      if (gen === sessionGenRef.current) flash((e as Error).message, true);
    }
  }

  async function handleLogin(e: React.FormEvent, emailOverride?: string) {
    e.preventDefault();
    setError('');
    setLoginBusy(true);
    try {
      const res = await api<{ token: string; user: UserPrincipal; companyName: string }>('/auth/login', {
        method: 'POST',
        body: JSON.stringify({ email: emailOverride || loginEmail, password: loginPassword, tenantSlug: loginSlug }),
      });
      setToken(res.token);
      setUser(res.user);
      setCompanyName(res.companyName);
      setTab('overview');
    } catch (err: unknown) {
      flash((err as Error).message, true);
    } finally {
      setLoginBusy(false);
    }
  }

  async function handleOnboard(e: React.FormEvent) {
    e.preventDefault();
    setError('');
    try {
      const res = await api<{ token: string; user: UserPrincipal; companyName: string; tenantSlug: string }>('/onboarding/register', {
        method: 'POST',
        body: JSON.stringify({
          companyName: obCompany, industry: obIndustry, templateCode: obTemplate,
          adminName: obAdminName, adminEmail: obAdminEmail, adminPassword: obAdminPass,
        }),
      });
      setToken(res.token);
      setUser(res.user);
      setCompanyName(res.companyName);
      setTab('policies');
      flash(`Workspace "${res.companyName}" (${res.tenantSlug}) created.`);
    } catch (err: unknown) {
      flash((err as Error).message, true);
    }
  }

  async function openDetail(id: string) {
    try {
      const detail = await api<AccessRequestItem>(`/access-requests/${id}`);
      setSelectedReq(detail);
      setDecReason('');
      setDecError('');
      setTab('detail');
    } catch (err: unknown) {
      flash((err as Error).message, true);
    }
  }

  async function submitNewRequest(e: React.FormEvent) {
    e.preventDefault();
    setNrBusy(true);
    try {
      const created = await api<AccessRequestItem>('/access-requests', {
        method: 'POST',
        body: JSON.stringify({
          applicationId: nrAppId,
          accessRoleId: nrRoleId,
          justification: nrJustification,
          durationDays: Number(nrDuration),
          ticketReference: nrTicket || undefined,
        }),
      });
      setShowNewReq(false);
      setNrJustification('');
      setNrTicket('');
      await refreshAll();
      setSelectedReq(created);
      setTab('detail');
      flash('Request submitted and evaluated.');
    } catch (err: unknown) {
      flash((err as Error).message, true);
    } finally {
      setNrBusy(false);
    }
  }

  async function submitDecision(decision: 'APPROVE' | 'REJECT' | 'NEEDS_INFORMATION') {
    if (!selectedReq) return;
    setDecError('');
    if (!decReason.trim()) {
      setDecError(decision === 'NEEDS_INFORMATION'
        ? 'Specify what extra information is needed from the requester.'
        : 'Enter a rationale for the audit record.');
      return;
    }
    setDecBusy(true);
    try {
      const updated = await api<AccessRequestItem>(`/access-requests/${selectedReq.id}/decision`, {
        method: 'POST',
        body: JSON.stringify({ decision, reason: decReason, aiHelpful: decHelpful }),
      });
      setSelectedReq(updated);
      setDecReason('');
      await refreshAll();
      flash(`Decision recorded: ${formatLabel(decision)}`);
    } catch (err: unknown) {
      setDecError((err as Error).message);
    } finally {
      setDecBusy(false);
    }
  }

  async function runEvaluation() {
    setEvalBusy(true);
    try {
      const report = await api<EvalReport>('/evaluation/run', { method: 'POST' });
      setEvalReport(report);
      flash(`Evaluation complete: ${report.passedCases}/${report.totalCases} checks passed.`);
    } catch (err: unknown) {
      flash((err as Error).message, true);
    } finally {
      setEvalBusy(false);
    }
  }

  async function loadAudit() {
    try {
      setAuditEvents(await api<AuditEvent[]>('/audit-events'));
    } catch (err: unknown) {
      flash((err as Error).message, true);
    }
  }

  function logout() {
    sessionGenRef.current += 1;
    api('/auth/logout', { method: 'POST' }).catch(() => {});
    setToken(null);
    setUser(null);
    setCompanyName('');
    setAnalytics(null);
    setRequests([]);
    setSelectedReq(null);
    setPolicies([]);
    setApps([]);
    setRoles([]);
    setSodRules([]);
    setUsers([]);
    setAuditEvents([]);
    setEvalReport(null);
    setIncidents([]);
    setRoleBrief(null);
    setTab('overview');
    setError('');
    setNotice('');
  }

  const filteredRequests = useMemo(() => {
    const q = reqSearch.trim().toLowerCase();
    const list = requests.filter((r) => {
      if (riskFilter !== 'ALL' && r.riskBand !== riskFilter) return false;
      if (statusFilter !== 'ALL' && r.status !== statusFilter) return false;
      if (!q) return true;
      return (
        r.targetName.toLowerCase().includes(q) ||
        r.roleCode.toLowerCase().includes(q) ||
        r.roleName.toLowerCase().includes(q) ||
        r.applicationName.toLowerCase().includes(q)
      );
    });
    return [...list].sort((a, b) => {
      if (sortBy === 'RISK_DESC') return b.riskScore - a.riskScore;
      if (sortBy === 'DURATION_DESC') return b.durationDays - a.durationDays;
      return new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime();
    });
  }, [requests, reqSearch, riskFilter, statusFilter, sortBy]);

  if (!user) {
    return (
      <AuthScreen
        authMode={authMode} setAuthMode={setAuthMode} error={error}
        loginSlug={loginSlug} setLoginSlug={setLoginSlug}
        loginEmail={loginEmail} setLoginEmail={setLoginEmail}
        loginPassword={loginPassword} setLoginPassword={setLoginPassword}
        loginBusy={loginBusy} onLogin={handleLogin}
        demoAccounts={demoAccounts} templates={templates}
        obCompany={obCompany} setObCompany={setObCompany}
        obIndustry={obIndustry} setObIndustry={setObIndustry}
        obTemplate={obTemplate} setObTemplate={setObTemplate}
        obAdminName={obAdminName} setObAdminName={setObAdminName}
        obAdminEmail={obAdminEmail} setObAdminEmail={setObAdminEmail}
        obAdminPass={obAdminPass} setObAdminPass={setObAdminPass}
        onOnboard={handleOnboard}
        theme={theme} onToggleTheme={toggleTheme}
      />
    );
  }

  const initials = user.displayName.split(' ').map((s) => s[0]).join('').slice(0, 2).toUpperCase();
  const pageTitle: Record<Tab, string> = {
    overview: isEmployee ? 'My Dashboard' : 'Dashboard',
    requests: isEmployee ? 'My Requests' : user.role === 'MANAGER' ? 'Approvals' : 'Access Requests',
    detail: 'Request Review',
    incidents: isEmployee ? 'Security Issues' : 'Incidents & AI Analyzer',
    policies: 'Policies',
    catalog: 'Applications & Rules',
    governance: 'Controls & Evaluation',
    audit: 'Audit Log',
    'admin-accounts': 'Account Approvals & Users',
  };

  const openIncidentsCount = incidents.filter((i) => i.status === 'OPEN' || i.status === 'INVESTIGATING').length;

  function handleAssistantAction(action: string) {
    if (action === 'NEW_REQUEST') setShowNewReq(true);
    else if (action === 'NEW_INCIDENT') { setTab('incidents'); setShowRaiseIncident(true); }
    else if (action === 'TOGGLE_THEME') toggleTheme();
    else if (action === 'REFRESH') refreshAll();
  }

  function handleAssistantNavigate(targetTab: string) {
    const valid: Tab[] = ['overview', 'requests', 'incidents', 'policies', 'catalog', 'governance', 'audit', 'admin-accounts'];
    if (valid.includes(targetTab as Tab)) {
      setTab(targetTab as Tab);
      setMobileNavOpen(false);
      if (targetTab === 'audit') loadAudit();
    }
  }

  return (
    <div className={`app-shell ${sidebarCollapsed ? 'sidebar-collapsed' : ''}`}>
      <a href="#main-content" className="skip-link">Skip to main content</a>
      <div className={`sidebar-backdrop ${mobileNavOpen ? 'mobile-open' : ''}`} onClick={() => setMobileNavOpen(false)} />
      <aside className={`sidebar ${mobileNavOpen ? 'mobile-open' : ''}`} aria-label="Workspace navigation">
        <div className="brand-row">
          <img src="/logo.svg" alt="AccessLoom" className="brand-logo" width={30} height={30} />
          <div style={{ minWidth: 0 }}>
            <div className="brand-name">AccessLoom</div>
            <div className="brand-tenant">{companyName}</div>
          </div>
        </div>

        <div className="nav-section-label">Workspace</div>
        <button className={`nav-item ${tab === 'overview' ? 'active' : ''}`} onClick={() => setTab('overview')}>
          <LayoutDashboard size={15} /> {isEmployee ? 'My Dashboard' : 'Dashboard'}
        </button>
        <button className={`nav-item ${tab === 'requests' || tab === 'detail' ? 'active' : ''}`} onClick={() => setTab('requests')}>
          <Inbox size={15} /> {isEmployee ? 'My Requests' : user.role === 'MANAGER' ? 'Approvals' : 'Access Requests'}
          {analytics && analytics.pendingRequests > 0 && <span className="nav-badge">{analytics.pendingRequests}</span>}
        </button>
        <button className={`nav-item ${tab === 'incidents' ? 'active' : ''}`} onClick={() => setTab('incidents')}>
          <AlertTriangle size={15} /> {isEmployee ? 'Raise Issue' : 'Incidents & AI'}
          {openIncidentsCount > 0 && <span className="nav-badge">{openIncidentsCount}</span>}
        </button>
        <button className={`nav-item ${tab === 'policies' ? 'active' : ''}`} onClick={() => setTab('policies')}>
          <BookOpen size={15} /> Policies
        </button>

        {(canAdmin || canAudit || canManageAccounts) && (
          <>
            <div className="nav-section-label">Governance</div>
            {canManageAccounts && (
              <button className={`nav-item ${tab === 'admin-accounts' ? 'active' : ''}`} onClick={() => setTab('admin-accounts')}>
                <UserCheck size={15} /> Account Approvals
              </button>
            )}
            {canAdmin && (
              <button className={`nav-item ${tab === 'catalog' ? 'active' : ''}`} onClick={() => setTab('catalog')}>
                <Layers size={15} /> Applications &amp; Rules
              </button>
            )}
            <button className={`nav-item ${tab === 'governance' ? 'active' : ''}`} onClick={() => setTab('governance')}>
              <ShieldCheck size={15} /> Controls &amp; Evaluation
            </button>
            <button className={`nav-item ${tab === 'audit' ? 'active' : ''}`} onClick={() => { setTab('audit'); loadAudit(); }}>
              <History size={15} /> Audit Log
            </button>
          </>
        )}

        <div className="sidebar-footer">
          <div className="user-card">
            <div className="avatar">{initials}</div>
            <div style={{ minWidth: 0 }}>
              <div style={{ fontSize: 12.5, fontWeight: 500, whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                {user.displayName}
              </div>
              <div className="xs muted">{formatLabel(user.role)} · {user.tenantSlug}</div>
            </div>
          </div>
          <button className="nav-item" onClick={logout}>
            <LogOut size={15} /> Sign out
          </button>
        </div>
      </aside>

      <div className="workspace" data-tab={tab}>
        <header className="topbar">
          <div className="row" style={{ gap: 8 }}>
            <button
              type="button"
              className="btn btn-ghost btn-sm mobile-menu-btn"
              onClick={() => setMobileNavOpen((v) => !v)}
              aria-label="Toggle navigation menu"
            >
              <Menu size={16} />
            </button>
            <button
              type="button"
              className="btn btn-ghost btn-sm"
              onClick={() => setSidebarCollapsed((v) => !v)}
              aria-label={sidebarCollapsed ? 'Expand sidebar' : 'Collapse sidebar'}
              title={sidebarCollapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            >
              {sidebarCollapsed ? <PanelLeftOpen size={15} /> : <PanelLeftClose size={15} />}
            </button>
            <h1 style={{ fontSize: 15.5 }}>{pageTitle[tab]}</h1>
          </div>
          <div className="row">
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => setCmdOpen(true)}
              aria-label="Open command palette"
            >
              <Search size={13} /> Search <kbd className="cmd-kbd">⌘K</kbd>
            </button>
            <NotificationBell onNavigate={handleAssistantNavigate} refreshSignal={notifSignal} />
            <button className="btn btn-secondary btn-sm" onClick={toggleTheme} aria-label="Toggle theme">
              {theme === 'dark' ? <><Sun size={13} /> Light</> : <><Moon size={13} /> Dark</>}
            </button>
            {tab === 'requests' && canApprove && (
              <button className="btn btn-secondary btn-sm" onClick={() => downloadCsv('/access-requests/export.csv', 'accessloom-requests.csv').catch((e) => flash(e.message, true))}>
                <Download size={13} /> Export CSV
              </button>
            )}
            {tab === 'audit' && canAudit && (
              <button className="btn btn-secondary btn-sm" onClick={() => downloadCsv('/audit-events/export.csv', 'accessloom-audit.csv').catch((e) => flash(e.message, true))}>
                <Download size={13} /> Export CSV
              </button>
            )}
            <button className="btn btn-primary btn-sm" onClick={() => setShowNewReq(true)}>
              <Plus size={14} /> New request
            </button>
          </div>
        </header>

        <main id="main-content" className="content">
          {waking && (
            <div className="banner" style={{ background: 'var(--amber-soft)', borderColor: 'var(--amber)', color: 'var(--amber-text)' }}>
              <span>Backend is waking up from sleep — retrying automatically…</span>
            </div>
          )}
          {error && (
            <div className="banner banner-error">
              <span>{error}</span>
              <button className="btn btn-ghost btn-sm" onClick={() => setError('')} aria-label="Dismiss"><X size={13} /></button>
            </div>
          )}
          {notice && (
            <div className="banner banner-ok">
              <span>{notice}</span>
              <button className="btn btn-ghost btn-sm" onClick={() => setNotice('')} aria-label="Dismiss"><X size={13} /></button>
            </div>
          )}

          {/* OVERVIEW */}
          {tab === 'overview' && analytics && (
            <>
              {roleBrief && (
                <div className="role-brief-card">
                  <div className="between" style={{ gap: 12, flexWrap: 'wrap' }}>
                    <div>
                      <div className="row" style={{ gap: 6, marginBottom: 3 }}>
                        <Sparkles size={15} color="var(--accent)" />
                        <strong style={{ fontSize: 13.5 }}>{roleBrief.headline}</strong>
                        <span className="status-pill tone-neutral">{formatLabel(roleBrief.role)}</span>
                      </div>
                      <div className="small muted">{roleBrief.summary}</div>
                    </div>
                    <div className="row" style={{ gap: 6, flexWrap: 'wrap' }}>
                      {roleBrief.quickActions.map((qa) => (
                        <button
                          key={qa.label}
                          type="button"
                          className="btn btn-secondary btn-sm"
                          onClick={() => {
                            if (qa.action) handleAssistantAction(qa.action);
                            else if (qa.tab) handleAssistantNavigate(qa.tab);
                          }}
                        >
                          {qa.label}
                        </button>
                      ))}
                    </div>
                  </div>
                  {roleBrief.priorities.length > 0 && (
                    <ul className="role-brief-priorities">
                      {roleBrief.priorities.map((pr, idx) => (
                        <li key={idx} className="xs muted">{pr}</li>
                      ))}
                    </ul>
                  )}
                </div>
              )}
              {isEmployee ? (
                <div className="metric-strip cols-3">
                  <div className="metric-cell">
                    <div className="metric-label">My pending requests</div>
                    <div className="metric-value">{analytics.pendingRequests}</div>
                  </div>
                  <div className="metric-cell">
                    <div className="metric-label">Approved</div>
                    <div className="metric-value" style={{ color: 'var(--green)' }}>{analytics.approvedCount}</div>
                  </div>
                  <div className="metric-cell">
                    <div className="metric-label">Active applications</div>
                    <div className="metric-value">{analytics.applicationsCount}</div>
                    <div className="metric-sub">{analytics.rolesCount} requestable roles</div>
                  </div>
                </div>
              ) : (
                <div className="metric-strip">
                  <div className="metric-cell">
                    <div className="metric-label">Pending reviews</div>
                    <div className="metric-value">{analytics.pendingRequests}</div>
                    <div className="metric-sub">{analytics.totalRequests} total requests</div>
                  </div>
                  <div className="metric-cell">
                    <div className="metric-label">High / Critical risk</div>
                    <div className="metric-value" style={{ color: analytics.highOrCriticalRisk > 0 ? 'var(--red)' : 'var(--text)' }}>
                      {analytics.highOrCriticalRisk}
                    </div>
                    <div className="metric-sub">{analytics.sodRulesCount} active SoD rules</div>
                  </div>
                  <div className="metric-cell">
                    <div className="metric-label">Guardrail blocks</div>
                    <div className="metric-value" style={{ color: analytics.injectionsBlocked > 0 ? 'var(--amber)' : 'var(--text)' }}>
                      {analytics.injectionsBlocked}
                    </div>
                    <div className="metric-sub">Prompt injections neutralized</div>
                  </div>
                  <div className="metric-cell">
                    <div className="metric-label">Policy knowledge base</div>
                    <div className="metric-value">{analytics.activePolicies}</div>
                    <div className="metric-sub">{analytics.totalKnowledgeChunks} indexed clauses</div>
                  </div>
                </div>
              )}

              <div className="panel">
                <div className="panel-header">
                  <span className="panel-title">Recent requests</span>
                  <button className="btn btn-ghost btn-sm" onClick={() => setTab('requests')}>View all</button>
                </div>
                {requests.length === 0 ? (
                  <div className="empty-state">No access requests yet.</div>
                ) : (
                  <div className="table-wrap">
                    <table>
                      <thead>
                        <tr><th>Identity</th><th>Role</th><th>Risk</th><th>Flags</th><th>Status</th></tr>
                      </thead>
                      <tbody>
                        {requests.slice(0, 8).map((r) => (
                          <tr key={r.id} className="clickable" onClick={() => openDetail(r.id)}>
                            <td>
                              <div className="cell-primary">{r.targetName}</div>
                              <div className="cell-sub">{r.targetDepartment || '—'}</div>
                            </td>
                            <td>
                              <div className="mono cell-primary" style={{ fontSize: 12 }}>{r.roleCode}</div>
                              <div className="cell-sub">{r.applicationName}</div>
                            </td>
                            <td><StatusBadge value={r.riskBand} label={`${formatLabel(r.riskBand)} · ${r.riskScore}`} /></td>
                            <td className="small">
                              {r.injectionDetected && <StatusBadge value="CRITICAL" label="Injection blocked" />}
                              {!r.injectionDetected && r.piiRedacted && <StatusBadge value="WARN" label="PII redacted" />}
                              {!r.injectionDetected && !r.piiRedacted && <span className="muted">—</span>}
                            </td>
                            <td><StatusBadge value={r.status} /></td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </div>
            </>
          )}

          {/* REQUESTS */}
          {tab === 'requests' && (
            <>
              <div className="filter-bar">
                <div className="row">
                  <div className="search-input-wrap">
                    <Search size={14} />
                    <input
                      value={reqSearch}
                      onChange={(e) => setReqSearch(e.target.value)}
                      placeholder="Filter by identity, role, or app…"
                    />
                  </div>
                  <select
                    style={{ width: 140, height: 32 }}
                    value={riskFilter}
                    onChange={(e) => setRiskFilter(e.target.value)}
                    aria-label="Filter by risk level"
                  >
                    <option value="ALL">All risk levels</option>
                    <option value="CRITICAL">Critical</option>
                    <option value="HIGH">High</option>
                    <option value="MEDIUM">Medium</option>
                    <option value="LOW">Low</option>
                  </select>
                  <select
                    style={{ width: 156, height: 32 }}
                    value={statusFilter}
                    onChange={(e) => setStatusFilter(e.target.value)}
                    aria-label="Filter by status"
                  >
                    <option value="ALL">All statuses</option>
                    <option value="PENDING_SECURITY">Pending Security</option>
                    <option value="PENDING_MANAGER">Pending Manager</option>
                    <option value="NEEDS_INFORMATION">Needs Info</option>
                    <option value="APPROVED">Approved</option>
                    <option value="REJECTED">Rejected</option>
                  </select>
                  <select
                    style={{ width: 140, height: 32 }}
                    value={sortBy}
                    onChange={(e) => setSortBy(e.target.value as 'NEWEST' | 'RISK_DESC' | 'DURATION_DESC')}
                    aria-label="Sort requests"
                  >
                    <option value="NEWEST">Sort: Newest</option>
                    <option value="RISK_DESC">Sort: Highest Risk</option>
                    <option value="DURATION_DESC">Sort: Longest Duration</option>
                  </select>
                  {(reqSearch || riskFilter !== 'ALL' || statusFilter !== 'ALL') && (
                    <button
                      type="button"
                      className="btn btn-ghost btn-sm"
                      onClick={() => { setReqSearch(''); setRiskFilter('ALL'); setStatusFilter('ALL'); }}
                    >
                      Clear
                    </button>
                  )}
                </div>
                <span className="xs muted">{filteredRequests.length} request{filteredRequests.length === 1 ? '' : 's'}</span>
              </div>

              <div className="panel">
                {filteredRequests.length === 0 ? (
                  <div className="empty-state">No matching requests found.</div>
                ) : (
                  <div className="table-wrap">
                    <table>
                      <thead>
                        <tr><th>Identity</th><th>Role</th><th>Duration</th><th>Risk</th><th>Advisory</th><th>Status</th></tr>
                      </thead>
                      <tbody>
                        {filteredRequests.map((r) => (
                          <tr
                            key={r.id}
                            className="clickable"
                            tabIndex={0}
                            onClick={() => openDetail(r.id)}
                            onKeyDown={(e) => {
                              if (e.key === 'Enter' || e.key === ' ') {
                                e.preventDefault();
                                openDetail(r.id);
                              }
                            }}
                          >
                            <td>
                              <div className="cell-primary">{r.targetName}</div>
                              <div className="cell-sub">{r.requesterEmail}</div>
                            </td>
                            <td>
                              <div className="cell-primary">{r.roleName}</div>
                              <div className="cell-sub mono">{r.roleCode} · {r.applicationName}</div>
                            </td>
                            <td className="mono small">{r.durationDays}d</td>
                            <td><StatusBadge value={r.riskBand} label={`${formatLabel(r.riskBand)} · ${r.riskScore}`} /></td>
                            <td><StatusBadge value={r.suggestedOutcome || ''} dot={false} /></td>
                            <td><StatusBadge value={r.status} /></td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </div>
            </>
          )}

          {/* REQUEST REVIEW */}
          {tab === 'detail' && selectedReq && (
            <RequestDetail
              request={selectedReq}
              canApprove={canApprove}
              canSeeTrace={canAdmin}
              decReason={decReason}
              setDecReason={setDecReason}
              decHelpful={decHelpful}
              setDecHelpful={setDecHelpful}
              decError={decError}
              setDecError={setDecError}
              decBusy={decBusy}
              onDecide={submitDecision}
              onBack={() => setTab('requests')}
            />
          )}

          {/* INCIDENTS & AI ANALYZER */}
          {tab === 'incidents' && (
            <IncidentsView
              incidents={incidents}
              userRole={user.role}
              showRaiseModal={showRaiseIncident}
              setShowRaiseModal={setShowRaiseIncident}
              onRefresh={refreshAll}
              onFlash={flash}
            />
          )}

          {/* ACCOUNT APPROVALS & USER DIRECTORY */}
          {tab === 'admin-accounts' && canManageAccounts && (
            <AdminAccountsView
              currentUserRole={user.role}
              currentUserId={user.userId}
              onFlash={flash}
            />
          )}

          {/* POLICIES */}
          {tab === 'policies' && (
            <PoliciesView policies={policies} canAdmin={canAdmin} onRefresh={refreshAll} onFlash={flash} />
          )}

          {/* CATALOG & RULES */}
          {tab === 'catalog' && canAdmin && (
            <CatalogView
              apps={apps}
              roles={roles}
              sodRules={sodRules}
              users={users}
              isAdmin={user.role === 'POLICY_ADMIN'}
              canEditSod={canAdmin}
              onRefresh={refreshAll}
              onFlash={flash}
            />
          )}

          {/* CONTROLS & EVAL */}
          {tab === 'governance' && (canAdmin || canAudit) && (
            <GovernanceView evalReport={evalReport} busy={evalBusy} onRunEval={runEvaluation} />
          )}

          {/* AUDIT LOG */}
          {tab === 'audit' && canAudit && (
            <div className="panel">
              <div className="panel-header">
                <span className="panel-title">Immutable Audit Events</span>
                <span className="xs muted">{auditEvents.length} event{auditEvents.length === 1 ? '' : 's'}</span>
              </div>
              {auditEvents.length === 0 ? (
                <div className="empty-state">No audit events recorded yet.</div>
              ) : (
                <div className="table-wrap">
                  <table>
                    <thead><tr><th>Timestamp</th><th>Actor</th><th>Action</th><th>Entity</th><th>Correlation ID</th></tr></thead>
                    <tbody>
                      {auditEvents.map((e) => (
                        <tr key={e.id}>
                          <td className="small muted mono">{new Date(e.createdAt).toLocaleString()}</td>
                          <td className="small">{e.actorEmail}</td>
                          <td className="mono xs cell-primary">{e.action}</td>
                          <td className="small">{e.entityType}</td>
                          <td className="mono xs muted">{e.correlationId?.slice(0, 12)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          )}
        </main>
      </div>

      <NewRequestModal
        open={showNewReq}
        onClose={() => setShowNewReq(false)}
        apps={apps}
        roles={roles}
        appId={nrAppId}
        setAppId={setNrAppId}
        roleId={nrRoleId}
        setRoleId={setNrRoleId}
        durationDays={nrDuration}
        setDurationDays={setNrDuration}
        ticketRef={nrTicket}
        setTicketRef={setNrTicket}
        justification={nrJustification}
        setJustification={setNrJustification}
        busy={nrBusy}
        onSubmit={submitNewRequest}
      />

      <VoiceAssistant
        userRole={user.role}
        onNavigate={handleAssistantNavigate}
        onAction={handleAssistantAction}
        onFlash={flash}
      />

      <CommandPalette
        open={cmdOpen}
        onClose={() => setCmdOpen(false)}
        userRole={user.role}
        theme={theme}
        onNavigate={handleAssistantNavigate}
        onAction={handleAssistantAction}
      />
    </div>
  );
}
