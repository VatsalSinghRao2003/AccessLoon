import React, { useEffect, useState } from 'react';
import { Bell, CheckCheck } from 'lucide-react';
import { api } from '../api';
import { NotificationItem } from '../types';

interface Props {
  onNavigate: (tab: string) => void;
  refreshSignal: number;
}

export const NotificationBell: React.FC<Props> = ({ onNavigate, refreshSignal }) => {
  const [open, setOpen] = useState(false);
  const [items, setItems] = useState<NotificationItem[]>([]);
  const [unread, setUnread] = useState(0);

  async function load() {
    try {
      const res = await api<{ items: NotificationItem[]; unreadCount: number }>('/notifications');
      setItems(res.items || []);
      setUnread(res.unreadCount || 0);
    } catch {
      // ignore transient polling failure
    }
  }

  useEffect(() => {
    load();
  }, [refreshSignal]);

  async function markRead(n: NotificationItem) {
    if (!n.readAt) {
      await api(`/notifications/${n.id}/read`, { method: 'POST' }).catch(() => {});
      setItems((prev) => prev.map((it) => (it.id === n.id ? { ...it, readAt: new Date().toISOString() } : it)));
      setUnread((u) => Math.max(0, u - 1));
    }
    if (n.targetTab) {
      onNavigate(n.targetTab);
      setOpen(false);
    }
  }

  async function markAll() {
    await api('/notifications/read-all', { method: 'POST' }).catch(() => {});
    setItems((prev) => prev.map((it) => ({ ...it, readAt: it.readAt || new Date().toISOString() })));
    setUnread(0);
  }

  return (
    <div style={{ position: 'relative' }}>
      <button
        type="button"
        className="btn btn-secondary btn-sm"
        onClick={() => { setOpen((v) => !v); if (!open) load(); }}
        aria-label={`Notifications (${unread} unread)`}
      >
        <Bell size={14} />
        {unread > 0 && <span className="nav-badge" style={{ marginLeft: 2 }}>{unread}</span>}
      </button>

      {open && (
        <div
          className="panel"
          style={{
            position: 'absolute',
            right: 0,
            top: 38,
            width: 340,
            maxWidth: '90vw',
            maxHeight: 420,
            overflowY: 'auto',
            zIndex: 95,
            boxShadow: '0 16px 38px rgba(0,0,0,0.42)',
          }}
        >
          <div className="panel-header">
            <span className="panel-title">Notifications</span>
            {unread > 0 && (
              <button type="button" className="btn btn-ghost btn-sm" onClick={markAll}>
                <CheckCheck size={13} /> Mark all read
              </button>
            )}
          </div>
          {items.length === 0 ? (
            <div className="empty-state" style={{ padding: 20 }}>No notifications yet.</div>
          ) : (
            <div style={{ display: 'grid' }}>
              {items.map((n) => (
                <button
                  key={n.id}
                  type="button"
                  onClick={() => markRead(n)}
                  style={{
                    textAlign: 'left',
                    padding: '10px 14px',
                    border: 'none',
                    borderBottom: '1px solid var(--border-subtle)',
                    background: n.readAt ? 'transparent' : 'var(--accent-soft)',
                    color: 'var(--text)',
                    cursor: 'pointer',
                  }}
                >
                  <div style={{ fontSize: 12.5, fontWeight: n.readAt ? 500 : 600 }}>{n.title}</div>
                  <div className="xs muted" style={{ marginTop: 2 }}>{n.message}</div>
                  <div className="xs muted" style={{ marginTop: 4, opacity: 0.75 }}>
                    {new Date(n.createdAt).toLocaleString()}
                  </div>
                </button>
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  );
};
