export type SessionStatus =
  | "CREATED"
  | "STARTING"
  | "READY"
  | "STOPPING"
  | "STOPPED"
  | "EXPIRED"
  | "FAILED";

export type Session = {
  id: string;
  status: SessionStatus;
  containerId?: string | null;
  createdAt: string;
  updatedAt: string;
  readyAt?: string | null;
  stoppedAt?: string | null;
  expiresAt?: string | null;
};

export type ProviderStatus = {
  id: string;
  label: string;
  envVar: string;
  configured: boolean;
  status: string;
};

export type ManagedContainer = {
  id: string;
  name: string;
  status: string;
};

export type AdminStatus = {
  providers: ProviderStatus[];
  anyConfigured: boolean;
  sessions?: Session[];
  containers?: ManagedContainer[];
  activeSessions?: number;
  maxActiveSessions?: number;
};

export type ChatMessage =
  | { type: "send"; text: string }
  | { type: "heartbeat" }
  | { type: "abort" };

const apiBase = import.meta.env.VITE_API_BASE_URL ?? "";

export async function getCurrentSession(): Promise<Session | null> {
  const response = await fetch(`${apiBase}/api/sessions/current`, {
    credentials: "include",
  });

  if (response.status === 404) return null;
  return readJson<Session>(response);
}

export async function startCurrentSession(): Promise<Session> {
  return request<Session>("/api/sessions/current", { method: "POST" });
}

export async function stopSession(sessionId: string): Promise<Session> {
  return request<Session>(`/api/sessions/${encodeURIComponent(sessionId)}/stop`, {
    method: "POST",
  });
}

export async function getAdminStatus(): Promise<AdminStatus> {
  return request<AdminStatus>("/api/admin/status");
}

export async function removeContainer(containerId: string): Promise<void> {
  await request<{ ok: boolean }>(`/api/admin/containers/${encodeURIComponent(containerId)}/remove`, { method: "POST" });
}

export function chatWebSocketUrl(sessionId: string): string {
  const base = apiBase || window.location.origin;
  const url = new URL(`/api/sessions/${encodeURIComponent(sessionId)}/chat`, base);
  url.protocol = url.protocol === "https:" ? "wss:" : "ws:";
  return url.toString();
}

export function openChatSocket(sessionId: string): WebSocket {
  return new WebSocket(chatWebSocketUrl(sessionId));
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const response = await fetch(`${apiBase}${path}`, {
    credentials: "include",
    headers: { "Content-Type": "application/json", ...init.headers },
    ...init,
  });

  return readJson<T>(response);
}

async function readJson<T>(response: Response): Promise<T> {
  if (!response.ok) {
    const message = await response.text();
    throw new Error(message || `${response.status} ${response.statusText}`);
  }

  return response.json() as Promise<T>;
}
