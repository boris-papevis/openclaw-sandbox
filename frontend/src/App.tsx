import { useEffect, useRef, useState } from "react";
import { AdminPage } from "./AdminPage";
import { UserPage } from "./UserPage";
import {
  getAdminStatus,
  getCurrentSession,
  openChatSocket,
  removeContainer,
  startCurrentSession,
  stopSession as stopCurrentSession,
  type AdminStatus,
  type Session,
} from "./api";
import { styles } from "./styles";
import { appendAssistantMessage, normalizeStatus, parseSocketMessage, type ChatMessage } from "./ui";

const emptyAdmin: AdminStatus = {
  providers: [],
  anyConfigured: false,
  sessions: [],
  activeSessions: 0,
  maxActiveSessions: 0,
};

export default function App() {
  const [session, setSession] = useState<Session | null>(null);
  const [admin, setAdmin] = useState<AdminStatus>(emptyAdmin);
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [draft, setDraft] = useState("");
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState("Configure a provider, then start your private OpenClaw.");
  const socketRef = useRef<WebSocket | null>(null);

  const isAdminPage = window.location.pathname.startsWith("/admin");
  const statusLabel = normalizeStatus(session?.status);
  const chatReady = statusLabel === "ready";
  const hasActiveSession = Boolean(session && ["CREATED", "STARTING", "READY"].includes(session.status));

  useEffect(() => {
    if (isAdminPage) {
      void refreshAdmin();
      const timer = window.setInterval(() => void refreshAdmin(), 5000);
      return () => window.clearInterval(timer);
    }

    void refreshSession();
    const timer = window.setInterval(() => void refreshSession(true), 5000);
    return () => window.clearInterval(timer);
  }, [isAdminPage]);

  useEffect(() => {
    document.querySelector(".messages")?.scrollTo({ top: document.querySelector(".messages")?.scrollHeight ?? 0 });
  }, [messages.length]);

  useEffect(() => {
    socketRef.current?.close();
    socketRef.current = null;

    if (!chatReady || !session) return;

    const socket = openChatSocket(session.id);
    socketRef.current = socket;

    socket.onopen = () => setNotice("Chat connected to your private runtime.");
    socket.onclose = () => {
      setMessages([]);
      setNotice("Chat disconnected. Session status is still visible above.");
    };
    socket.onerror = () => setNotice("Chat connection failed. Check runtime status or provider setup.");
    socket.onmessage = (event) => {
      const payload = parseSocketMessage(event.data);
      if (payload) setMessages((current) => appendAssistantMessage(current, payload.text, payload.final));
    };

    return () => socket.close();
  }, [chatReady, session?.id]);

  async function refreshAdmin() {
    try {
      setAdmin(await getAdminStatus());
    } catch {
      setAdmin(emptyAdmin);
    }
  }

  async function startSession() {
    setBusy(true);
    setNotice("Starting isolated OpenClaw runtime…");
    try {
      const next = await startCurrentSession();
      setSession(next);
      setNotice(normalizeStatus(next.status) === "ready" ? "Runtime is ready." : "Runtime is starting. Readiness checks are running.");
    } catch (error) {
      setNotice(error instanceof Error ? error.message : "Could not start session.");
    } finally {
      setBusy(false);
    }
  }

  async function refreshSession(silent = false) {
    if (!silent) setBusy(true);
    try {
      const next = await getCurrentSession();
      if (!next) {
        setSession(null);
        setMessages([]);
        socketRef.current?.close();
        socketRef.current = null;
        if (!silent) setNotice("No active session for this browser yet.");
        return;
      }
      setSession(next);
    } catch (error) {
      if (!silent) setNotice(error instanceof Error ? error.message : "Could not refresh session.");
    } finally {
      if (!silent) setBusy(false);
    }
  }

  async function stopSession() {
    if (!session) return;
    setBusy(true);
    try {
      const stopped = await stopCurrentSession(session.id);
      setSession(stopped);
      setMessages([]);
      socketRef.current?.close();
      socketRef.current = null;
      setNotice("Session stopped.");
    } catch (error) {
      setNotice(error instanceof Error ? error.message : "Could not stop session.");
    } finally {
      setBusy(false);
    }
  }

  async function removeManagedContainer(id: string) {
    setBusy(true);
    try {
      await removeContainer(id);
      await refreshAdmin();
      setNotice("Managed container removed.");
    } catch (error) {
      setNotice(error instanceof Error ? error.message : "Could not remove container.");
    } finally {
      setBusy(false);
    }
  }

  function sendMessage() {
    const text = draft.trim();
    const socket = socketRef.current;
    if (!text) return;
    if (!socket || socket.readyState !== WebSocket.OPEN) {
      setNotice("Chat is not connected yet. Refresh/start the session and wait for READY.");
      return;
    }

    setMessages((current) => [...current, { id: crypto.randomUUID(), role: "user", text }]);
    socket.send(JSON.stringify({ type: "send", text }));
    setDraft("");
  }

  return (
    <main className="shell">
      <style>{styles}</style>
      {isAdminPage ? (
        <AdminPage admin={admin} busy={busy} onRefresh={refreshAdmin} onRemoveContainer={(id) => void removeManagedContainer(id)} />
      ) : (
        <UserPage
          session={session}
          statusLabel={statusLabel}
          chatReady={chatReady}
          hasActiveSession={hasActiveSession}
          messages={messages}
          draft={draft}
          busy={busy}
          notice={notice}
          onStart={() => void startSession()}
          onRefresh={() => void refreshSession()}
          onStop={() => void stopSession()}
          onDraft={setDraft}
          onSend={sendMessage}
        />
      )}
    </main>
  );
}
