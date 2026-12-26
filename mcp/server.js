#!/usr/bin/env node
// Freeslide MCP server: gives any MCP-capable agent the phone's actions as tools.
// Zero dependencies. Speaks JSON-RPC 2.0 over stdio and forwards to the Freeslide relay.
//
//   FREESLIDE_KEY   required: the AI key the phone shows on its screen
//   FREESLIDE_RELAY optional: default https://freeslide-relay.onrender.com
//
// The key is read from the environment only. It is never written to disk and never logged.

const RELAY = (process.env.FREESLIDE_RELAY || 'https://freeslide-relay.onrender.com').replace(/\/+$/, '');
const KEY = (process.env.FREESLIDE_KEY || '').trim();

const TOOLS = [
  {
    name: 'phone_status',
    description: 'Whether the phone is connected to the relay and what it is doing right now. Call this first.',
    inputSchema: { type: 'object', properties: {} },
  },
  {
    name: 'phone_state',
    description: 'Read the current screen: app in front, size, and every element with its number, label and position. Use the numbers with phone_press.',
    inputSchema: { type: 'object', properties: {} },
  },
  {
    name: 'phone_shot',
    description: 'Take a screenshot of the phone and return it as a base64 JPEG. Large; prefer phone_state unless you need to see something visual.',
    inputSchema: { type: 'object', properties: {} },
  },
  {
    name: 'phone_tap',
    description: 'Tap a point on the screen, in pixels.',
    inputSchema: {
      type: 'object',
      properties: { x: { type: 'number' }, y: { type: 'number' } },
      required: ['x', 'y'],
    },
  },
  {
    name: 'phone_press',
    description: 'Press the element with this number, as listed by phone_state.',
    inputSchema: { type: 'object', properties: { id: { type: 'number' } }, required: ['id'] },
  },
  {
    name: 'phone_long',
    description: 'Long-press the element with this number.',
    inputSchema: { type: 'object', properties: { id: { type: 'number' } }, required: ['id'] },
  },
  {
    name: 'phone_type',
    description: 'Type text into the element with this number, or into whatever field has focus when id is omitted.',
    inputSchema: {
      type: 'object',
      properties: { text: { type: 'string' }, id: { type: 'number' } },
      required: ['text'],
    },
  },
  {
    name: 'phone_enter',
    description: 'Press the keyboard enter key on the phone.',
    inputSchema: { type: 'object', properties: {} },
  },
  {
    name: 'phone_swipe',
    description: 'Swipe from one point to another.',
    inputSchema: {
      type: 'object',
      properties: {
        x1: { type: 'number' }, y1: { type: 'number' },
        x2: { type: 'number' }, y2: { type: 'number' },
        ms: { type: 'number', description: 'How long the swipe takes, default 300' },
      },
      required: ['x1', 'y1', 'x2', 'y2'],
    },
  },
  {
    name: 'phone_drag',
    description: 'Drag from one point to another, slower than a swipe, for moving items.',
    inputSchema: {
      type: 'object',
      properties: {
        x1: { type: 'number' }, y1: { type: 'number' },
        x2: { type: 'number' }, y2: { type: 'number' },
        ms: { type: 'number', description: 'How long the drag takes, default 1200' },
      },
      required: ['x1', 'y1', 'x2', 'y2'],
    },
  },
  {
    name: 'phone_scroll',
    description: 'Scroll the current screen.',
    inputSchema: { type: 'object', properties: { down: { type: 'boolean' } } },
  },
  {
    name: 'phone_key',
    description: 'Press a hardware key: back, home, recents, notifications, quick, lock.',
    inputSchema: { type: 'object', properties: { name: { type: 'string' } }, required: ['name'] },
  },
  {
    name: 'phone_open',
    description: 'Open an installed app by its package name, for example com.google.android.apps.maps.',
    inputSchema: { type: 'object', properties: { package: { type: 'string' } }, required: ['package'] },
  },
  {
    name: 'phone_apps',
    description: 'List installed apps, optionally filtered by a search word.',
    inputSchema: { type: 'object', properties: { query: { type: 'string' } } },
  },
  {
    name: 'phone_notifications',
    description: 'Read the notifications currently in the shade.',
    inputSchema: { type: 'object', properties: {} },
  },
  {
    name: 'phone_stop',
    description: 'Stop a task that is running on the phone.',
    inputSchema: { type: 'object', properties: {} },
  },
  {
    name: 'phone_goal',
    description: 'Hand the phone a whole task in plain words and return at once. The phone runs it with its own model, so this works even when the caller has no vision.',
    inputSchema: { type: 'object', properties: { text: { type: 'string' } }, required: ['text'] },
  },
];

function send(obj) {
  process.stdout.write(JSON.stringify(obj) + '\n');
}

function ok(id, result) {
  send({ jsonrpc: '2.0', id, result });
}

