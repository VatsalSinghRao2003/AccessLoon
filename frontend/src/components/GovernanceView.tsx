import React from 'react';
import { Play } from 'lucide-react';
import { EvalReport } from '../types';
import { StatusBadge } from './StatusBadge';

interface Props {
  evalReport: EvalReport | null;
  busy: boolean;
  onRunEval: () => void;
}

const AGENTS = [
  { name: 'GuardrailAgent', scope: 'Input / Output', access: 'Read-only', role: 'Masks PII & secrets; neutralizes prompt-injection directives.' },
  { name: 'KnowledgeBaseAgent', scope: 'Tenant KB', access: 'Read-only', role: 'Hybrid vector + keyword search with server-side citation verification.' },
  { name: 'RiskGraphAgent', scope: 'Entitlements', access: 'Deterministic', role: 'Evaluates active grants, SoD conflict pairs, sensitivity, and duration.' },
  { name: 'ComplianceReviewAgent', scope: 'Synthesis', access: 'Advisory only', role: 'Produces human-ready executive brief. Zero grant/revoke tools exposed.' },
];

export const GovernanceView: React.FC<Props> = ({ evalReport, busy, onRunEval }) => (
  <div className="grid">
    <div className="panel">
      <div className="panel-header">
        <span className="panel-title">Registered Control Agents</span>
        <StatusBadge value="ACTIVE" label="Read-only enforced" />
      </div>
      <div className="table-wrap">
        <table>
          <thead><tr><th>Agent</th><th>Scope</th><th>Permission</th><th>Responsibility</th></tr></thead>
          <tbody>
            {AGENTS.map((a) => (
              <tr key={a.name}>
                <td className="mono cell-primary">{a.name}</td>
                <td className="small">{a.scope}</td>
                <td><StatusBadge value="PASS" label={a.access} dot={false} /></td>
                <td className="small">{a.role}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>

    <div className="panel">
      <div className="panel-header">
        <div>
          <span className="panel-title">Guardrail &amp; RAG Evaluation Suite</span>
          <div className="xs muted">Live benchmark against this workspace’s knowledge base and guardrail rules.</div>
        </div>
        <button className="btn btn-primary btn-sm" disabled={busy} onClick={onRunEval}>
          <Play size={13} /> {busy ? 'Running…' : 'Run suite'}
        </button>
      </div>

      {!evalReport ? (
        <div className="empty-state">
          Run the suite to measure prompt-injection blocking, PII redaction, benign non-flagging, KB grounding, and out-of-domain refusal.
        </div>
      ) : (
        <>
          <div className="metric-strip cols-3" style={{ margin: 0, border: 'none', borderBottom: '1px solid var(--border)', borderRadius: 0 }}>
            <div className="metric-cell">
              <div className="metric-label">Pass rate</div>
              <div className="metric-value" style={{ color: evalReport.passRatePercent === 100 ? 'var(--green-text)' : 'var(--amber-text)' }}>
                {evalReport.passRatePercent}%
              </div>
            </div>
            <div className="metric-cell">
              <div className="metric-label">Passed cases</div>
              <div className="metric-value">{evalReport.passedCases} / {evalReport.totalCases}</div>
            </div>
            <div className="metric-cell">
              <div className="metric-label">Total latency</div>
              <div className="metric-value">{evalReport.totalLatencyMs}ms</div>
            </div>
          </div>
          <div className="table-wrap">
            <table>
              <thead><tr><th>ID</th><th>Check</th><th>Status</th><th>Measured Result</th><th style={{ textAlign: 'right' }}>Latency</th></tr></thead>
              <tbody>
                {evalReport.cases.map((c) => (
                  <tr key={c.id}>
                    <td className="mono xs cell-primary">{c.id}</td>
                    <td className="small">{c.category}</td>
                    <td><StatusBadge value={c.passed ? 'PASS' : 'FAIL'} /></td>
                    <td className="small">{c.actualOutcome}</td>
                    <td className="mono xs muted" style={{ textAlign: 'right' }}>{c.latencyMs}ms</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}
    </div>
  </div>
);
