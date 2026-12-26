import React, { useEffect } from 'react';
import { Building2, Lock, ShieldCheck, Sparkles, ArrowRight } from 'lucide-react';
import { warmupBackend } from '../api';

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
}

export const AuthScreen: React.FC<Props> = ({
  authMode, setAuthMode, error,
  loginSlug, setLoginSlug, loginEmail, setLoginEmail, loginPassword, setLoginPassword, loginBusy, onLogin,
  demoAccounts, templates,
  obCompany, setObCompany, obIndustry, setObIndustry, obTemplate, setObTemplate,
  obAdminName, setObAdminName, obAdminEmail, setObAdminEmail, obAdminPass, setObAdminPass, onOnboard,
}) => {
  useEffect(() => {
    warmupBackend();
  }, []);

  return (
    <div className="auth-shell">
      <header className="between" style={{ marginBottom: '2.25rem' }}>
        <div className="row" style={{ gap: '0.9rem' }}>
          <img src="/logo.svg" alt="AccessLoom logo" className="brand-logo" width={48} height={48} />
          <div>
            <h1 className="brand-wordmark" style={{ margin: 0, fontSize: '1.75rem', lineHeight: 1.15 }}>
              AccessLoom
            </h1>
            <div className="muted small">Weaving Policies, Risk Graphs &amp; AI Governance</div>
          </div>
        </div>
        <div className="row">
          <button
            className={`btn ${authMode === 'login' ? 'btn-primary' : 'btn-ghost'}`}
            onClick={() => setAuthMode('login')}
          >
            Sign In
          </button>
          <button
            className={`btn ${authMode === 'onboard' ? 'btn-primary' : 'btn-ghost'}`}
            onClick={() => setAuthMode('onboard')}
          >
            <Building2 size={15} /> Onboard Any Company
          </button>
        </div>
      </header>

      <div className="row" style={{ marginBottom: '1.6rem', gap: '0.55rem' }}>
        <span className="trust-pill"><Lock size={12} color="#2dd4bf" /> Tenant-Isolated JWT Auth</span>
        <span className="trust-pill"><ShieldCheck size={12} color="#818cf8" /> Zero Auto-Provisioning</span>
        <span className="trust-pill"><Sparkles size={12} color="#2dd4bf" /> 4 Read-Only Policy Agents</span>
      </div>

      {error && <div className="error-box" style={{ marginBottom: 14 }}>{error}</div>}

      {authMode === 'login' ? (
        <div className="grid grid-2" style={{ alignItems: 'start' }}>
          <div className="card">
            <h2 style={{ margin: '0 0 0.25rem', fontSize: '1.25rem' }}>Sign in to Workspace</h2>
            <p className="muted small" style={{ margin: '0 0 1.1rem' }}>
              Connect to your organization&apos;s isolated governance workspace.
            </p>
            <form onSubmit={onLogin}>
              <div className="field">
                <label className="label">Workspace Slug</label>
                <input value={loginSlug} onChange={(e) => setLoginSlug(e.target.value)} placeholder="northstar" />
              </div>
              <div className="field">
                <label className="label">Work Email</label>
                <input type="email" value={loginEmail} onChange={(e) => setLoginEmail(e.target.value)} required />
              </div>
              <div className="field">
                <label className="label">Password</label>
                <input type="password" value={loginPassword} onChange={(e) => setLoginPassword(e.target.value)} required />
              </div>
              <button className="btn btn-primary" type="submit" disabled={loginBusy} style={{ width: '100%', justifyContent: 'center', marginTop: 4 }}>
                {loginBusy ? 'Signing in...' : <>Sign In <ArrowRight size={15} /></>}
              </button>
            </form>
          </div>

          <div className="card">
            <div className="between" style={{ marginBottom: '0.25rem' }}>
              <h3 style={{ margin: 0, fontSize: '1.05rem' }}>Try Demo Personas</h3>
              <span className="badge badge-INFO">northstar</span>
            </div>
            <p className="muted small" style={{ margin: '0 0 0.9rem' }}>
              One-click synthetic login. Demo password: <code>demo1234</code>
            </p>
            <div className="grid" style={{ gap: '0.5rem' }}>
              {demoAccounts.map((d) => (
                <button
                  key={d.email}
                  className="btn btn-ghost persona-btn"
                  disabled={loginBusy}
                  onClick={(e) => {
                    setLoginSlug('northstar');
                    setLoginEmail(d.email);
                    onLogin(e, d.email);
                  }}
                >
                  <div>
                    <div style={{ fontWeight: 600, display: 'flex', alignItems: 'center', gap: 6, flexWrap: 'wrap' }}>
                      {d.name} <span className="badge badge-INFO">{d.role}</span>
                    </div>
                    <div className="muted small">{d.desc}</div>
                  </div>
                  <ArrowRight size={14} color="#94a3b8" />
                </button>
              ))}
            </div>
          </div>
        </div>
      ) : (
        <div className="card">
          <h2 style={{ margin: '0 0 0.25rem', fontSize: '1.25rem' }}>Company-in-a-Box Onboarding</h2>
          <p className="muted small" style={{ margin: '0 0 1.2rem' }}>
            Create an isolated workspace for any organization, pick a starter template or blank slate, and upload your own policies.
          </p>
          <form onSubmit={onOnboard} className="grid grid-2">
            <div className="field">
              <label className="label">Company Name</label>
              <input value={obCompany} onChange={(e) => setObCompany(e.target.value)} placeholder="Acme FinServe" required />
            </div>
            <div className="field">
              <label className="label">Industry</label>
              <input value={obIndustry} onChange={(e) => setObIndustry(e.target.value)} placeholder="Financial Services" />
            </div>
            <div className="field" style={{ gridColumn: '1 / -1' }}>
              <label className="label">Starter Governance Template</label>
              <div className="grid grid-2">
                {templates.map((t) => (
                  <button
                    type="button"
                    key={t.code}
                    className="card"
                    onClick={() => setObTemplate(t.code)}
                    style={{
                      textAlign: 'left',
                      cursor: 'pointer',
                      padding: '0.9rem 1rem',
                      borderColor: obTemplate === t.code ? '#2dd4bf' : 'rgba(148,163,184,0.16)',
                      background: obTemplate === t.code ? 'rgba(45,212,191,0.08)' : 'rgba(6,9,19,0.55)',
                    }}
                  >
                    <div style={{ fontWeight: 700, color: '#eef3fb', marginBottom: 2 }}>{t.name}</div>
                    <div className="muted small">{t.description}</div>
                  </button>
                ))}
              </div>
            </div>
            <div className="field">
              <label className="label">Admin Full Name</label>
              <input value={obAdminName} onChange={(e) => setObAdminName(e.target.value)} required />
            </div>
            <div className="field">
              <label className="label">Admin Email</label>
              <input type="email" value={obAdminEmail} onChange={(e) => setObAdminEmail(e.target.value)} required />
            </div>
            <div className="field">
              <label className="label">Admin Password (min 6 chars)</label>
              <input type="password" value={obAdminPass} onChange={(e) => setObAdminPass(e.target.value)} required minLength={6} />
            </div>
            <div style={{ display: 'flex', alignItems: 'end', marginBottom: '0.85rem' }}>
              <button className="btn btn-primary" type="submit" style={{ width: '100%', justifyContent: 'center' }}>
                Create Isolated Workspace <ArrowRight size={15} />
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};
