import React, { useEffect, useState } from 'react';
import { Moon, Sun } from 'lucide-react';
import { api, warmupBackend } from '../api';
import { formatLabel } from './StatusBadge';

export interface DemoAccount {
  email: string;
  role: string;
  name: string;
  desc: string;
}

export interface Template {
  code: string;
  name: string;
  description: string;
}

interface Props {
  authMode: 'login' | 'onboard';
  setAuthMode: (mode: 'login' | 'onboard') => void;
  error: string;
  loginSlug: string;
  setLoginSlug: (v: string) => void;
  loginEmail: string;
  setLoginEmail: (v: string) => void;
  loginPassword: string;
  setLoginPassword: (v: string) => void;
  loginBusy: boolean;
  onLogin: (e: React.FormEvent, emailOverride?: string) => void;
  demoAccounts: DemoAccount[];
  templates: Template[];
  obCompany: string;
  setObCompany: (v: string) => void;
  obIndustry: string;
  setObIndustry: (v: string) => void;
  obTemplate: string;
  setObTemplate: (v: string) => void;
  obAdminName: string;
  setObAdminName: (v: string) => void;
  obAdminEmail: string;
  setObAdminEmail: (v: string) => void;
  obAdminPass: string;
  setObAdminPass: (v: string) => void;
  onOnboard: (e: React.FormEvent) => void;
  theme: 'dark' | 'light';
  onToggleTheme: () => void;
}