function fail(id, code, message) {
  send({ jsonrpc: '2.0', id, error: { code, message } });
}

async function call(method, path, body) {
  if (!KEY) throw new Error('FREESLIDE_KEY is not set in the environment');
  const ctl = new AbortController();
  const t = setTimeout(() => ctl.abort(), 45000);
  try {
    const res = await fetch(RELAY + path, {
      method,
      headers: {
        Authorization: 'Bearer ' + KEY,
        'Content-Type': 'application/json',
      },
      body: body === undefined ? undefined : JSON.stringify(body),
      signal: ctl.signal,
    });
    const text = await res.text();
    if (res.status === 401) throw new Error('the relay refused the key. Copy the current key from the Freeslide app screen.');
    if (!text) return { ok: res.ok, status: res.status };
    try {
      return JSON.parse(text);
    } catch (e) {
      return { ok: res.ok, status: res.status, raw: text.slice(0, 2000) };
    }
  } finally {
    clearTimeout(t);
  }
}

const doCommand = (action, args) => call('POST', '/v1/do', { action, args: args || {} });

async function runTool(name, a) {
  switch (name) {
    case 'phone_status':
      return call('GET', '/v1/status');
    case 'phone_state':
      return doCommand('state');
    case 'phone_shot':
      return doCommand('shot');
    case 'phone_tap':
      return doCommand('tap', { x: a.x, y: a.y });
    case 'phone_press':
      return doCommand('press', { id: a.id });
    case 'phone_long':
      return doCommand('long', { id: a.id });
    case 'phone_type':
      return doCommand('type', a.id === undefined ? { text: a.text } : { id: a.id, text: a.text });
    case 'phone_enter':
      return doCommand('enter');
    case 'phone_swipe':
      return doCommand('swipe', { x1: a.x1, y1: a.y1, x2: a.x2, y2: a.y2, ms: a.ms === undefined ? 300 : a.ms });
    case 'phone_drag':
      return doCommand('drag', { x1: a.x1, y1: a.y1, x2: a.x2, y2: a.y2, ms: a.ms === undefined ? 1200 : a.ms });
    case 'phone_scroll':
      return doCommand('scroll', { down: a.down === undefined ? true : !!a.down });
    case 'phone_key':
      return doCommand('key', { name: a.name });
    case 'phone_open':
      return doCommand('open', { package: a.package });
    case 'phone_apps':
      return doCommand('apps', { query: a.query || '' });
    case 'phone_notifications':
      return doCommand('notifications');
    case 'phone_stop':
      return doCommand('stop');
    case 'phone_goal':
      return call('POST', '/v1/goal', { text: a.text });
    default:
      throw new Error('no such tool: ' + name);
  }
}

function text(s) {
  return { content: [{ type: 'text', text: s }] };
}

async function handle(msg) {
  const { id, method, params } = msg;
  if (method === 'initialize') {
    const want = (params && params.protocolVersion) || '2024-11-05';
    return ok(id, {
      protocolVersion: want,
      capabilities: { tools: { listChanged: false } },
      serverInfo: { name: 'freeslide', version: '1.0.0' },
    });
  }
  if (method === 'notifications/initialized' || method === 'notifications/cancelled') return;
  if (method === 'ping') return ok(id, {});
  if (method === 'tools/list') return ok(id, { tools: TOOLS });
  if (method === 'tools/call') {
    const name = params && params.name;
    const args = (params && params.arguments) || {};
    try {
      const out = await runTool(name, args);
      const body = typeof out === 'string' ? out : JSON.stringify(out);
      return ok(id, text(body.length > 60000 ? body.slice(0, 60000) + '…' : body));
    } catch (e) {
      const m = e && e.name === 'AbortError' ? 'the relay did not answer in 45s, check that the phone is connected' : String((e && e.message) || e);
      return ok(id, { content: [{ type: 'text', text: 'error: ' + m }], isError: true });
    }
  }
  if (id !== undefined) fail(id, -32601, 'method not found: ' + method);
}

let buf = '';
process.stdin.setEncoding('utf8');
process.stdin.on('data', (chunk) => {
  buf += chunk;
  let i;
  while ((i = buf.indexOf('\n')) >= 0) {
    const line = buf.slice(0, i).trim();
    buf = buf.slice(i + 1);
    if (!line) continue;
    let msg;
    try {
      msg = JSON.parse(line);
    } catch (e) {
      continue;
    }
    handle(msg).catch((e) => {
      if (msg && msg.id !== undefined) fail(msg.id, -32603, String((e && e.message) || e));
    });
  }
});

if (!KEY) {
  // Still start, so the agent sees the tools and a clear error instead of a dead server.
  process.stderr.write('freeslide: FREESLIDE_KEY is not set, calls will fail until it is\n');
}
