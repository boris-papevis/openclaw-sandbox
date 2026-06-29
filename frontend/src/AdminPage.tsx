import type { AdminStatus } from "./api";
import { age, containerForSession } from "./ui";

type Props = {
  admin: AdminStatus;
  busy: boolean;
  onRefresh: () => void;
  onRemoveContainer: (id: string) => void;
};

export function AdminPage({ admin, busy, onRefresh, onRemoveContainer }: Props) {
  const sessions = admin.sessions ?? [];
  const containers = admin.containers ?? [];
  const activeSessions = admin.activeSessions ?? sessions.filter((item) => ["CREATED", "STARTING", "READY"].includes(item.status)).length;
  const startingSessions = sessions.filter((item) => item.status === "STARTING").length;
  const failedSessions = sessions.filter((item) => item.status === "FAILED").length;

  return (
    <section className="card admin-card">
      <div className="card-title">
        <span>Admin</span>
        <button onClick={onRefresh}>Refresh</button>
      </div>
      <div className="stats">
        <Stat label={`Active / ${admin.maxActiveSessions ?? 0}`} value={activeSessions} />
        <Stat label="Starting" value={startingSessions} />
        <Stat label="Failed" value={failedSessions} />
        <Stat label="Containers" value={containers.length} />
      </div>
      <div className="providers">
        {admin.providers.length === 0 ? <span>No provider status yet.</span> : admin.providers.map((provider) => (
          <span className="provider" key={provider.id} title={provider.status}>
            {provider.label}: {provider.configured ? provider.status : "missing"}
          </span>
        ))}
      </div>
      <div className="admin-lists">
        <h2>Sessions</h2>
        {sessions.length === 0 ? <p className="empty">No DB sessions.</p> : sessions.map((item) => {
          const container = containerForSession(item, containers);
          return (
            <div className="admin-row" key={item.id}>
              <strong>{item.status}</strong>
              <span>{item.id}</span>
              <small>age {age(item.createdAt)} · idle {age(item.updatedAt)}</small>
              <small>container {container?.status ?? "not running"}</small>
            </div>
          );
        })}
        <h2>Managed containers</h2>
        {containers.length === 0 ? <p className="empty">No managed containers.</p> : containers.map((item) => (
          <div className="container-row" key={item.id}>
            <pre>{item.status}\n{item.name}\n{item.id}</pre>
            <button onClick={() => onRemoveContainer(item.id)} disabled={busy}>Stop/remove</button>
          </div>
        ))}
      </div>
    </section>
  );
}

function Stat({ label, value }: { label: string; value: number }) {
  return (
    <div className="stat">
      <strong>{value}</strong>
      <span>{label}</span>
    </div>
  );
}
