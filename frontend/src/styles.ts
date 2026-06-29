export const styles = `
:root {
  color: #161616;
  background: #f6f1e8;
  font-family: Inter, "JetBrains Sans", ui-sans-serif, system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
}
* { box-sizing: border-box; }
body { margin: 0; min-width: 320px; }
button, input { font: inherit; }
button { border: 0; border-radius: 999px; padding: 0.75rem 1rem; cursor: pointer; background: #161616; color: #fff; }
button:disabled { cursor: not-allowed; opacity: 0.5; }
input { width: 100%; border: 1px solid #ddd4c5; border-radius: 999px; padding: 0.8rem 1rem; background: #fffaf2; color: #161616; }
.shell { width: min(1180px, calc(100% - 32px)); margin: 0 auto; padding: 32px 0; }
.card { border: 1px solid #e1d7c7; border-radius: 28px; background: rgba(255, 250, 242, 0.88); box-shadow: 0 24px 80px rgba(56, 40, 18, 0.10); }
.hero { display: flex; justify-content: space-between; gap: 24px; align-items: center; padding: 36px; margin-bottom: 20px; }
.eyebrow { margin: 0 0 10px; color: #8a5d1e; font-weight: 700; text-transform: uppercase; letter-spacing: 0.08em; font-size: 0.78rem; }
h1 { max-width: 760px; margin: 0; font-size: clamp(2.4rem, 7vw, 5.2rem); line-height: 0.94; letter-spacing: -0.06em; }
.lead { max-width: 680px; margin: 18px 0 0; color: #5d564c; font-size: 1.08rem; line-height: 1.6; }
.primary { min-width: 210px; background: #ff6f3c; color: #1d120b; font-weight: 800; }
.grid { display: grid; grid-template-columns: minmax(280px, 0.9fr) minmax(320px, 1.5fr); gap: 20px; }
.status-card, .chat-card, .admin-card { padding: 22px; }
.card-title { display: flex; align-items: center; justify-content: space-between; gap: 12px; font-weight: 800; margin-bottom: 16px; }
.pill, .provider { border-radius: 999px; padding: 0.35rem 0.7rem; background: #eee3d2; color: #5b4b37; font-size: 0.82rem; }
.pill.ready { background: #d8f7df; color: #166526; }
.pill.failed { background: #ffe0da; color: #8d1f0d; }
.dot { width: 12px; height: 12px; border-radius: 50%; background: #c9bcaa; }
.dot.on { background: #22c55e; box-shadow: 0 0 0 6px rgba(34, 197, 94, 0.16); }
dl { display: grid; gap: 10px; margin: 0; }
.row { display: grid; grid-template-columns: 90px minmax(0, 1fr); gap: 12px; padding-bottom: 10px; border-bottom: 1px solid #eee2d2; }
dt { color: #776c5d; }
dd { margin: 0; min-width: 0; overflow-wrap: anywhere; font-weight: 700; font-family: ui-monospace, SFMono-Regular, Consolas, monospace; font-size: 0.86rem; }
.actions { display: flex; gap: 10px; margin-top: 18px; }
.notice, .empty { color: #776c5d; line-height: 1.5; }
.error { color: #9d230f; }
.messages { min-height: 320px; max-height: 420px; overflow: auto; display: flex; flex-direction: column; gap: 10px; padding: 10px; border-radius: 20px; background: #fffdf8; border: 1px solid #eee2d2; }
.message { max-width: 78%; display: grid; gap: 4px; padding: 10px 12px; border-radius: 16px; background: #eee3d2; line-height: 1.45; }
.message.user { align-self: flex-end; background: #161616; color: #fff; }
.message.system { align-self: center; background: transparent; color: #776c5d; }
.message strong { font-size: 0.74rem; text-transform: uppercase; opacity: 0.7; }
.composer { display: flex; gap: 10px; margin-top: 14px; }
.stats { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; }
.stat { display: grid; gap: 4px; padding: 14px; border-radius: 18px; background: #fffdf8; border: 1px solid #eee2d2; }
.stat strong { font-size: 1.6rem; }
.stat span { color: #776c5d; }
.providers { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 14px; color: #776c5d; }
.admin-lists { margin-top: 20px; display: grid; gap: 12px; }
.admin-lists h2 { margin: 8px 0 0; font-size: 1rem; }
pre { margin: 0; padding: 12px; border-radius: 14px; background: #fffdf8; border: 1px solid #eee2d2; white-space: pre-wrap; overflow-wrap: anywhere; font-size: 0.82rem; }
.container-row { display: grid; grid-template-columns: minmax(0, 1fr) auto; gap: 10px; align-items: start; }
.admin-row { display: grid; gap: 4px; padding: 12px; border-radius: 14px; background: #fffdf8; border: 1px solid #eee2d2; overflow-wrap: anywhere; }
.admin-row span { font-family: ui-monospace, SFMono-Regular, Consolas, monospace; font-size: 0.82rem; }
.admin-row small { color: #776c5d; }
@media (max-width: 820px) {
  .hero, .grid { grid-template-columns: 1fr; display: grid; }
  .hero { padding: 24px; }
  .stats { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .composer { flex-direction: column; }
}
`;
