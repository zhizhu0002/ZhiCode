import assert from "node:assert/strict";
import { test } from "node:test";
import { mkdir, mkdtemp, writeFile, rm } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { installSubagentsBridge } from "../../main/assets/pi/zhicode-subagents.mjs";

async function fixture(t, override = {}) {
  const root = await mkdtemp(join(tmpdir(), "package-"));
  await mkdir(join(root, "bundle"));
  await writeFile(join(root, "bundle", "capability-ceiling.js"), `
    exports.registerSubagentCapabilityCeiling = (options) => {
      if (!options.ceiling.denyExtensions || options.ceiling.allowedTools.includes("bash")) throw Error("unsafe");
      return { dispose() {} };
    }
  `);
  const handlers = new Map();
  const bus = new Map();
  const snapshots = [];
  const state = { subagentsEnabled: true, ...override };
  const pi = {
    on: (name, callback) => handlers.set(name, callback),
    events: {
      on(name, callback) { bus.set(name, callback); return () => bus.delete(name); },
      emit(name, payload) { bus.get(name)?.(payload); },
    },
  };
  const ctx = {
    mode: "rpc",
    model: { provider: "parent", id: "model" },
    sessionManager: { getSessionId: () => "session-1" },
    ui: { setStatus: (_key, json) => snapshots.push(JSON.parse(json)), notify() {} },
  };
  installSubagentsBridge(pi, () => state, root);
  await handlers.get("session_start")({}, ctx);
  t.after(async () => {
    handlers.get("session_shutdown")();
    await rm(root, { recursive: true, force: true });
  });
  return { pi, state, snapshots, call: (name, event) => handlers.get(name)(event, ctx) };
}

test("managed child uses the saved route and launch guard", async (t) => {
  const f = await fixture(t, { subagentModel: "custom/family/model" });
  const event = { toolName: "subagent", toolCallId: "call-1", input: { agent: "reviewer", task: "Review a change", model: "other/model" } };
  assert.equal(f.call("tool_call", event), undefined);
  assert.equal(event.input.model, "custom/family/model");
  assert.equal(f.snapshots.at(-1).status, "running");
  assert.equal(f.call("tool_call", { ...event, input: { workflow: true } }).block, true);
  f.state.subagentModelError = "Missing model";
  assert.equal(f.call("tool_call", event).reason, "Missing model");
  assert.equal(f.call("tool_call", { ...event, toolName: "acp_delegate" }), undefined);
});

test("saved thinking is applied to the child model, including explicit off", async (t) => {
  const f = await fixture(t, { subagentModel: "custom/family/model", subagentThinking: "high" });
  const launch = (id) => {
    const event = { toolName: "subagent", toolCallId: id, input: { agent: "reviewer", task: "Review a change", model: "other/model:max" } };
    assert.equal(f.call("tool_call", event), undefined);
    return event.input.model;
  };
  assert.equal(launch("call-1"), "custom/family/model:high");
  f.state.subagentModel = "";
  f.state.subagentThinking = "off";
  assert.equal(launch("call-2"), "parent/model:off");
  f.state.subagentThinking = "";
  assert.equal(launch("call-3"), "parent/model");
});

test("background status and completion are routed back to the launch card", async (t) => {
  const f = await fixture(t);
  f.pi.events.on("subagents:rpc:v1:request", ({ requestId }) => {
    f.pi.events.emit("subagents:rpc:v1:reply:" + requestId, {
      success: true, data: { asyncSnapshot: { runs: [{
        id: "job-1", state: "running", children: [{ model: "child/m", progressText: "Reviewing" }],
      }] } },
    });
  });
  const event = { toolName: "subagent", toolCallId: "call-1", input: { agent: "reviewer" }, details: { asyncId: "job-1" } };
  f.call("tool_result", event);
  assert.equal(f.snapshots.at(-1).status, "queued");
  await new Promise(resolve => setTimeout(resolve, 400));
  assert.equal(f.snapshots.at(-1).status, "running");
  assert.equal(f.snapshots.at(-1).progress, "Reviewing");
  f.pi.events.emit("subagent:async-complete", { runId: "job-1", status: "completed", summary: "Reviewed" });
  assert.equal(f.snapshots.at(-1).status, "completed");
  assert.equal(f.snapshots.at(-1).output, "Reviewed");
  assert.equal(f.snapshots.at(-1).toolCallId, "call-1");
});

test("a completion that arrives before the launch result is still attached", async (t) => {
  const f = await fixture(t);
  f.pi.events.emit("subagent:async-complete", { runId: "job-1", status: "stopped" });
  f.call("tool_result", { toolName: "subagent", toolCallId: "call-1", input: { agent: "reviewer" }, details: { asyncId: "job-1" } });
  assert.equal(f.snapshots.at(-1).status, "cancelled");
  assert.equal(f.snapshots.at(-1).toolCallId, "call-1");
});

test("foreground and background work share the configured launch limit", async (t) => {
  const f = await fixture(t, { subagentMaxConcurrent: 1 });
  const first = { toolName: "subagent", toolCallId: "call-1", input: { agent: "reviewer" } };
  const second = { ...first, toolCallId: "call-2", input: { agent: "scout" } };
  assert.equal(f.call("tool_call", first), undefined);
  assert.match(f.call("tool_call", second).reason, /并发已达上限/);
  f.call("tool_result", { ...first, details: { asyncId: "job-1" } });
  assert.match(f.call("tool_call", second).reason, /并发已达上限/);
  f.pi.events.emit("subagent:async-complete", { runId: "job-1", status: "completed" });
  assert.equal(f.call("tool_call", second), undefined);
});

