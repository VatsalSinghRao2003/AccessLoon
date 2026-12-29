import React, { useState } from 'react';
import { AlertTriangle, Sparkles, ShieldAlert, CheckCircle2, RefreshCw, Plus, X } from 'lucide-react';
import { api } from '../api';
import { IncidentAnalysis, Role, SecurityIncident } from '../types';
import { StatusBadge, formatLabel } from './StatusBadge';

interface Props {
  incidents: SecurityIncident[];
  userRole: Role;
  showRaiseModal: boolean;
  setShowRaiseModal: (v: boolean) => void;
  onRefresh: () => Promise<void>;
  onFlash: (msg: string, isErr?: boolean) => void;
}

const CATEGORIES = [
  'UNAUTHORIZED_ACCESS',
  'SOD_VIOLATION',
  'PROMPT_INJECTION',
  'EXCESSIVE_PRIVILEGE',
  'SUSPICIOUS_ACTIVITY',
  'POLICY_BREACH',
];

const SEVERITIES = ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'];

export const IncidentsView: React.FC<Props> = ({
  incidents,
  userRole,
  showRaiseModal,
  setShowRaiseModal,
  onRefresh,
  onFlash,
}) => {
  const canManageStatus = (['MANAGER', 'SECURITY_REVIEWER', 'POLICY_ADMIN'] as Role[]).includes(userRole);
  const canResolveCritical = (['SECURITY_REVIEWER', 'POLICY_ADMIN'] as Role[]).includes(userRole);

  // Selected incident
  const [selected, setSelected] = useState<SecurityIncident | null>(incidents[0] || null);
  const [statusNote, setStatusNote] = useState('');
  const [busy, setBusy] = useState(false);

  // Raise modal form
  const [title, setTitle] = useState('');
  const [category, setCategory] = useState('SUSPICIOUS_ACTIVITY');
  const [severity, setSeverity] = useState('MEDIUM');
  const [description, setDescription] = useState('');
  const [previewAnalysis, setPreviewAnalysis] = useState<IncidentAnalysis | null>(null);
  const [previewBusy, setPreviewBusy] = useState(false);

  // Quick stateless AI Analyzer
  const [triageText, setTriageText] = useState('');
  const [triageResult, setTriageResult] = useState<IncidentAnalysis | null>(null);
  const [triageBusy, setTriageBusy] = useState(false);

  async function runPreview() {
    if (!description.trim()) {
      onFlash('Enter an incident description to analyze with AI.', true);
      return;
    }
    setPreviewBusy(true);
    try {
      const res = await api<IncidentAnalysis>('/incidents/analyze-text', {
        method: 'POST',
        body: JSON.stringify({ title, description }),
      });
      setPreviewAnalysis(res);
      setSeverity(res.recommendedSeverity);
      setCategory(res.suggestedCategory);
    } catch (e: unknown) {
      onFlash((e as Error).message, true);
    } finally {
      setPreviewBusy(false);
    }
  }

  async function runQuickTriage() {
    if (!triageText.trim()) return;
    setTriageBusy(true);
    try {
      const res = await api<IncidentAnalysis>('/incidents/analyze-text', {
        method: 'POST',
        body: JSON.stringify({ title: 'Live AI Triage', description: triageText }),
      });
      setTriageResult(res);
    } catch (e: unknown) {
      onFlash((e as Error).message, true);
    } finally {
      setTriageBusy(false);
    }
  }

  async function submitIncident(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    try {
      const created = await api<SecurityIncident>('/incidents', {
        method: 'POST',
        body: JSON.stringify({ title, category, severity, description }),
      });
      setShowRaiseModal(false);
      setTitle('');
      setDescription('');
      setPreviewAnalysis(null);
      await onRefresh();
      setSelected(created);
      onFlash(`Incident raised and analyzed (${created.severity}, AI risk ${created.aiRiskScore}/100).`);
    } catch (err: unknown) {
      onFlash((err as Error).message, true);
    } finally {
      setBusy(false);
    }
  }

  async function reanalyze(id: string) {
    setBusy(true);
    try {
      const updated = await api<SecurityIncident>(`/incidents/${id}/analyze`, { method: 'POST' });
      setSelected(updated);
      await onRefresh();
      onFlash('AI incident analysis refreshed.');
    } catch (err: unknown) {
      onFlash((err as Error).message, true);
    } finally {
      setBusy(false);
    }
  }

  async function updateStatus(id: string, status: string) {
    setBusy(true);
    try {
      const updated = await api<SecurityIncident>(`/incidents/${id}/status`, {
        method: 'POST',
        body: JSON.stringify({ status, resolutionNote: statusNote || `Status changed to ${status}` }),
      });
      setSelected(updated);
      setStatusNote('');
      await onRefresh();
      onFlash(`Incident status updated to ${formatLabel(status)}.`);
    } catch (err: unknown) {
      onFlash((err as Error).message, true);
    } finally {
      setBusy(false);
    }
  }

  function promoteTriageToIncident() {
    if (!triageResult) return;
    setTitle('Escalated from AI Incident Triage');
    setDescription(triageText);
    setCategory(triageResult.suggestedCategory);
    setSeverity(triageResult.recommendedSeverity);
    setPreviewAnalysis(triageResult);
    setShowRaiseModal(true);
  }

  return (
    <div className="grid" style={{ gap: 16 }}>
      {/* Instant AI Log / Alert Analyzer */}
      <div className="panel panel-pad">
        <div className="between" style={{ marginBottom: 10 }}>
          <div className="row" style={{ gap: 8 }}>
            <Sparkles size={16} color="var(--accent)" />
            <h3 style={{ fontSize: 14 }}>AI Incident Triage &amp; Threat Analyzer</h3>
          </div>
          <button className="btn btn-primary btn-sm" onClick={() => setShowRaiseModal(true)}>
            <Plus size={13} /> Raise Incident
          </button>
        </div>
        <div className="xs muted" style={{ marginBottom: 10 }}>
          Paste suspicious activity, policy violation notes, or alerts. Read-only advisory analysis redacts PII, scans for prompt injection, and cites active tenant policies.
        </div>
        <textarea
          rows={2}
          value={triageText}
          onChange={(e) => setTriageText(e.target.value)}
          placeholder="e.g. User attempted prod admin escalation without ticket approval and ignored SoD conflict warning..."
        />
        <div className="row" style={{ marginTop: 8, gap: 8 }}>
          <button className="btn btn-secondary btn-sm" onClick={runQuickTriage} disabled={triageBusy || !triageText.trim()}>
            <Sparkles size={13} /> {triageBusy ? 'Analyzing…' : 'Analyze with AI'}
          </button>
          {triageResult && (
            <button className="btn btn-primary btn-sm" onClick={promoteTriageToIncident}>
              Raise as Incident
            </button>
          )}
        </div>

        {triageResult && (
          <div className="callout" style={{ marginTop: 12, padding: 12, borderRadius: 'var(--radius-sm)', background: 'var(--surface-inset)', border: '1px solid var(--border)' }}>
            <div className="between" style={{ marginBottom: 6 }}>
              <div className="row" style={{ gap: 8 }}>
                <StatusBadge value={triageResult.recommendedSeverity} label={`${triageResult.recommendedSeverity} · ${triageResult.riskScore}/100`} />
                <span className="mono xs muted">{formatLabel(triageResult.suggestedCategory)}</span>
              </div>
              {triageResult.injectionDetected && <StatusBadge value="CRITICAL" label="Injection neutralized" />}
              {!triageResult.injectionDetected && triageResult.piiRedacted && <StatusBadge value="WARN" label="PII redacted" />}
            </div>
            <div className="small" style={{ marginBottom: 6 }}>{triageResult.summary}</div>
            <div className="xs muted"><strong>Root cause hypothesis:</strong> {triageResult.rootCauseHypothesis}</div>
          </div>
        )}
      </div>

      {/* Incident List + Detail Split */}
      <div className="grid" style={{ gridTemplateColumns: 'minmax(0, 1.15fr) minmax(0, 1fr)', gap: 16 }}>
        <div className="panel">
          <div className="panel-header">
            <span className="panel-title">
              {userRole === 'EMPLOYEE' ? 'My Reported Incidents' : 'Workspace Incident Register'}
            </span>
            <span className="xs muted">{incidents.length} total</span>
          </div>
          {incidents.length === 0 ? (
            <div className="empty-state">No security incidents raised yet.</div>
          ) : (
            <div className="table-wrap">
              <table>
                <thead>
                  <tr><th>Incident</th><th>Severity</th><th>AI Score</th><th>Status</th></tr>
                </thead>
                <tbody>
                  {incidents.map((inc) => (
                    <tr
                      key={inc.id}
                      className="clickable"
                      onClick={() => setSelected(inc)}
                      style={selected?.id === inc.id ? { background: 'var(--accent-soft)' } : undefined}
                    >
                      <td>
                        <div className="cell-primary">{inc.title}</div>
                        <div className="cell-sub">{formatLabel(inc.category)} · {inc.reporterEmail}</div>
                      </td>
                      <td><StatusBadge value={inc.severity} /></td>
                      <td className="mono small">{inc.aiRiskScore}/100</td>
                      <td><StatusBadge value={inc.status} dot={false} /></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>

        <div className="panel panel-pad">
          {!selected ? (
            <div className="empty-state">Select an incident to inspect AI analysis and recommended actions.</div>
          ) : (
            <div className="grid" style={{ gap: 12 }}>
              <div className="between">
                <div>
                  <h3 style={{ fontSize: 14.5 }}>{selected.title}</h3>
                  <div className="xs muted">
                    {formatLabel(selected.category)} · Reported by {selected.reporterEmail}
                  </div>
                </div>
                <button className="btn btn-ghost btn-sm" onClick={() => reanalyze(selected.id)} disabled={busy}>
                  <RefreshCw size={13} /> Re-analyze
                </button>
              </div>

              <div className="row" style={{ gap: 8, flexWrap: 'wrap' }}>
                <StatusBadge value={selected.severity} label={`${selected.severity} · ${selected.aiRiskScore}/100`} />
                <StatusBadge value={selected.status} />
                {selected.injectionDetected && <StatusBadge value="CRITICAL" label="Injection blocked" />}
                {selected.piiRedacted && <StatusBadge value="WARN" label="PII redacted" />}
              </div>

              <div className="small" style={{ padding: 10, background: 'var(--surface-inset)', borderRadius: 'var(--radius-sm)', border: '1px solid var(--border)' }}>
                {selected.description}
              </div>

              {selected.analysis && (
                <>
                  <div>
                    <div className="label">AI Advisory Summary</div>
                    <div className="small muted">{selected.analysis.summary}</div>
                  </div>
                  <div>
                    <div className="label">Root Cause Hypothesis</div>
                    <div className="small muted">{selected.analysis.rootCauseHypothesis}</div>
                  </div>
                  <div>
                    <div className="label">Recommended Human Actions</div>
                    <ul style={{ margin: 0, paddingLeft: 18, display: 'grid', gap: 4 }}>
                      {selected.analysis.recommendedActions.map((act, idx) => (
                        <li key={idx} className="small">{act}</li>
                      ))}
                    </ul>
                  </div>
                  {selected.analysis.citations?.length > 0 && (
                    <div>
                      <div className="label">Verified Policy Citations</div>
                      <div className="grid" style={{ gap: 6 }}>
                        {selected.analysis.citations.slice(0, 2).map((c) => (
                          <div key={c.sourceChunkId} className="xs" style={{ padding: 8, background: 'var(--surface-inset)', border: '1px solid var(--border)', borderRadius: 'var(--radius-xs)' }}>
                            <div className="between" style={{ marginBottom: 2 }}>
                              <strong>{c.policyTitle} ({c.policyVersion})</strong>
                              <span style={{ color: 'var(--green-text)' }}><CheckCircle2 size={11} style={{ verticalAlign: 'middle' }} /> Verified</span>
                            </div>
                            <div className="muted">{c.supportingQuote}</div>
                          </div>
                        ))}
                      </div>
                    </div>
                  )}
                </>
              )}

              {selected.resolutionNote && (
                <div className="xs muted" style={{ borderTop: '1px solid var(--border)', paddingTop: 8 }}>
                  <strong>Resolution Note:</strong> {selected.resolutionNote}
                  {selected.resolvedByEmail ? ` (${selected.resolvedByEmail})` : ''}
                </div>
              )}

              {canManageStatus && (selected.severity !== 'CRITICAL' || canResolveCritical) && (
                <div style={{ borderTop: '1px solid var(--border)', paddingTop: 10 }}>
                  <div className="label">Update Incident Status</div>
                  <input
                    placeholder="Add triage or resolution note…"
                    value={statusNote}
                    onChange={(e) => setStatusNote(e.target.value)}
                    style={{ marginBottom: 8 }}
                  />
                  <div className="row" style={{ gap: 6, flexWrap: 'wrap' }}>
                    <button className="btn btn-secondary btn-sm" disabled={busy} onClick={() => updateStatus(selected.id, 'INVESTIGATING')}>Investigating</button>
                    <button className="btn btn-secondary btn-sm" disabled={busy} onClick={() => updateStatus(selected.id, 'MITIGATED')}>Mitigated</button>
                    <button className="btn btn-approve btn-sm" disabled={busy} onClick={() => updateStatus(selected.id, 'RESOLVED')}>Resolve</button>
                    <button className="btn btn-reject btn-sm" disabled={busy} onClick={() => updateStatus(selected.id, 'DISMISSED')}>Dismiss</button>
                  </div>
                </div>
              )}
              {selected.severity === 'CRITICAL' && userRole === 'MANAGER' && (
                <div className="xs" style={{ color: 'var(--amber-text)' }}>
                  <ShieldAlert size={13} style={{ verticalAlign: 'middle', marginRight: 4 }} />
                  CRITICAL incidents require Security Reviewer or Policy Admin role to update.
                </div>
              )}
            </div>
          )}
        </div>
      </div>

      {/* Raise Incident Modal */}
      {showRaiseModal && (
        <div className="modal-backdrop" onClick={() => setShowRaiseModal(false)}>
          <div className="modal" onClick={(e) => e.stopPropagation()} style={{ maxWidth: 560 }}>
            <div className="modal-header">
              <div className="row" style={{ gap: 8 }}>
                <AlertTriangle size={16} color="var(--amber)" />
                <h3>Raise Security Incident</h3>
              </div>
              <button className="btn btn-ghost btn-sm" onClick={() => setShowRaiseModal(false)}><X size={15} /></button>
            </div>
            <form onSubmit={submitIncident} className="modal-body">
              <div className="field">
                <label className="label">Incident title</label>
                <input value={title} onChange={(e) => setTitle(e.target.value)} placeholder="e.g. Unexpected production admin escalation" required />
              </div>
              <div className="grid grid-2">
                <div className="field">
                  <label className="label">Category</label>
                  <select value={category} onChange={(e) => setCategory(e.target.value)}>
                    {CATEGORIES.map((c) => <option key={c} value={c}>{formatLabel(c)}</option>)}
                  </select>
                </div>
                <div className="field">
                  <label className="label">Severity</label>
                  <select value={severity} onChange={(e) => setSeverity(e.target.value)}>
                    {SEVERITIES.map((s) => <option key={s} value={s}>{formatLabel(s)}</option>)}
                  </select>
                </div>
              </div>
              <div className="field">
                <label className="label">Description / Evidence</label>
                <textarea
                  rows={4}
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                  placeholder="Describe what happened, affected systems, or paste sanitized log snippets..."
                  required
                />
              </div>

              <div className="row" style={{ marginBottom: 12, gap: 8 }}>
                <button type="button" className="btn btn-secondary btn-sm" onClick={runPreview} disabled={previewBusy}>
                  <Sparkles size={13} /> {previewBusy ? 'Analyzing…' : 'Preview AI Analysis'}
                </button>
              </div>

              {previewAnalysis && (
                <div className="small" style={{ marginBottom: 12, padding: 10, borderRadius: 'var(--radius-sm)', background: 'var(--surface-inset)', border: '1px solid var(--border)' }}>
                  <div className="row" style={{ gap: 8, marginBottom: 4 }}>
                    <StatusBadge value={previewAnalysis.recommendedSeverity} label={`${previewAnalysis.recommendedSeverity} · ${previewAnalysis.riskScore}/100`} />
                    <span className="xs muted">{formatLabel(previewAnalysis.suggestedCategory)}</span>
                  </div>
                  <div className="xs muted">{previewAnalysis.summary}</div>
                </div>
              )}

              <div className="row" style={{ justifyContent: 'flex-end', gap: 8 }}>
                <button type="button" className="btn btn-secondary" onClick={() => setShowRaiseModal(false)}>Cancel</button>
                <button type="submit" className="btn btn-primary" disabled={busy}>
                  {busy ? 'Submitting…' : 'Submit & Analyze Incident'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
