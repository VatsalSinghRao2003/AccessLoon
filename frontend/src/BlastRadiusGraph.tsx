import React from 'react';
import { EvaluationData } from './types';

interface Props {
  blastRadius: EvaluationData['riskAssessment']['blastRadius'];
}

export const BlastRadiusGraph: React.FC<Props> = ({ blastRadius }) => {
  const existing = blastRadius.existingRoles || [];
  const requested = blastRadius.requestedRole;
  const hasConflict = (blastRadius.conflictingPairs || []).length > 0;

  const userX = 95;
  const userY = 120;
  const reqX = 435;
  const reqY = 120;

  const existingNodes = existing.map((code, i) => {
    const spread = Math.max(1, existing.length);
    const y = spread === 1 ? 45 : 35 + (i * 155) / (spread - 1);
    return { code, x: 265, y };
  });

  const isConflictingExisting = (code: string) =>
    (blastRadius.conflictingPairs || []).some((pair) => pair.includes(code));

  return (
    <div style={{ background: 'rgba(6,9,19,0.85)', border: '1px solid rgba(148,163,184,0.16)', borderRadius: 12, padding: 12 }}>
      <div className="between" style={{ marginBottom: 6 }}>
        <span className="small" style={{ fontWeight: 700, color: '#99f6e4' }}>
          Entitlement-Risk &amp; SoD Blast-Radius Graph
        </span>
        {hasConflict ? (
          <span className="badge badge-CRITICAL">{blastRadius.conflictingPairs.length} SoD Conflict(s)</span>
        ) : (
          <span className="badge badge-LOW">No SoD Conflict</span>
        )}
      </div>
      <svg viewBox="0 0 540 230" width="100%" height="205" style={{ display: 'block' }}>
        <defs>
          <marker id="arrow-teal" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
            <path d="M 0 1 L 10 5 L 0 9 z" fill="#2dd4bf" />
          </marker>
          <marker id="arrow-rose" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
            <path d="M 0 1 L 10 5 L 0 9 z" fill="#f43f5e" />
          </marker>
        </defs>

        <line x1={userX + 55} y1={userY} x2={reqX - 65} y2={reqY} stroke="#2dd4bf" strokeWidth="1.6" strokeDasharray="5 4" markerEnd="url(#arrow-teal)" />
        <text x={(userX + reqX) / 2} y={userY + 18} textAnchor="middle" fill="#99f6e4" fontSize="9.5">
          requests access
        </text>

        {existingNodes.map((n) => {
          const bad = isConflictingExisting(n.code);
          return (
            <g key={n.code}>
              <line x1={userX + 40} y1={userY - 12} x2={n.x - 62} y2={n.y + 4} stroke="#64748b" strokeWidth="1.5" />
              {bad && (
                <>
                  <line x1={n.x + 62} y1={n.y + 4} x2={reqX - 58} y2={reqY - 12} stroke="#f43f5e" strokeWidth="2.4" markerEnd="url(#arrow-rose)" />
                  <text x={(n.x + reqX) / 2 + 4} y={(n.y + reqY) / 2 - 12} textAnchor="middle" fill="#fda4af" fontSize="9.5" fontWeight="700">
                    SoD CONFLICT
                  </text>
                </>
              )}
              <rect
                x={n.x - 65}
                y={n.y - 18}
                width="130"
                height="36"
                rx="8"
                fill={bad ? 'rgba(244,63,94,0.16)' : 'rgba(30,41,59,0.75)'}
                stroke={bad ? '#f43f5e' : '#64748b'}
                strokeWidth="1.4"
              />
              <text x={n.x} y={n.y - 2} textAnchor="middle" fill="#eef3fb" fontSize="9" fontWeight="700">
                {n.code}
              </text>
              <text x={n.x} y={n.y + 10} textAnchor="middle" fill={bad ? '#fda4af' : '#94a3b8'} fontSize="8">
                EXISTING GRANT
              </text>
            </g>
          );
        })}

        <rect x={userX - 60} y={userY - 22} width="120" height="44" rx="10" fill="rgba(99,102,241,0.18)" stroke="#6366f1" strokeWidth="1.6" />
        <text x={userX} y={userY - 3} textAnchor="middle" fill="#e0e7ff" fontSize="10" fontWeight="700">
          TARGET USER
        </text>
        <text x={userX} y={userY + 11} textAnchor="middle" fill="#c7d2fe" fontSize="8.5">
          {existing.length} active grant(s)
        </text>

        <rect
          x={reqX - 68}
          y={reqY - 24}
          width="136"
          height="48"
          rx="10"
          fill={hasConflict ? 'rgba(244,63,94,0.2)' : 'rgba(45,212,191,0.14)'}
          stroke={hasConflict ? '#f43f5e' : '#2dd4bf'}
          strokeWidth="1.8"
        />
        <text x={reqX} y={reqY - 4} textAnchor="middle" fill="#fff" fontSize="9.5" fontWeight="700">
          {requested}
        </text>
        <text x={reqX} y={reqY + 11} textAnchor="middle" fill={hasConflict ? '#fecdd3' : '#99f6e4'} fontSize="8">
          REQUESTED ROLE
        </text>
      </svg>
    </div>
  );
};
