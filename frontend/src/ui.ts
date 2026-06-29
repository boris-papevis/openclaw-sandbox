import type { AdminStatus, Session } from "./api";

export type UiStatus = "not started" | "starting" | "ready" | "failed" | "expired" | "stopped";

export type ChatMessage = {
  id: string;
  role: "user" | "assistant" | "system";
  text: string;
};

export function normalizeStatus(status?: Session["status"]): UiStatus {
  switch (status) {
    case "CREATED":
    case "STARTING":
      return "starting";
    case "READY":
      return "ready";
    case "FAILED":
      return "failed";
    case "EXPIRED":
      return "expired";
    case "STOPPING":
    case "STOPPED":
      return "stopped";
    default:
      return "not started";
  }
}

export function formatDate(value?: string | null) {
  return value ? new Date(value).toLocaleString() : "—";
}

export function age(value: string) {
  const seconds = Math.max(0, Math.floor((Date.now() - new Date(value).getTime()) / 1000));
  if (seconds < 60) return `${seconds}s`;
  const minutes = Math.floor(seconds / 60);
  if (minutes < 60) return `${minutes}m`;
  return `${Math.floor(minutes / 60)}h`;
}

export function containerForSession(session: Session, containers: NonNullable<AdminStatus["containers"]>) {
  return containers.find((container) => session.containerId?.startsWith(container.id));
}

export function appendAssistantMessage(current: ChatMessage[], text: string, final = false) {
  const last = current[current.length - 1];
  if (last?.role === "assistant" && !final) {
    return [...current.slice(0, -1), { ...last, text: last.text + text }];
  }
  return [...current, { id: crypto.randomUUID(), role: "assistant" as const, text }];
}

export function parseSocketMessage(data: unknown): { text: string; final?: boolean } | null {
  try {
    const parsed = JSON.parse(String(data)) as { text?: unknown; message?: unknown; deltaText?: unknown; final?: boolean };
    const text = parsed.text ?? parsed.deltaText ?? parsed.message;
    return typeof text === "string" ? { text, final: parsed.final } : null;
  } catch {
    return typeof data === "string" ? { text: data, final: true } : null;
  }
}
