import assert from "node:assert/strict";
import { test } from "node:test";
import { mkdir, mkdtemp, writeFile, rm } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { installSubagentsBridge, subagentCardId } from "../../main/assets/pi/zhicode-subagents.mjs";

async function fixture(t, override = {}) {
  const root = await mkdtemp(join(tmpdir(), "package-"));
  await mkdir(join(root, "bundle"));
  await writeFile(join(root, "bundle", "capability-ceiling.js"), `
    exports.registerSubagentCapabilityCeiling = (options) => {
      if (options.ceiling.denyExtensions || options.ceiling.allowedTools.includes("bash")) throw Error("unsafe");
      return { dispose() {} };
    }
  `);
  const handlers = new Map();
  const bus = new Map();
  const snapshots = [];
  const state = { subagentsEnabled: true, ...override };
  let activeTools = ["bash", "subagents_enable"];
  const pi = {
    on: (name, callback) => handlers.set(name, callback),
    getActiveTools: () => activeTools,
    getAllTools: () => [{ name: "subagent", sourceInfo: { path: join(root, "bundle", "index.js") } }],
    setActiveTools: (tools) => { activeTools = tools; },
    events: {
      on(name, callback) { bus.set(name, callback); return () => bus.delete(name); },
      emit(name, payload) { bus.get(name)?.(payload); },
    },
  };
  const ctx = {
    mode: "rpc",
    model: { provider: "parent", id: "model" },
    sessionManager: { getSessionId: () => "session-1", getSessionFile: () => join(root, "sessions", "parent.jsonl") },
    ui: { setStatus: (key, json) => snapshots.push({ key, ...JSON.parse(json) }), notify() {} },
  };
  installSubagentsBridge(pi, () => state, root);
  await handlers.get("session_start")({}, ctx);
  t.after(async () => {
    handlers.get("session_shutdown")();
    await rm(root, { recursive: true, force: true });
  });
  const views = () => snapshots.filter(row => row.key === "zhicode_subagent_view");
  return { pi, state, snapshots, views, root, call: (name, event) => handlers.get(name)(event, ctx) };
}

const sleep = (ms) => new Promise(resolve => setTimeout(resolve, ms));

async function transcript(t, file, records) {
  const dir = join(t.root, "sessions", "subagent-artifacts");
  await mkdir(dir, { recursive: true });
  await writeFile(join(dir, file), records.map(row => JSON.stringify(row)).join("\n") + "\n" + '{"recordType":"mess');
}

test("an enabled session declares the installed delegation tool before the first model request", async (t) => {
  const f = await fixture(t);
  const options = { selectedTools: ["bash", "subagents_enable"], promptGuidelines: [] };
  f.call("before_agent_start", { systemPromptOptions: options });
  assert.deepEqual(f.pi.getActiveTools(), ["bash", "subagents_enable", "subagent"]);
  assert.deepEqual(options.selectedTools, f.pi.getActiveTools());
  assert.match(options.promptGuidelines.join(" "), /subagent.*read-only/);
  assert.match(options.promptGuidelines.join(" "), /scout.*reviewer.*oracle/);
});

test("disabled integration and a same-named tool from another extension are left alone", async (t) => {
  const f = await fixture(t);
  const options = { selectedTools: ["bash"], promptGuidelines: [] };
  f.pi.getAllTools = () => [{ name: "subagent", sourceInfo: { path: "/vendor/other/index.js" } }];
  f.call("before_agent_start", { systemPromptOptions: options });
  assert.deepEqual(options.selectedTools, ["bash"]);
  const disabled = await fixture(t, { subagentsEnabled: false });
  disabled.call("before_agent_start", { systemPromptOptions: options });
  assert.deepEqual(options.selectedTools, ["bash"]);
});

test("managed child uses the saved route and launch guard", async (t) => {
  const f = await fixture(t, { subagentModel: "custom/family/model" });
  const event = { toolName: "subagent", toolCallId: "call-1", input: { agent: "reviewer", task: "Review a change", model: "other/model" } };
  assert.equal(f.call("tool_call", event), undefined);
  assert.equal(event.input.model, "custom/family/model");
  assert.equal(f.snapshots.at(-1).status, "running");
  assert.equal(f.call("tool_call", { ...event, input: { workflow: true } }).block, true);
  assert.match(f.call("tool_call", { ...event, input: { agent: "scout", workflow: true } }).reason, /workflow/);
  assert.match(f.call("tool_call", { ...event, input: { action: "list" } }).reason, /scout、reviewer、oracle/);
  assert.match(f.call("tool_call", { ...event, input: { tasks: [] } }).reason, /tasks/);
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

test("a watched background run streams its child transcript", async (t) => {
  const f = await fixture(t);
  await transcript(f, "job-1_reviewer_transcript.jsonl", [
    { recordType: "message", role: "user", text: "Task: Review" },
    { recordType: "message", role: "assistant", message: { content: [
      { type: "thinking", thinking: "hmm" },
      { type: "text", text: "Looking" },
      { type: "toolCall", id: "c1", name: "read", arguments: { path: "a.ts" } },
      { type: "toolCall", id: "c2", name: "grep", arguments: { pattern: "x" } },
    ] } },
    { recordType: "tool_start", toolName: "read" },
    { recordType: "message", role: "toolResult", toolCallId: "c1", toolName: "read", text: "contents" },
    { recordType: "message", role: "toolResult", toolCallId: "c2", toolName: "grep", text: "denied", isError: true },
    { recordType: "message", role: "toolResult", toolCallId: "c0", toolName: "ls", text: "a.ts" },
  ]);
  f.call("tool_result", { toolName: "subagent", toolCallId: "call-1", input: { agent: "reviewer", task: "Review" }, details: { asyncId: "job-1" } });
  const cardRunId = f.snapshots.at(-1).runId;
  f.state.subagentWatchRun = cardRunId;
  await sleep(1300);
  const view = f.views().at(-1);
  assert.equal(view.runId, cardRunId);
  assert.deepEqual(view.entries, [
    { k: "h", t: "hmm" },
    { k: "t", t: "Looking" },
    { k: "c", n: "read", a: '{"path":"a.ts"}', o: "contents" },
    { k: "c", n: "grep", a: '{"pattern":"x"}', o: "denied", e: true },
    { k: "c", n: "ls", o: "a.ts" },
  ]);
  const sent = f.views().length;
  await sleep(1100);
  assert.equal(f.views().length, sent);
});

test("a watched foreground run is found through its launch updates", async (t) => {
  const f = await fixture(t);
  await transcript(f, "run-9_reviewer_0_transcript.jsonl", [
    { recordType: "message", role: "assistant", text: "Done." },
  ]);
  f.call("tool_call", { toolName: "subagent", toolCallId: "call-1", input: { agent: "reviewer", task: "Review" } });
  f.call("tool_execution_update", { toolName: "subagent", toolCallId: "call-1", partialResult: { details: { results: [{ runId: "run-9" }] } } });
  f.state.subagentWatchRun = subagentCardId("call-1");
  await sleep(1300);
  assert.equal(f.views().at(-1)?.runId, subagentCardId("call-1"));
  assert.equal(f.views().at(-1)?.task, "Review");
  assert.deepEqual(f.views().at(-1)?.entries, [{ k: "t", t: "Done." }]);
});

