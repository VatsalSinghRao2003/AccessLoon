import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  Search, LayoutDashboard, Inbox, AlertTriangle, BookOpen,
  Layers, ShieldCheck, History, Plus, Sun, Moon, RefreshCw
} from 'lucide-react';
import { Role } from '../types';

export interface CommandItem {
  id: string;
  label: string;
  category: string;
  icon: React.ReactNode;
  shortcut?: string;
  run: () => void;
}

interface Props {
  open: boolean;
  onClose: () => void;
  userRole: Role;
  theme: 'dark' | 'light';
  onNavigate: (tab: string) => void;
  onAction: (action: string) => void;
}

export const CommandPalette: React.FC<Props> = ({
  open, onClose, userRole, theme, onNavigate, onAction
}) => {
  const [query, setQuery] = useState('');
  const [activeIdx, setActiveIdx] = useState(0);
  const inputRef = useRef<HTMLInputElement | null>(null);

  const canAdmin = (['POLICY_ADMIN', 'SECURITY_REVIEWER'] as Role[]).includes(userRole);
  const canAudit = (['AUDITOR', 'POLICY_ADMIN', 'SECURITY_REVIEWER'] as Role[]).includes(userRole);

  const items = useMemo<CommandItem[]>(() => {
    const list: CommandItem[] = [
      { id: 'nav-overview', label: 'Go to Dashboard', category: 'Navigate', icon: <LayoutDashboard size={15} />, run: () => onNavigate('overview') },
      { id: 'nav-requests', label: userRole === 'EMPLOYEE' ? 'Go to My Requests' : 'Go to Access Requests', category: 'Navigate', icon: <Inbox size={15} />, run: () => onNavigate('requests') },
      { id: 'nav-incidents', label: userRole === 'EMPLOYEE' ? 'Go to Raise Issue' : 'Go to Incidents & AI Analyzer', category: 'Navigate', icon: <AlertTriangle size={15} />, run: () => onNavigate('incidents') },
      { id: 'nav-policies', label: 'Go to Policies', category: 'Navigate', icon: <BookOpen size={15} />, run: () => onNavigate('policies') },
    ];
    if (canAdmin) {
      list.push({ id: 'nav-catalog', label: 'Go to Applications & SoD Rules', category: 'Governance', icon: <Layers size={15} />, run: () => onNavigate('catalog') });
    }
    if (userRole === 'POLICY_ADMIN' || userRole === 'PLATFORM_OWNER') {
      list.push({ id: 'nav-admin-accounts', label: 'Go to Account Approvals & Users', category: 'Administration', icon: <ShieldCheck size={15} />, run: () => onNavigate('admin-accounts') });
    }
    if (canAdmin || canAudit) {
      list.push({ id: 'nav-governance', label: 'Go to Controls & AI Evaluation', category: 'Governance', icon: <ShieldCheck size={15} />, run: () => onNavigate('governance') });
      list.push({ id: 'nav-audit', label: 'Go to Immutable Audit Log', category: 'Governance', icon: <History size={15} />, run: () => onNavigate('audit') });
    }
    list.push(
      { id: 'act-new-req', label: 'New Access Request', category: 'Actions', icon: <Plus size={15} />, run: () => onAction('NEW_REQUEST') },
      { id: 'act-new-inc', label: 'Raise Security Incident', category: 'Actions', icon: <AlertTriangle size={15} />, run: () => onAction('NEW_INCIDENT') },
      { id: 'act-refresh', label: 'Refresh Workspace Data', category: 'Actions', icon: <RefreshCw size={15} />, run: () => onAction('REFRESH') },
      { id: 'act-theme', label: `Switch to ${theme === 'dark' ? 'Light' : 'Dark'} Mode`, category: 'Preferences', icon: theme === 'dark' ? <Sun size={15} /> : <Moon size={15} />, run: () => onAction('TOGGLE_THEME') }
    );
    return list;
  }, [userRole, theme, canAdmin, canAudit, onNavigate, onAction]);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return items;
    return items.filter((it) => it.label.toLowerCase().includes(q) || it.category.toLowerCase().includes(q));
  }, [items, query]);

  useEffect(() => {
    if (open) {
      setQuery('');
      setActiveIdx(0);
      setTimeout(() => inputRef.current?.focus(), 0);
    }
  }, [open]);

  useEffect(() => {
    if (activeIdx >= filtered.length) setActiveIdx(0);
  }, [filtered.length, activeIdx]);

  if (!open) return null;

  function onKeyDown(e: React.KeyboardEvent) {
    if (e.key === 'ArrowDown') {
      e.preventDefault();
      setActiveIdx((i) => (filtered.length ? (i + 1) % filtered.length : 0));
    } else if (e.key === 'ArrowUp') {
      e.preventDefault();
      setActiveIdx((i) => (filtered.length ? (i - 1 + filtered.length) % filtered.length : 0));
    } else if (e.key === 'Enter' && filtered[activeIdx]) {
      e.preventDefault();
      filtered[activeIdx].run();
      onClose();
    } else if (e.key === 'Escape') {
      e.preventDefault();
      onClose();
    }
  }

  return (
    <div className="cmd-backdrop" onClick={onClose} role="dialog" aria-modal="true" aria-label="Command palette">
      <div className="cmd-box" onClick={(e) => e.stopPropagation()} onKeyDown={onKeyDown}>
        <div className="cmd-input-wrap">
          <Search size={15} />
          <input
            ref={inputRef}
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Jump to a view or run an action…"
            aria-label="Search commands"
          />
          <kbd className="cmd-kbd">Esc</kbd>
        </div>
        <div className="cmd-list" role="listbox">
          {filtered.length === 0 ? (
            <div className="empty-state" style={{ padding: 20 }}>No matching commands.</div>
          ) : (
            filtered.map((item, idx) => (
              <button
                key={item.id}
                type="button"
                role="option"
                aria-selected={idx === activeIdx}
                className={`cmd-item ${idx === activeIdx ? 'active' : ''}`}
                onMouseEnter={() => setActiveIdx(idx)}
                onClick={() => { item.run(); onClose(); }}
              >
                <span className="row" style={{ gap: 8 }}>
                  {item.icon}
                  <span>{item.label}</span>
                </span>
                <span className="xs muted">{item.category}</span>
              </button>
            ))
          )}
        </div>
      </div>
    </div>
  );
};