export const AuthScreen: React.FC<Props> = ({
  authMode, setAuthMode, error,
  loginSlug, setLoginSlug, loginEmail, setLoginEmail, loginPassword, setLoginPassword, loginBusy, onLogin,
  demoAccounts, templates,
  obCompany, setObCompany, obIndustry, setObIndustry, obTemplate, setObTemplate,
  obAdminName, setObAdminName, obAdminEmail, setObAdminEmail, obAdminPass, setObAdminPass, onOnboard,
  theme, onToggleTheme,
}) => {
  const [extraMode, setExtraMode] = useState<'none' | 'request-account' | 'verify' | 'activate' | 'forgot' | 'reset'>('none');
  const [flowBusy, setFlowBusy] = useState(false);
  const [flowMsg, setFlowMsg] = useState('');
  const [flowErr, setFlowErr] = useState('');
  const [tokenInput, setTokenInput] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [regName, setRegName] = useState('');
  const [regEmail, setRegEmail] = useState('');
  const [regSlug, setRegSlug] = useState('northstar');
  const [regDept, setRegDept] = useState('');
  const [regRole, setRegRole] = useState('EMPLOYEE');
  const [regJust, setRegJust] = useState('');
  const [forgotEmail, setForgotEmail] = useState('');

  useEffect(() => {
    warmupBackend();
    const params = new URLSearchParams(window.location.search);
    const vt = params.get('verifyToken');
    const at = params.get('activateToken');
    const rt = params.get('resetToken');
    if (vt) { setTokenInput(vt); setExtraMode('verify'); }
    else if (at) { setTokenInput(at); setExtraMode('activate'); }
    else if (rt) { setTokenInput(rt); setExtraMode('reset'); }
  }, []);

  async function submitAccountRequest(e: React.FormEvent) {
    e.preventDefault();
    setFlowBusy(true); setFlowErr(''); setFlowMsg('');
    try {
      const res = await api<{ message: string }>('/registrations', {
        method: 'POST',
        body: JSON.stringify({
          fullName: regName, email: regEmail, workspaceSlug: regSlug,
          department: regDept, requestedRole: regRole, justification: regJust,
        }),
      });
      setFlowMsg(res.message);
      setRegName(''); setRegEmail(''); setRegDept(''); setRegJust('');
    } catch (err: unknown) { setFlowErr((err as Error).message); }
    finally { setFlowBusy(false); }
  }

  async function submitVerify(e: React.FormEvent) {
    e.preventDefault();
    setFlowBusy(true); setFlowErr(''); setFlowMsg('');
    try {
      const res = await api<{ message: string }>('/registrations/verify-email', {
        method: 'POST', body: JSON.stringify({ token: tokenInput }),
      });
      setFlowMsg(res.message);
    } catch (err: unknown) { setFlowErr((err as Error).message); }
    finally { setFlowBusy(false); }
  }

  async function submitActivate(e: React.FormEvent) {
    e.preventDefault();
    setFlowBusy(true); setFlowErr(''); setFlowMsg('');
    try {
      const res = await api<{ message: string }>('/registrations/activate', {
        method: 'POST', body: JSON.stringify({ token: tokenInput, password: newPassword }),
      });
      setFlowMsg(res.message);
      setNewPassword('');
    } catch (err: unknown) { setFlowErr((err as Error).message); }
    finally { setFlowBusy(false); }
  }

  async function submitForgot(e: React.FormEvent) {
    e.preventDefault();
    setFlowBusy(true); setFlowErr(''); setFlowMsg('');
    try {
      const res = await api<{ message: string }>('/auth/forgot-password', {
        method: 'POST', body: JSON.stringify({ email: forgotEmail, workspaceSlug: loginSlug }),
      });
      setFlowMsg(res.message);
    } catch (err: unknown) { setFlowErr((err as Error).message); }
    finally { setFlowBusy(false); }
  }

  async function submitReset(e: React.FormEvent) {
    e.preventDefault();
    setFlowBusy(true); setFlowErr(''); setFlowMsg('');
    try {
      const res = await api<{ message: string }>('/auth/reset-password', {
        method: 'POST', body: JSON.stringify({ token: tokenInput, password: newPassword }),
      });
      setFlowMsg(res.message);
      setNewPassword('');
    } catch (err: unknown) { setFlowErr((err as Error).message); }
    finally { setFlowBusy(false); }
  }

  return (
    <div className="auth-page">
      <div className={`auth-container ${authMode === 'onboard' ? 'wide' : ''}`}>
        <div className="between" style={{ marginBottom: 20 }}>
          <div className="auth-header" style={{ marginBottom: 0 }}>
            <img src="/logo.svg" alt="AccessLoom" className="brand-logo" width={36} height={36} />
            <div>
              <div style={{ fontSize: 16, fontWeight: 600, letterSpacing: '-0.02em' }}>AccessLoom</div>
              <div className="muted small">Identity &amp; Access Governance</div>
            </div>
          </div>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={onToggleTheme}
            aria-label="Toggle theme"
          >
            {theme === 'dark' ? <><Sun size={14} /> Light</> : <><Moon size={14} /> Dark</>}
          </button>
        </div>

        <div className="panel panel-pad">
          <div className="between" style={{ marginBottom: 14 }}>
            <h2 style={{ fontSize: 15 }}>
              {authMode === 'login' ? 'Sign in to workspace' : 'Create organization workspace'}
            </h2>
            <button
              type="button"
              className="btn btn-ghost btn-sm"
              onClick={() => setAuthMode(authMode === 'login' ? 'onboard' : 'login')}
            >
              {authMode === 'login' ? 'New company?' : 'Back to sign in'}
            </button>
          </div>

          {error && <div className="banner banner-error">{error}</div>}

          {flowErr && <div className="banner banner-error">{flowErr}</div>}
          {flowMsg && <div className="banner banner-ok">{flowMsg}</div>}

          {extraMode !== 'none' ? (
            <>
              <div className="between" style={{ marginBottom: 12 }}>
                <span className="small" style={{ fontWeight: 600 }}>
                  {extraMode === 'request-account' ? 'Request Account Access'
                    : extraMode === 'verify' ? 'Verify Email Ownership'
                    : extraMode === 'activate' ? 'Activate Account & Set Password'
                    : extraMode === 'forgot' ? 'Reset Password'
                    : 'Set New Password'}
                </span>
                <button type="button" className="btn btn-ghost btn-sm" onClick={() => { setExtraMode('none'); setFlowErr(''); setFlowMsg(''); }}>
                  Back to sign in
                </button>
              </div>
              {extraMode === 'request-account' && (
                <form onSubmit={submitAccountRequest}>
                  <div className="field"><label className="label">Full name</label><input value={regName} onChange={(e) => setRegName(e.target.value)} required /></div>
                  <div className="field"><label className="label">Work email</label><input type="email" value={regEmail} onChange={(e) => setRegEmail(e.target.value)} required /></div>
                  <div className="grid grid-2">
                    <div className="field"><label className="label">Workspace slug</label><input value={regSlug} onChange={(e) => setRegSlug(e.target.value)} required /></div>
                    <div className="field"><label className="label">Department</label><input value={regDept} onChange={(e) => setRegDept(e.target.value)} /></div>
                  </div>
                  <div className="field">
                    <label className="label">Requested role (preference only)</label>
                    <select value={regRole} onChange={(e) => setRegRole(e.target.value)}>
                      <option value="EMPLOYEE">Employee</option>
                      <option value="MANAGER">Manager</option>
                      <option value="SECURITY_REVIEWER">Security Reviewer</option>
                      <option value="POLICY_ADMIN">Policy Admin</option>
                      <option value="AUDITOR">Auditor</option>
                    </select>
                  </div>
                  <div className="field"><label className="label">Business justification</label><textarea rows={2} minLength={10} value={regJust} onChange={(e) => setRegJust(e.target.value)} required /></div>
                  <button className="btn btn-primary btn-lg" type="submit" disabled={flowBusy} style={{ width: '100%' }}>
                    {flowBusy ? 'Submitting…' : 'Submit Account Request'}
                  </button>
                </form>
              )}
              {extraMode === 'verify' && (
                <form onSubmit={submitVerify}>
                  <div className="field"><label className="label">Verification token</label><input value={tokenInput} onChange={(e) => setTokenInput(e.target.value)} required /></div>
                  <button className="btn btn-primary btn-lg" type="submit" disabled={flowBusy} style={{ width: '100%' }}>Verify Email</button>
                </form>
              )}
              {extraMode === 'activate' && (
                <form onSubmit={submitActivate}>
                  <div className="field"><label className="label">Activation token</label><input value={tokenInput} onChange={(e) => setTokenInput(e.target.value)} required /></div>
                  <div className="field"><label className="label">New password (min 8 chars)</label><input type="password" minLength={8} value={newPassword} onChange={(e) => setNewPassword(e.target.value)} required /></div>
                  <button className="btn btn-primary btn-lg" type="submit" disabled={flowBusy} style={{ width: '100%' }}>Activate Account</button>
                </form>
              )}
              {extraMode === 'forgot' && (
                <form onSubmit={submitForgot}>
                  <div className="field"><label className="label">Work email</label><input type="email" value={forgotEmail} onChange={(e) => setForgotEmail(e.target.value)} required /></div>
                  <button className="btn btn-primary btn-lg" type="submit" disabled={flowBusy} style={{ width: '100%' }}>Send Reset Link</button>
                </form>
              )}
              {extraMode === 'reset' && (
                <form onSubmit={submitReset}>
                  <div className="field"><label className="label">Reset token</label><input value={tokenInput} onChange={(e) => setTokenInput(e.target.value)} required /></div>
                  <div className="field"><label className="label">New password (min 8 chars)</label><input type="password" minLength={8} value={newPassword} onChange={(e) => setNewPassword(e.target.value)} required /></div>
                  <button className="btn btn-primary btn-lg" type="submit" disabled={flowBusy} style={{ width: '100%' }}>Update Password</button>
                </form>
              )}
            </>
          ) : authMode === 'login' ? (
            <>
              <form onSubmit={onLogin}>
                <div className="field">
                  <label className="label">Workspace</label>
                  <input value={loginSlug} onChange={(e) => setLoginSlug(e.target.value)} placeholder="northstar" />
                </div>
                <div className="field">
                  <label className="label">Email</label>
                  <input type="email" value={loginEmail} onChange={(e) => setLoginEmail(e.target.value)} required autoComplete="username" />
                </div>
                <div className="field">
                  <label className="label">Password</label>
                  <input type="password" value={loginPassword} onChange={(e) => setLoginPassword(e.target.value)} required autoComplete="current-password" />
                </div>
                <button className="btn btn-primary btn-lg" type="submit" disabled={loginBusy} style={{ width: '100%' }}>
                  {loginBusy ? 'Signing in…' : 'Sign in'}
                </button>
              </form>

              <div className="between" style={{ marginTop: 10 }}>
                <button type="button" className="btn btn-ghost btn-sm" onClick={() => setExtraMode('request-account')}>Request account access</button>
                <button type="button" className="btn btn-ghost btn-sm" onClick={() => setExtraMode('forgot')}>Forgot password?</button>
              </div>

              {demoAccounts.length > 0 && (
                <>
                  <div className="auth-divider">Demo accounts · northstar</div>
                  <div className="grid" style={{ gap: 6 }}>
                    {demoAccounts.map((d) => (
                      <button
                        key={d.email}
                        type="button"
                        className="demo-row"
                        disabled={loginBusy}
                        onClick={(e) => {
                          setLoginSlug('northstar');
                          setLoginEmail(d.email);
                          onLogin(e, d.email);
                        }}
                      >
                        <div>
                          <div style={{ fontSize: 12.5, fontWeight: 500 }}>{d.name}</div>
                          <div className="xs muted">{d.email}</div>
                        </div>
                        <span className="status-pill tone-neutral">{formatLabel(d.role)}</span>
                      </button>
                    ))}
                  </div>
                </>
              )}
            </>
          ) : (
            <form onSubmit={onOnboard}>
              <div className="grid grid-2">
                <div className="field">
                  <label className="label">Organization name</label>
                  <input value={obCompany} onChange={(e) => setObCompany(e.target.value)} placeholder="Acme Corp" required />
                </div>
                <div className="field">
                  <label className="label">Industry</label>
                  <input value={obIndustry} onChange={(e) => setObIndustry(e.target.value)} placeholder="Financial Services" />
                </div>
              </div>

              <div className="field">
                <label className="label">Baseline template</label>
                <div className="grid grid-2" style={{ gap: 8 }}>
                  {templates.map((t) => {
                    const selected = obTemplate === t.code;
                    return (
                      <button
                        type="button"
                        key={t.code}
                        onClick={() => setObTemplate(t.code)}
                        style={{
                          textAlign: 'left',
                          padding: '10px 12px',
                          borderRadius: 'var(--radius-sm)',
                          cursor: 'pointer',
                          background: selected ? 'var(--accent-soft)' : 'var(--surface-inset)',
                          border: `1px solid ${selected ? 'var(--accent)' : 'var(--border)'}`,
                          color: 'var(--text)',
                        }}
                      >
                        <div style={{ fontSize: 12.5, fontWeight: 600 }}>{t.name}</div>
                        <div className="xs muted" style={{ marginTop: 2 }}>{t.description}</div>
                      </button>
                    );
                  })}
                </div>
              </div>

              <div className="grid grid-2">
                <div className="field">
                  <label className="label">Admin name</label>
                  <input value={obAdminName} onChange={(e) => setObAdminName(e.target.value)} required />
                </div>
                <div className="field">
                  <label className="label">Admin email</label>
                  <input type="email" value={obAdminEmail} onChange={(e) => setObAdminEmail(e.target.value)} required />
                </div>
              </div>

              <div className="field">
                <label className="label">Admin password</label>
                <input type="password" value={obAdminPass} onChange={(e) => setObAdminPass(e.target.value)} required minLength={6} placeholder="At least 6 characters" />
              </div>

              <button className="btn btn-primary btn-lg" type="submit" style={{ width: '100%' }}>
                Create workspace
              </button>
            </form>
          )}
        </div>

        <div className="xs muted" style={{ textAlign: 'center', marginTop: 14 }}>
          Demo environment uses synthetic data · Password for seeded accounts: <code>demo1234</code>
        </div>
      </div>
    </div>
  );
};
