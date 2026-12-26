import React, { useState } from 'react';
import { Plus, Search, Upload } from 'lucide-react';
import { api } from '../api';
import { PolicyDoc } from '../types';
import { StatusBadge } from './StatusBadge';

interface Props {
  policies: PolicyDoc[];
  canAdmin: boolean;
  onRefresh: () => Promise<void>;
  onFlash: (msg: string, isErr?: boolean) => void;
}

interface SearchHit {
  chunkId: string;
  policyTitle: string;
  versionLabel: string;
  pageNumber: number;
  sectionPath: string;
  content: string;
  finalScore: number;
  vectorScore: number;
  keywordScore: number;
}

export const PoliciesView: React.FC<Props> = ({ policies, canAdmin, onRefresh, onFlash }) => {
  const [showAdd, setShowAdd] = useState(false);
  const [title, setTitle] = useState('');
  const [category, setCategory] = useState('IAM');
  const [version, setVersion] = useState('v1.0');
  const [appCode, setAppCode] = useState('');
  const [text, setText] = useState('');
  const [file, setFile] = useState<File | null>(null);
  const [busy, setBusy] = useState(false);

  const [query, setQuery] = useState('');
  const [hits, setHits] = useState<SearchHit[]>([]);
  const [searched, setSearched] = useState(false);

  async function handleUpload(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    try {
      if (file) {
        const fd = new FormData();
        fd.append('title', title);
        fd.append('category', category);
        fd.append('versionLabel', version);
        if (appCode) fd.append('applicationCode', appCode);
        fd.append('file', file);
        await api<PolicyDoc>('/policies/upload', { method: 'POST', body: fd });
      } else if (text.trim()) {
        await api<PolicyDoc>('/policies/text', {
          method: 'POST',
          body: JSON.stringify({ title, category, versionLabel: version, applicationCode: appCode || undefined, content: text }),
        });
      } else {
        onFlash('Select a PDF/TXT/MD file or paste policy text.', true);
        return;
      }
      setTitle(''); setText(''); setFile(null); setAppCode(''); setShowAdd(false);
      await onRefresh();
      onFlash('Policy ingested, scanned, chunked, and indexed.');
    } catch (err: unknown) {
      onFlash((err as Error).message, true);
    } finally {
      setBusy(false);
    }
  }

  async function handleSearch(e: React.FormEvent) {
    e.preventDefault();
    if (!query.trim()) { setHits([]); setSearched(false); return; }
    try {
      const res = await api<SearchHit[]>(`/policies/search?q=${encodeURIComponent(query)}`);
      setHits(res);
      setSearched(true);
    } catch (err: unknown) {
      onFlash((err as Error).message, true);
    }
  }

  return (
    <div>
      <div className="filter-bar">
        <form onSubmit={handleSearch} className="row">
          <div className="search-input-wrap" style={{ width: 340 }}>
            <Search size={14} />
            <input
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search active policies (hybrid vector + keyword)…"
            />
          </div>
          <button className="btn btn-secondary" type="submit">Search</button>
          {searched && (
            <button className="btn btn-ghost btn-sm" type="button" onClick={() => { setQuery(''); setHits([]); setSearched(false); }}>
              Clear
            </button>
          )}
        </form>
        {canAdmin && (
          <button className="btn btn-primary" onClick={() => setShowAdd(!showAdd)}>
            <Plus size={14} /> {showAdd ? 'Close form' : 'Add policy'}
          </button>
        )}
      </div>

      {showAdd && canAdmin && (
        <div className="panel panel-pad" style={{ marginBottom: 16 }}>
          <h3 style={{ marginBottom: 12 }}>Ingest policy document</h3>
          <form onSubmit={handleUpload}>
            <div className="grid grid-3">
              <div className="field">
                <label className="label">Title</label>
                <input value={title} onChange={(e) => setTitle(e.target.value)} required placeholder="Privileged Access Standard" />
              </div>
              <div className="field">
                <label className="label">Category</label>
                <input value={category} onChange={(e) => setCategory(e.target.value)} required />
              </div>
              <div className="field">
                <label className="label">Version / App scope (opt.)</label>
                <div className="row" style={{ flexWrap: 'nowrap' }}>
                  <input value={version} onChange={(e) => setVersion(e.target.value)} required style={{ width: 90 }} />
                  <input value={appCode} onChange={(e) => setAppCode(e.target.value)} placeholder="ERP_FIN" />
                </div>
              </div>
            </div>
            <div className="field">
              <label className="label">File upload (PDF, TXT, MD · max 10 MB)</label>
              <input type="file" accept=".pdf,.txt,.md" onChange={(e) => setFile(e.target.files?.[0] || null)} />
            </div>
            <div className="field">
              <label className="label">Or paste Markdown / policy text</label>
              <textarea rows={4} value={text} onChange={(e) => setText(e.target.value)} placeholder="# 1. Scope&#10;Paste policy rules here…" />
            </div>
            <div className="row">
              <button className="btn btn-primary" type="submit" disabled={busy}>
                <Upload size={14} /> {busy ? 'Indexing…' : 'Ingest & index'}
              </button>
              <button className="btn btn-ghost" type="button" onClick={() => setShowAdd(false)}>Cancel</button>
            </div>
          </form>
        </div>
      )}

      {searched && (
        <div className="panel" style={{ marginBottom: 16 }}>
          <div className="panel-header">
            <span className="panel-title">Search Results</span>
            <span className="xs muted">{hits.length} matching clause{hits.length === 1 ? '' : 's'}</span>
          </div>
          {hits.length === 0 ? (
            <div className="empty-state">No active policy clauses matched “{query}”.</div>
          ) : (
            <div className="panel-pad grid" style={{ gap: 10 }}>
              {hits.map((h) => (
                <div key={h.chunkId} style={{ background: 'var(--surface-inset)', border: '1px solid var(--border)', borderRadius: 'var(--radius-sm)', padding: '11px 13px' }}>
                  <div className="between" style={{ marginBottom: 4 }}>
                    <span className="cell-primary small">{h.policyTitle} <span className="muted">({h.versionLabel}) · p.{h.pageNumber}</span></span>
                    <span className="xs muted mono">score {h.finalScore} (v:{h.vectorScore} k:{h.keywordScore})</span>
                  </div>
                  <div className="xs muted" style={{ marginBottom: 4 }}>{h.sectionPath}</div>
                  <p className="small secondary">{h.content.slice(0, 260)}{h.content.length > 260 ? '…' : ''}</p>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      <div className="panel">
        <div className="panel-header">
          <span className="panel-title">Policy Library</span>
          <span className="xs muted">{policies.length} document{policies.length === 1 ? '' : 's'}</span>
        </div>
        {policies.length === 0 ? (
          <div className="empty-state">No policies uploaded yet.</div>
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr><th>Policy</th><th>Version</th><th>Scope</th><th>Chunks</th><th>Guardrail</th><th>Status</th><th></th></tr>
              </thead>
              <tbody>
                {policies.map((d) => (
                  <tr key={d.id}>
                    <td>
                      <div className="cell-primary">{d.title}</div>
                      <div className="cell-sub">{d.fileName} · {d.category}</div>
                    </td>
                    <td className="mono xs">{d.versionLabel}</td>
                    <td className="small">{d.applicationCode || 'Global'}</td>
                    <td className="mono small">{d.chunkCount}</td>
                    <td>
                      {d.flaggedChunks > 0
                        ? <StatusBadge value="CRITICAL" label={`${d.flaggedChunks} flagged`} />
                        : <StatusBadge value="PASS" label="Clean" />}
                    </td>
                    <td><StatusBadge value={d.status} /></td>
                    <td style={{ textAlign: 'right' }}>
                      {canAdmin && d.status === 'ACTIVE' && (
                        <button
                          className="btn btn-ghost btn-sm"
                          onClick={async () => {
                            try {
                              await api(`/policies/${d.id}/archive`, { method: 'POST' });
                              await onRefresh();
                              onFlash(`Archived ${d.title}.`);
                            } catch (err: unknown) {
                              onFlash((err as Error).message, true);
                            }
                          }}
                        >
                          Archive
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
};
