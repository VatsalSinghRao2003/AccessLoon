const TOKEN_KEY = 'accessloom_token';
const LEGACY_TOKEN_KEY = 'accesspilot_token';
const API_BASE = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/$/, '');

let wakingListener: ((waking: boolean) => void) | null = null;
let keepAliveTimer: number | null = null;

export function setWakingListener(cb: ((waking: boolean) => void) | null) {
  wakingListener = cb;
}

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY) || localStorage.getItem(LEGACY_TOKEN_KEY);
}

export function setToken(token: string | null) {
  if (token) {
    localStorage.setItem(TOKEN_KEY, token);
    localStorage.removeItem(LEGACY_TOKEN_KEY);
  } else {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(LEGACY_TOKEN_KEY);
  }
}

async function fetchWithWakeRetry(url: string, init: RequestInit): Promise<Response> {
  try {
    const res = await fetch(url, init);
    if (res.status === 502 || res.status === 503 || res.status === 504) {
      wakingListener?.(true);
      await new Promise((r) => setTimeout(r, 2500));
      const retryRes = await fetch(url, init);
      wakingListener?.(false);
      return retryRes;
    }
    return res;
  } catch {
    wakingListener?.(true);
    await new Promise((r) => setTimeout(r, 2500));
    try {
      const retryRes = await fetch(url, init);
      wakingListener?.(false);
      return retryRes;
    } catch (err) {
      wakingListener?.(false);
      throw err;
    }
  }
}

export async function api<T>(path: string, options: RequestInit = {}): Promise<T> {
  const token = getToken();
  const headers: Record<string, string> = { ...(options.headers as Record<string, string> | undefined) };
  if (token) headers['Authorization'] = `Bearer ${token}`;
  if (!(options.body instanceof FormData) && options.body && !headers['Content-Type']) {
    headers['Content-Type'] = 'application/json';
  }
  const res = await fetchWithWakeRetry(`${API_BASE}/api/v1${path}`, { ...options, headers });
  if (!res.ok) {
    let msg = `Request failed (${res.status})`;
    try {
      const err = await res.json();
      msg = err.detail || err.message || msg;
    } catch {
      // ignore parse errors
    }
    throw new Error(msg);
  }
  if (res.status === 204) return undefined as T;
  return res.json() as Promise<T>;
}

/** Securely downloads authenticated CSV exports using Authorization header (never token in URL). */
export async function downloadCsv(path: string, filename: string): Promise<void> {
  const token = getToken();
  const headers: Record<string, string> = {};
  if (token) headers['Authorization'] = `Bearer ${token}`;
  const res = await fetchWithWakeRetry(`${API_BASE}/api/v1${path}`, { headers });
  if (!res.ok) throw new Error(`Export failed (${res.status})`);
  const blob = await res.blob();
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
}

/** Best-effort silent warm-up ping so Render free tier wakes while the user views the login screen. */
export function warmupBackend(): void {
  const target = API_BASE ? `${API_BASE}/api/v1/health/ping` : '/api/v1/health/ping';
  fetch(target, { method: 'GET', cache: 'no-store' }).catch(() => {
    if (API_BASE) {
      fetch(`${API_BASE}/actuator/health`, { method: 'GET', mode: 'cors' }).catch(() => {});
    }
  });
}

/** Keeps the backend warm while a browser tab is actively open (pings every 8 minutes). */
export function startKeepAlive(): () => void {
  warmupBackend();
  if (keepAliveTimer !== null) {
    window.clearInterval(keepAliveTimer);
  }
  keepAliveTimer = window.setInterval(() => {
    if (document.visibilityState === 'visible') {
      warmupBackend();
    }
  }, 8 * 60 * 1000);
  return () => {
    if (keepAliveTimer !== null) {
      window.clearInterval(keepAliveTimer);
      keepAliveTimer = null;
    }
  };
}
