import React from 'react';
import { EvaluationData } from '../types';
import { StatusBadge } from './StatusBadge';

interface Props {
  blastRadius: EvaluationData['riskAssessment']['blastRadius'];
}

export const BlastRadiusGraph: React.FC<Props> = ({ blastRadius }) => {
  const existing = blastRadius.existingRoles || [];
  const requested = blastRadius.requestedRole;
  const conflictCount = (blastRadius.conflictingPairs || []).length;
  const hasConflict = conflictCount > 0;

  const userX = 88;
  const userY = 108;
  const reqX = 438;
  const reqY = 108;

  const existingNodes = existing.map((code, i) => {
    const spread = Math.max(1, existing.length);
    const y = spread === 1 ? 52 : 42 + (i * 130) / (spread - 1);
    return { code, x: 263, y };
  });

  const isConflicting = (code: string) =>
    (blastRadius.conflictingPairs || []).some((pair) => pair.includes(code));

  return (
    <div style={{ background: 'var(--surface-inset)', border: '1px solid var(--border)', borderRadius: 'var(--radius)', padding: 12 }}>
      <div className="between" style={{ marginBottom: 8 }}>
        <span className="small" style={{ fontWeight: 600, color: 'var(--text)' }}>Entitlement Graph</span>
        <StatusBadge
          value={hasConflict ? 'CRITICAL' : 'LOW'}
          label={hasConflict ? `${conflictCount} SoD Conflict${conflictCount > 1 ? 's' : ''}` : 'No Conflicts'}
        />
      </div>
      <svg viewBox="0 0 530 212" width="100%" height="196" style={{ display: 'block' }}>
        <defs>
          <marker id="ag-muted" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="5.5" markerHeight="5.5" orient="auto">
            <path d="M 0 1 L 10 5 L 0 9 z" fill="var(--graph-edge)" />
          </marker>
          <marker id="ag-teal" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="5.5" markerHeight="5.5" orient="auto">
            <path d="M 0 1 L 10 5 L 0 9 z" fill="var(--accent)" />
          </marker>
          <marker id="ag-red" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="5.5" markerHeight="5.5" orient="auto">
            <path d="M 0 1 L 10 5 L 0 9 z" fill="var(--red)" />
          </marker>
        </defs>

        {/* User -> Requested Role */}
        <line x1={userX + 58} y1={userY} x2={reqX - 68} y2={reqY} stroke="var(--accent)" strokeWidth="1.25" strokeDasharray="4 3" markerEnd="url(#ag-teal)" />
        <text x={(userX + reqX) / 2} y={userY + 16} textAnchor="middle" fill="var(--text-muted)" fontSize="9.5">
          requested grant
        </text>

        {/* Existing grants + conflict edges */}
        {existingNodes.map((n) => {
          const bad = isConflicting(n.code);
          return (
            <g key={n.code}>
              <line x1={userX + 42} y1={userY - 10} x2={n.x - 66} y2={n.y} stroke="var(--graph-edge)" strokeWidth="1.25" markerEnd="url(#ag-muted)" />
              {bad && (
                <>
                  <line x1={n.x + 66} y1={n.y} x2={reqX - 64} y2={reqY - 12} stroke="var(--red)" strokeWidth="1.8" markerEnd="url(#ag-red)" />
                  <text x={(n.x + reqX) / 2} y={(n.y + reqY) / 2 - 12} textAnchor="middle" fill="var(--red-text)" fontSize="9" fontWeight="600">
                    SoD conflict
                  </text>
                </>
              )}
              <rect
                x={n.x - 64}
                y={n.y - 17}
                width="128"
                height="34"
                rx="6"
                fill="var(--surface)"
                stroke={bad ? 'var(--red)' : 'var(--border)'}
                strokeWidth="1.2"
              />
              <text x={n.x} y={n.y - 2} textAnchor="middle" fill="var(--text)" fontSize="9" fontWeight="600" fontFamily="ui-monospace, monospace">
                {n.code}
              </text>
              <text x={n.x} y={n.y + 10} textAnchor="middle" fill={bad ? 'var(--red-text)' : 'var(--text-muted)'} fontSize="8">
                Active entitlement
              </text>
            </g>
          );
        })}

        {/* Subject User */}
        <rect x={userX - 58} y={userY - 21} width="116" height="42" rx="6" fill="var(--surface)" stroke="var(--border)" strokeWidth="1.2" />
        <text x={userX} y={userY - 2} textAnchor="middle" fill="var(--text)" fontSize="9.5" fontWeight="600">
          Identity
        </text>
        <text x={userX} y={userY + 11} textAnchor="middle" fill="var(--text-muted)" fontSize="8.5">
          {existing.length} active role{existing.length === 1 ? '' : 's'}
        </text>

        {/* Requested Role */}
        <rect
          x={reqX - 66}
          y={reqY - 22}
          width="132"
          height="44"
          rx="6"
          fill="var(--surface)"
          stroke={hasConflict ? 'var(--red)' : 'var(--accent)'}
          strokeWidth="1.5"
        />
        <text x={reqX} y={reqY - 3} textAnchor="middle" fill="var(--text)" fontSize="9" fontWeight="600" fontFamily="ui-monospace, monospace">
          {requested}
        </text>
        <text x={reqX} y={reqY + 10} textAnchor="middle" fill={hasConflict ? 'var(--red-text)' : 'var(--teal-text)'} fontSize="8">
          Requested role
        </text>
      </svg>
    </div>
  );
};
