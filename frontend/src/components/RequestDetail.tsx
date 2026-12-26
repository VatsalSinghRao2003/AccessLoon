import React, { useState } from 'react';
import { ArrowLeft, AlertTriangle, Check, X, MessageSquare } from 'lucide-react';
import { AccessRequestItem } from '../types';
import { BlastRadiusGraph } from './BlastRadiusGraph';
import { StatusBadge, formatLabel } from './StatusBadge';

interface Props {
  request: AccessRequestItem;
  canApprove: boolean;
  canSeeTrace: boolean;
  decReason: string;
  setDecReason: (v: string) => void;
  decHelpful: string;
  setDecHelpful: (v: string) => void;
  decError: string;
  setDecError: (v: string) => void;
  decBusy: boolean;
  onDecide: (decision: 'APPROVE' | 'REJECT' | 'NEEDS_INFORMATION') => void;
  onBack: () => void;
}

export const RequestDetail: React.FC<Props> = ({
  request: r, canApprove, canSeeTrace,
  decReason, setDecReason, decHelpful, setDecHelpful, decError, setDecError, decBusy,
  onDecide, onBack,
}) => {
  const [section, setSection] = useState<'summary' | 'evidence' | 'trace'>('summary');
  const ev = r.evaluation;
  const terminal = ['APPROVED', 'REJECTED', 'WITHDRAWN'].includes(r.status);

  return (
    <div>
      <button className="btn btn-ghost btn-sm" style={{ marginBottom: 10 }} onClick={onBack}>
        <ArrowLeft size={14} /> Back to requests
      </button>

      <div className="between" style={{ marginBottom: 16 }}>
        <div>
          <div className="row" style={{ gap: 8 }}>
            <h1 style={{ fontSize: 18 }}>{r.roleName}</h1>
            <code className="xs">{r.roleCode}</code>
          </div>
          <div className="muted small" style={{ marginTop: 3 }}>
            {r.targetName} ({r.targetDepartment || '—'}) · {r.applicationName} · {r.durationDays} days
            {r.ticketReference ? ` · ${r.ticketReference}` : ''}
          </div>
        </div>
        <div className="row">
          <StatusBadge value={r.riskBand} label={`${formatLabel(r.riskBand)} risk · ${r.riskScore}`} />
          <StatusBadge value={r.status} />
        </div>
      </div>

      {ev?.guardrails.injectionDetected && (
        <div className="banner banner-error">
          <span className="row" style={{ gap: 6 }}>
            <AlertTriangle size={14} />
            <strong>Input guardrail triggered:</strong> Prompt-override directives neutralized ({ev.guardrails.injectionPatterns.join(', ')}). Escalated to human review.
          </span>
        </div>
      )}

      {ev?.guardrails.piiRedacted && (
        <div className="banner banner-warn">
          <span>
            <strong>PII redacted before analysis:</strong> {ev.guardrails.piiCategories.join(', ')}
          </span>
        </div>
      )}

      <div className="detail-grid">
        {/* Main Column */}
        <div>
          <div className="tab-bar">
            <button className={`tab-btn ${section === 'summary' ? 'active' : ''}`} onClick={() => setSection('summary')}>
              Overview &amp; Rules
            </button>
            <button className={`tab-btn ${section === 'evidence' ? 'active' : ''}`} onClick={() => setSection('evidence')}>
              Policy Evidence {ev ? `(${ev.citations.length})` : ''}
            </button>
            {canSeeTrace && (
              <button className={`tab-btn ${section === 'trace' ? 'active' : ''}`} onClick={() => setSection('trace')}>
                Agent Trace {ev ? `(${ev.trace.length})` : ''}
              </button>
            )}
          </div>

          {!ev ? (
            <div className="panel panel-pad muted">Evaluation data unavailable for this request.</div>
          ) : section === 'summary' ? (
            <div className="grid">
              <div className="panel panel-pad">
                <div className="between" style={{ marginBottom: 8 }}>
                  <span className="panel-title">Executive Assessment</span>
                  <StatusBadge value={ev.suggestedOutcome} label={`Advisory: ${formatLabel(ev.suggestedOutcome)}`} />
                </div>
                <p className="secondary" style={{ fontSize: 13, marginBottom: 12 }}>{ev.summary}</p>
                <div style={{ paddingTop: 10, borderTop: '1px solid var(--border-subtle)' }}>
                  <div className="xs muted" style={{ marginBottom: 3 }}>Business justification</div>
                  <div className="secondary small">{r.justification}</div>
                </div>
              </div>

              <BlastRadiusGraph blastRadius={ev.riskAssessment.blastRadius} />

              <div className="panel">
                <div className="panel-header">
                  <span className="panel-title">Deterministic Policy Rules</span>
                  <span className="xs muted">{ev.riskAssessment.rules.length} evaluated</span>
                </div>
                <div className="table-wrap">
                  <table>
                    <thead><tr><th>Rule</th><th>Result</th><th>Explanation</th></tr></thead>
                    <tbody>
                      {ev.riskAssessment.rules.map((rl, i) => (
                        <tr key={i}>
                          <td className="mono cell-primary" style={{ fontSize: 11.5 }}>{rl.ruleCode}</td>
                          <td><StatusBadge value={rl.outcome} /></td>
                          <td className="small">{rl.explanation}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            </div>
          ) : section === 'evidence' ? (
            <div className="panel">
              <div className="panel-header">
                <span className="panel-title">Verified Policy Citations</span>
                <span className="xs muted">
                  {ev.guardrails.verifiedCitations}/{ev.guardrails.totalCitations} verified · {ev.totalLatencyMs}ms
                </span>
              </div>
              {ev.citations.length === 0 ? (
                <div className="empty-state">No active policy clauses matched this request. Routed to human review.</div>
              ) : (
                <div className="panel-pad grid" style={{ gap: 10 }}>
                  {ev.citations.map((c) => (
                    <div
                      key={c.sourceChunkId}
                      style={{
                        background: 'var(--surface-inset)',
                        border: '1px solid var(--border)',
                        borderRadius: 'var(--radius-sm)',
                        padding: '12px 14px',
                      }}
                    >
                      <div className="between" style={{ marginBottom: 4 }}>
                        <span className="cell-primary small">{c.policyTitle} <span className="muted">({c.policyVersion})</span></span>
                        <span className="xs muted mono">p.{c.pageNumber} · score {c.relevanceScore}</span>
                      </div>
                      <div className="xs muted" style={{ marginBottom: 6 }}>{c.sectionPath}</div>
                      <p className="small secondary" style={{ fontStyle: 'italic' }}>“{c.supportingQuote}”</p>
                    </div>
                  ))}
                </div>
              )}
            </div>
          ) : (
            <div className="panel">
              <div className="panel-header">
                <span className="panel-title">Read-Only Agent Pipeline Trace</span>
                <span className="xs muted">{ev.providerMode} · {ev.totalLatencyMs}ms</span>
              </div>
              <div className="table-wrap">
                <table>
                  <thead><tr><th>Stage</th><th>Agent</th><th>Summary</th><th style={{ textAlign: 'right' }}>Latency</th></tr></thead>
                  <tbody>
                    {ev.trace.map((st, idx) => (
                      <tr key={idx}>
                        <td className="mono xs cell-primary">{st.step}</td>
                        <td className="small">{st.tool}</td>
                        <td className="small">{st.summary}</td>
                        <td className="mono xs muted" style={{ textAlign: 'right' }}>{st.durationMs}ms</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}
        </div>

        {/* Sticky Decision Sidebar */}
        <aside className="sticky-aside grid" style={{ gap: 12 }}>
          <div className="panel panel-pad">
            <h3 style={{ marginBottom: 4 }}>Decision</h3>
            <p className="xs muted" style={{ marginBottom: 12 }}>
              AI is advisory only. Self-approval is blocked server-side.
            </p>

            {canApprove && !terminal ? (
              <>
                {decError && <div className="banner banner-error" style={{ marginBottom: 10 }}>{decError}</div>}
                <div className="field">
                  <label className="label">Rationale (required)</label>
                  <textarea
                    rows={3}
                    value={decReason}
                    onChange={(e) => { setDecReason(e.target.value); if (decError) setDecError(''); }}
                    placeholder="Document your decision or requested details…"
                  />
                </div>
                <div className="field">
                  <label className="label">Assessment quality</label>
                  <select value={decHelpful} onChange={(e) => setDecHelpful(e.target.value)}>
                    <option value="HELPFUL">Helpful</option>
                    <option value="NOT_HELPFUL">Needs improvement</option>
                  </select>
                </div>
                <div className="grid" style={{ gap: 6 }}>
                  <button className="btn btn-approve" disabled={decBusy} onClick={() => onDecide('APPROVE')}>
                    <Check size={14} /> Approve access
                  </button>
                  <button className="btn btn-reject" disabled={decBusy} onClick={() => onDecide('REJECT')}>
                    <X size={14} /> Reject request
                  </button>
                  <button className="btn btn-secondary" disabled={decBusy} onClick={() => onDecide('NEEDS_INFORMATION')}>
                    <MessageSquare size={14} /> Request info
                  </button>
                </div>
              </>
            ) : (
              <div className="small muted">
                {terminal
                  ? `Finalized with status ${formatLabel(r.status)}.`
                  : 'Awaiting authorized reviewer action.'}
              </div>
            )}
          </div>

          <div className="panel">
            <div className="panel-header">
              <span className="panel-title">Decision History</span>
              <span className="xs muted">{r.decisions?.length || 0}</span>
            </div>
            {!r.decisions || r.decisions.length === 0 ? (
              <div className="panel-pad xs muted">No decisions recorded yet.</div>
            ) : (
              <div className="panel-pad grid" style={{ gap: 10 }}>
                {r.decisions.map((d) => (
                  <div key={d.id} style={{ borderBottom: '1px solid var(--border-subtle)', paddingBottom: 8 }}>
                    <div className="between" style={{ marginBottom: 3 }}>
                      <StatusBadge value={d.decision} />
                      <span className="xs muted">{new Date(d.createdAt).toLocaleDateString()}</span>
                    </div>
                    <div className="small secondary">{d.reason}</div>
                    <div className="xs muted" style={{ marginTop: 2 }}>{d.actorEmail} · {formatLabel(d.actorRole)}</div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </aside>
      </div>
    </div>
  );
};
