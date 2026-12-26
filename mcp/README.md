# freeslide MCP server

Gives an MCP-capable agent the phone's actions as tools, through the Freeslide relay.

One file, `server.js`, no dependencies. Node 18 or newer.

## What it needs

- The phone running Freeslide 1.5.0 or newer, with **Reachable through the relay** switched on and the relay phone token pasted in. The line under the switch must read `Connected to freeslide-relay.onrender.com`.
- The AI key from the app's screen. Revoking in the app replaces it, and the old key stops working at the phone's next check-in (under 30 seconds).
- A machine that can run `node` and reach the internet, staying on while the agent works. It does not have to be a laptop: a free cloud shell, a Raspberry Pi, or Termux on the phone itself all work. The phone cannot host the agent on its own.

## The key

The key is read from `FREESLIDE_KEY` in the environment and never written to a file by this server. Export it in the shell that starts your agent, so the agent's child process inherits it:

```
export FREESLIDE_KEY='paste the key from the app screen here'
```

`FREESLIDE_RELAY` is optional and defaults to `https://freeslide-relay.onrender.com`.

## Claude Code

```
claude mcp add --transport stdio freeslide -- node /absolute/path/to/freeslide/mcp/server.js
```

Run it from a shell where `FREESLIDE_KEY` is exported. Check it loaded with `claude mcp list`.

## Gemini CLI

Add this to `~/.gemini/settings.json`, then start `gemini` from the same shell that has `FREESLIDE_KEY` exported:

```json
{
  "mcpServers": {
    "freeslide": {
      "command": "node",
      "args": ["/absolute/path/to/freeslide/mcp/server.js"]
    }
  }
}
```

## Any other MCP agent

It is a plain stdio server speaking JSON-RPC 2.0. Spawn `node server.js` with `FREESLIDE_KEY` in the environment. It answers `initialize`, `tools/list`, `tools/call` and `ping`, and it echoes back whatever protocol version the client asks for.

## Tools

| Tool | What it does |
| --- | --- |
| `phone_status` | Whether the phone is connected and what it is doing. Call this first. |
| `phone_state` | The screen as numbered elements with labels and positions. |
| `phone_shot` | Screenshot as base64 JPEG. |
| `phone_tap` | Tap x, y. |
| `phone_press` | Press element id from `phone_state`. |
| `phone_long` | Long-press element id. |
| `phone_type` | Type text into element id, or the focused field. |
| `phone_enter` | Keyboard enter. |
| `phone_swipe`, `phone_drag` | Move across the screen. |
| `phone_scroll` | Scroll down or up. |
| `phone_key` | back, home, recents, notifications, quick, lock. |
| `phone_open` | Open an installed app by package name. |
| `phone_apps` | List installed apps. |
| `phone_notifications` | Read the notification shade. |
| `phone_stop` | Stop a running task. |
| `phone_goal` | Hand the phone a task in words and return at once. The phone runs it with its own model. |

## First test

With the agent running, ask it:

> Call phone_status, then phone_state, and tell me which app is in front.

You should see the phone's real screen listed back. Then:

> Tap the app drawer, open the calculator, and type 12 times 12.

Every tap goes through the app's Guard. Anything that spends, sends, deletes or changes settings is refused for a network caller, because nobody is watching that screen. The refusal comes back to the agent as the tool result, so it can tell you instead of trying again.

## Free or not

The server is free. The agent on top is the cost:

- **Gemini CLI** has a free tier with a personal Google account, rate limited per minute and per day. On the free tier Google uses your data to improve its products, which here means your screen contents.
- **Claude Code** needs a paid Claude plan or API credits.

The relay itself runs on a free Render instance. It sleeps after a quiet spell, so the first call after a pause can take up to a minute to wake it.
