// SPDX-License-Identifier: MIT
// The windows' styles, as a constructed sheet: it needs no `style-src 'unsafe-inline'` and no file of its own.

const CURSORS = {
  default: 'default', crosshair: 'crosshair', text: 'text', wait: 'wait', 'sw-resize': 'sw-resize', 'se-resize': 'se-resize',
  'nw-resize': 'nw-resize', 'ne-resize': 'ne-resize', 'n-resize': 'n-resize', 's-resize': 's-resize', 'w-resize': 'w-resize',
  'e-resize': 'e-resize', pointer: 'pointer', move: 'move', grab: 'grab', grabbing: 'grabbing', none: 'none',
};

/** By java.awt.Cursor's type, 14 and 15 the hands, -1 none. */
export const CURSOR_NAMES = [
  'default', 'crosshair', 'text', 'wait', 'sw-resize', 'se-resize', 'nw-resize', 'ne-resize', 'n-resize', 's-resize',
  'w-resize', 'e-resize', 'pointer', 'move', 'grab', 'grabbing',
];

const EDGES = `
.orv-edge { position: absolute; }
.orv-edge[data-edge=n] { top: 0; left: 8px; right: 8px; height: 4px; cursor: n-resize; }
.orv-edge[data-edge=s] { bottom: 0; left: 8px; right: 8px; height: 4px; cursor: s-resize; }
.orv-edge[data-edge=w] { left: 0; top: 8px; bottom: 8px; width: 4px; cursor: w-resize; }
.orv-edge[data-edge=e] { right: 0; top: 8px; bottom: 8px; width: 4px; cursor: e-resize; }
.orv-edge[data-edge=nw] { left: 0; top: 0; width: 8px; height: 8px; cursor: nw-resize; }
.orv-edge[data-edge=ne] { right: 0; top: 0; width: 8px; height: 8px; cursor: ne-resize; }
.orv-edge[data-edge=sw] { left: 0; bottom: 0; width: 8px; height: 8px; cursor: sw-resize; }
.orv-edge[data-edge=se] { right: 0; bottom: 0; width: 8px; height: 8px; cursor: se-resize; }
.orv-fixed .orv-edge, .orv-maximized .orv-edge { display: none; }`;

export const CSS = `
.orv-windows { position: absolute; inset: 0; overflow: hidden; isolation: isolate; -webkit-user-select: none; user-select: none;
  touch-action: none; --orv-frame: #e4e4e7; --orv-frame-text: #18181b; --orv-frame-dim: #71717a; --orv-face: #fff;
  --orv-line: #a1a1aa; --orv-hover: #cfcfd4; font: 13px/1 system-ui, sans-serif; }
@media (prefers-color-scheme: dark) {
  .orv-windows { --orv-frame: #27272a; --orv-frame-text: #f4f4f5; --orv-frame-dim: #a1a1aa; --orv-face: #18181b;
    --orv-line: #52525b; --orv-hover: #3f3f46; }
}
.orv-window { position: absolute; overflow: hidden; }
.orv-window[hidden], .orv-bar[hidden], .orv-keyboard[hidden], .orv-error[hidden] { display: none; }
.orv-window.orv-framed { box-shadow: 0 0 0 1px var(--orv-line), 0 8px 28px rgb(0 0 0 / .3); }
.orv-window.orv-plain { box-shadow: 0 2px 10px rgb(0 0 0 / .3); }
.orv-window.orv-framed.orv-blank, .orv-window.orv-plain.orv-blank { background: var(--orv-face); }
.orv-window.orv-single { box-shadow: none; }
.orv-single > .orv-frame { display: none; }
.orv-canvas { position: absolute; left: 0; top: 0; display: block; }
.orv-pixelated > .orv-canvas { image-rendering: pixelated; }
.orv-frame { position: absolute; inset: 0; pointer-events: none; border: solid var(--orv-frame); border-width: 28px 4px 4px; }
.orv-title, .orv-edge { pointer-events: auto; touch-action: none; }
.orv-title { position: absolute; left: -4px; right: -4px; top: -28px; height: 28px; display: flex; align-items: center; gap: 2px;
  padding: 0 4px 0 10px; color: var(--orv-frame-dim); cursor: default; }
.orv-active .orv-title { color: var(--orv-frame-text); font-weight: 600; }
.orv-blocked .orv-title { opacity: .5; }
.orv-name { flex: 1; overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
.orv-button { border: 0; background: none; color: inherit; font: inherit; width: 26px; height: 22px; padding: 0; border-radius: 4px; }
.orv-button:hover, .orv-button:focus-visible { background: var(--orv-hover); }
.orv-fixed .orv-max { display: none; }
${EDGES}
.orv-frame > .orv-edge { margin: -28px -4px -4px; }
.orv-input { position: absolute; width: 2px; height: 1em; opacity: 0; border: 0; padding: 0; resize: none; outline: none;
  overflow: hidden; white-space: pre; z-index: 0; pointer-events: none; font-size: 16px; }
.orv-bar { position: absolute; left: 4px; bottom: 4px; right: 4px; display: flex; flex-wrap: wrap; gap: 4px; z-index: 1000000; pointer-events: none; }
.orv-task, .orv-keyboard { pointer-events: auto; border: 1px solid var(--orv-line); border-radius: 6px; background: var(--orv-frame);
  color: var(--orv-frame-text); font: inherit; padding: 7px 12px; max-width: 14em; overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
.orv-keyboard { position: absolute; right: 8px; bottom: 8px; z-index: 1000001; min-width: 44px; min-height: 36px; }
.orv-error { position: absolute; left: 8px; right: 8px; top: 8px; z-index: 1000002; padding: 10px; border: 2px solid #dc2626;
  border-radius: 6px; background: var(--orv-face); color: var(--orv-frame-text); -webkit-user-select: text; user-select: text; }
${Object.entries(CURSORS).map(([name, css]) => `.orv-windows[data-cursor=${name}] .orv-canvas { cursor: ${css}; }`).join('\n')}
.orv-windows[data-cursor=own] .orv-canvas { cursor: var(--orv-cursor); }
`;
