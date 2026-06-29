import { formatDate, type ChatMessage, type UiStatus } from "./ui";
import type { Session } from "./api";

type Props = {
 session: Session | null;
 statusLabel: UiStatus;
 chatReady: boolean;
 hasActiveSession: boolean;
 messages: ChatMessage[];
 draft: string;
 busy: boolean;
 notice: string;
 onStart: () => void;
 onRefresh: () => void;
 onStop: () => void;
 onDraft: (value: string) => void;
 onSend: () => void;
};

export function UserPage(props: Props) {
 return (
  <>
   <section className="hero card">
    <div>
     <p className="eyebrow">OpenClaw sandbox</p>
     <h1>Private OpenClaw runtime in your browser.</h1>
     <p className="lead">
      Start an isolated runtime below, wait for readiness checks, then chat without exposing provider secrets or runtime tokens.
     </p>
    </div>
   </section>

   <section className="grid">
    <section className="card status-card">
     <div className="card-title">
      <span>Status</span>
      <span className={`pill ${props.statusLabel}`}>{props.statusLabel}</span>
     </div>
     <dl>
      <Row label="Session" value={props.session?.id ?? "—"} />
      <Row label="Updated" value={formatDate(props.session?.updatedAt)} />
      <Row label="Expires" value={formatDate(props.session?.expiresAt)} />
     </dl>
     <div className="actions">
      <button onClick={props.onStart} disabled={props.busy || props.hasActiveSession}>Start session</button>
      <button onClick={props.onRefresh} disabled={props.busy}>Refresh status</button>
      <button onClick={props.onStop} disabled={!props.hasActiveSession || props.busy}>Stop session</button>
     </div>
     <p className="notice">{props.notice}</p>
    </section>

    <section className="card chat-card">
     <div className="card-title">
      <span>Chat</span>
      <span className={`dot ${props.chatReady ? "on" : ""}`} />
     </div>
     <div className="messages" aria-live="polite">
      {props.messages.length === 0 ? (
       <p className="empty">Messages will appear here once the runtime is ready.</p>
      ) : props.messages.map((message) => (
       <div className={`message ${message.role}`} key={message.id}>
        <strong>{message.role}</strong>
        <span>{message.text}</span>
       </div>
      ))}
     </div>
     <form className="composer" onSubmit={(event) => { event.preventDefault(); props.onSend(); }}>
      <input
       aria-label="Message"
       value={props.draft}
       onChange={(event) => props.onDraft(event.target.value)}
       placeholder={props.chatReady ? "Ask OpenClaw…" : "Waiting for runtime readiness"}
       disabled={!props.chatReady}
      />
      <button type="submit" disabled={!props.chatReady || !props.draft.trim()}>Send</button>
     </form>
    </section>
   </section>
  </>
 );
}

function Row({ label, value }: { label: string; value: string }) {
 return (
  <div className="row">
   <dt>{label}</dt>
   <dd>{value}</dd>
  </div>
 );
}
