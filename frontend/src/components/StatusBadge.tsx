import React from 'react';

type Tone = 'green' | 'amber' | 'orange' | 'red' | 'teal' | 'neutral';

const TONE_MAP: Record<string, Tone> = {
  LOW: 'green',
  PASS: 'green',
  APPROVED: 'green',
  APPROVE: 'green',
  ACTIVE: 'green',
  MEDIUM: 'amber',
  WARN: 'amber',
  PENDING_MANAGER: 'amber',
  NEEDS_INFORMATION: 'amber',
  NEEDS_HUMAN_REVIEW: 'amber',
  HIGH: 'orange',
  PENDING_SECURITY: 'orange',
  CRITICAL: 'red',
  FAIL: 'red',
  REJECTED: 'red',
  REJECT: 'red',
  FAILED: 'red',
  INSUFFICIENT_EVIDENCE: 'amber',
  ARCHIVED: 'neutral',
  WITHDRAWN: 'neutral',
  SUBMITTED: 'teal',
};

const LABEL_MAP: Record<string, string> = {
  PENDING_MANAGER: 'Pending Manager',
  PENDING_SECURITY: 'Pending Security',
  NEEDS_INFORMATION: 'Needs Info',
  NEEDS_HUMAN_REVIEW: 'Human Review',
  INSUFFICIENT_EVIDENCE: 'No Policy Match',
  SECURITY_REVIEWER: 'Security',
  POLICY_ADMIN: 'Admin',
  EMPLOYEE: 'Employee',
  MANAGER: 'Manager',
  AUDITOR: 'Auditor',
};

export function formatLabel(value: string): string {
  if (!value) return '—';
  if (LABEL_MAP[value]) return LABEL_MAP[value];
  return value
    .replace(/_/g, ' ')
    .toLowerCase()
    .replace(/\b\w/g, (c) => c.toUpperCase());
}

export const StatusBadge: React.FC<{ value?: string; label?: string; dot?: boolean }> = ({
  value = '',
  label,
  dot = true,
}) => {
  const tone: Tone = TONE_MAP[value.toUpperCase()] || 'neutral';
  return (
    <span className={`status-pill tone-${tone}`}>
      {dot && <span className="status-dot" />}
      {label ?? formatLabel(value)}
    </span>
  );
};
