export type Role = 'EMPLOYEE' | 'MANAGER' | 'SECURITY_REVIEWER' | 'POLICY_ADMIN' | 'AUDITOR';

export interface UserPrincipal {
  userId: string;
  tenantId: string;
  tenantSlug: string;
  email: string;
  displayName: string;
  department: string;
  role: Role;
}

export interface Analytics {
  totalRequests: number;
  pendingRequests: number;
  highOrCriticalRisk: number;
  injectionsBlocked: number;
  approvedCount: number;
  rejectedCount: number;
  activePolicies: number;
  totalKnowledgeChunks: number;
  sodRulesCount: number;
  applicationsCount: number;
  rolesCount: number;
}

export interface AccessRequestItem {
  id: string;
  requesterName: string;
  requesterEmail: string;
  targetName: string;
  targetDepartment: string;
  applicationName: string;
  applicationCode: string;
  roleName: string;
  roleCode: string;
  justification: string;
  durationDays: number;
  ticketReference?: string;
  status: string;
  riskBand: string;
  riskScore: number;
  securityApprovalRequired: boolean;
  injectionDetected: boolean;
  piiRedacted: boolean;
  suggestedOutcome?: string;
  createdAt: string;
  evaluation?: EvaluationData;
  decisions?: ApprovalDecision[];
}

export interface ApprovalDecision {
  id: string;
  actorEmail: string;
  actorRole: string;
  decision: string;
  reason: string;
  aiHelpful?: string;
  createdAt: string;
}

export interface EvaluationData {
  suggestedOutcome: string;
  providerMode: string;
  summary: string;
  riskFlags: string[];
  missingInformation: string[];
  totalLatencyMs: number;
  citations: {
    sourceChunkId: string;
    policyTitle: string;
    policyVersion: string;
    pageNumber: number;
    sectionPath: string;
    supportingQuote: string;
    relevanceScore: number;
    verified: boolean;
  }[];
  trace: { step: string; tool: string; summary: string; durationMs: number }[];
  guardrails: {
    injectionDetected: boolean;
    injectionPatterns: string[];
    piiRedacted: boolean;
    piiCategories: string[];
    totalCitations: number;
    verifiedCitations: number;
    policyChunkInjectionNeutralized: boolean;
  };
  riskAssessment: {
    riskBand: string;
    riskScore: number;
    managerApprovalRequired: boolean;
    securityApprovalRequired: boolean;
    rules: { ruleCode: string; outcome: string; severity: string; explanation: string }[];
    blastRadius: {
      existingRoles: string[];
      requestedRole: string;
      conflictingPairs: string[];
      nodes: { id: string; label: string; type: string; riskLevel: string }[];
      edges: { from: string; to: string; label: string; severity: string }[];
    };
  };
}

export interface PolicyDoc {
  id: string;
  title: string;
  category: string;
  versionLabel: string;
  applicationCode?: string;
  status: string;
  fileName: string;
  chunkCount: number;
  flaggedChunks: number;
  errorMessage?: string;
  createdAt: string;
}

export interface ManagedApp {
  id: string;
  code: string;
  name: string;
  category: string;
  description: string;
}

export interface AccessRole {
  id: string;
  applicationId: string;
  code: string;
  name: string;
  description: string;
  sensitivity: 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';
  allowedDepartments?: string;
  maxDurationDays: number;
  requiresSecurityApproval: boolean;
}

export interface SodRule {
  id: string;
  ruleCode: string;
  roleCodeA: string;
  roleCodeB: string;
  severity: string;
  description: string;
  controlGuidance?: string;
  enabled: boolean;
}

export interface DirectoryUser {
  id: string;
  email: string;
  displayName: string;
  department: string;
  jobTitle: string;
  role: Role;
  activeGrants: string[];
}

export interface EvalReport {
  totalCases: number;
  passedCases: number;
  passRatePercent: number;
  totalLatencyMs: number;
  ranAt: string;
  cases: { id: string; category: string; prompt: string; passed: boolean; actualOutcome: string; latencyMs: number }[];
}

export interface AuditEvent {
  id: string;
  actorEmail: string;
  action: string;
  entityType: string;
  entityId: string;
  correlationId: string;
  detailsJson: string;
  createdAt: string;
}
