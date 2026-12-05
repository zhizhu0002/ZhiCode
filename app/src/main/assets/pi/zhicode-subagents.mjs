import { randomUUID } from "node:crypto";
import { open, readdir } from "node:fs/promises";
import { dirname, join, resolve } from "node:path";
import { pathToFileURL } from "node:url";

const STATUS_KEY = "zhicode_subagent";
const VIEW_KEY = "zhicode_subagent_view";
const VIEW_INTERVAL_MS = 1000;
const VIEW_BYTES = 256 * 1024;
const VIEW_ENTRIES = 60;
const VIEW_CHARS = 48 * 1024;
const READ_TOOLS = ["read", "grep", "find", "ls"];
const TOOL = "subagent";
const STATUS = {
  queued: "queued", pending: "queued", running: "running",
  completed: "completed", complete: "completed", failed: "failed", rejected: "failed",
  partial: "failed", stopped: "cancelled", aborted: "cancelled", paused: "paused",
};

export function subagentCardId(toolCallId) {
  return "pi_" + toolCallId.replace(/[^A-Za-z0-9_-]/g, "_").slice(0, 100);
}

function clip(value, max) {
  return typeof value === "string" ? value.slice(0, max) : "";
}

/** 把子会话转写的尾部合并成界面条目。 */
function transcriptEntries(buffer) {
  const lines = buffer.toString("utf8").split("\n");
  const entries = [];
  for (const line of lines) {
    if (!line.endsWith("}")) continue;
    let record;
    try { record = JSON.parse(line); } catch { continue; }
    if (record.recordType !== "message") continue;
    if (record.role === "toolResult") {
      const call = entries.findLast(entry => entry.id === record.toolCallId);
      const result = { o: clip(record.text, 2000) };
      if (record.isError === true) result.e = true;
      if (call) Object.assign(call, result);
      else entries.push({ k: "c", n: clip(record.toolName, 80), ...result });
      continue;
    }
    if (record.role !== "assistant") continue;
    const parts = Array.isArray(record.message?.content) ? record.message.content : [];
    const thinking = parts.filter(part => part.type === "thinking").map(part => part.thinking).join("\n");
    if (thinking) entries.push({ k: "h", t: clip(thinking, 4000) });
    const text = parts.filter(part => part.type === "text").map(part => part.text).join("") || record.text;
    if (text) entries.push({ k: "t", t: clip(text, 4000) });
    for (const part of parts) {
      if (part.type === "toolCall") entries.push({ k: "c", id: part.id, n: clip(part.name, 80), a: clip(JSON.stringify(part.arguments), 400) });
    }
    if (record.errorMessage) entries.push({ k: "t", t: clip(record.errorMessage, 4000) });
  }
  const kept = [];
  let size = 0;
  for (const entry of entries.reverse()) {
    delete entry.id;
    size += JSON.stringify(entry).length;
    if (kept.length >= VIEW_ENTRIES || (size > VIEW_CHARS && kept.length > 0)) break;
    kept.push(entry);
  }
  return kept.reverse();
}

async function readTail(path) {
  const handle = await open(path, "r").catch(() => null);
  if (!handle) return null;
  try {
    const { size } = await handle.stat();
    if (size === 0) return null;
    const length = Math.min(size, VIEW_BYTES);
    const buffer = Buffer.alloc(length);
    await handle.read(buffer, 0, length, size - length);
    const start = length < size ? buffer.indexOf(10) + 1 : 0;
    return buffer.subarray(start);
  } finally {
    await handle.close();
  }
}

export function installSubagentsBridge(pi, readState, packagePath = "/root/.pi/agent/npm/node_modules/pi-subagents") {
  let session;
  let ceiling;
  let refreshTimer;
  let refreshing = false;
  let refreshAgain = false;
  let watch;
  let viewTimer;
  const jobs = new Map();
  // 卡片 runId → { runId: 上游 runId, task }
  const runs = new Map();
  const launching = new Set();
  const earlyCompletions = new Map();

  function rememberRun(cardRunId, runId, task) {
    if (!cardRunId) return;
    if (runs.size >= 64) runs.delete(runs.keys().next().value);
    const known = runs.get(cardRunId);
    runs.set(cardRunId, { runId: runId || known?.runId, task: task ?? known?.task ?? "" });
  }

  async function tick() {
    const owner = session;
    if (!owner) return;
    const cardRunId = readState().subagentWatchRun || "";
    if (!cardRunId) { watch = undefined; return; }
    if (watch?.cardRunId !== cardRunId) watch = { cardRunId, runId: runs.get(cardRunId)?.runId, stamp: "" };
    const runId = watch.runId || runs.get(cardRunId)?.runId;
    if (!runId) return;
    watch.path ||= await findTranscript(runId).catch(() => undefined);
    if (session !== owner || !watch.path) return;
    const tail = await readTail(watch.path).catch(() => null);
    if (session !== owner || !tail) return;
    const stamp = tail.length + ":" + tail.subarray(-256).toString("latin1");
    if (stamp === watch.stamp) return;
    watch.stamp = stamp;
    owner.ui.setStatus(VIEW_KEY, JSON.stringify({ runId: cardRunId, task: runs.get(cardRunId)?.task || "", entries: transcriptEntries(tail) }));
  }

  async function findTranscript(runId) {
    const sessionFile = session?.sessionManager.getSessionFile();
    if (!sessionFile) return undefined;
    const dir = join(dirname(sessionFile), "subagent-artifacts");
    const name = (await readdir(dir).catch(() => [])).find(file => file.startsWith(runId + "_") && file.endsWith("_transcript.jsonl"));
    return name ? join(dir, name) : undefined;
  }

  function publish(card, next) {
    if (!session) return;
    Object.assign(card, next);
    session.ui.setStatus(STATUS_KEY, JSON.stringify(card));
  }

  function complete(card, data) {
    const status = STATUS[data.status] || (data.success === true ? "completed" : "failed");
    const output = data.summary || data.error || data.results?.map(row => row.summary || row.error).filter(Boolean).join("\n");
    publish(card, { status, output: String(output || "").slice(0, 32_768) });
  }

  function cleanup() {
    ceiling?.dispose();
    ceiling = undefined;
    session = undefined;
    jobs.clear();
    launching.clear();
    earlyCompletions.clear();
    clearTimeout(refreshTimer);
    clearInterval(viewTimer);
    refreshTimer = undefined;
    viewTimer = undefined;
    watch = undefined;
  }

  pi.on("session_start", async (_event, ctx) => {
    cleanup();
    if (ctx.mode !== "rpc" || !readState().subagentsEnabled) return;
    session = ctx;
    viewTimer = setInterval(() => void tick(), VIEW_INTERVAL_MS);
    viewTimer.unref?.();
    try {
      const api = await import(pathToFileURL(packagePath + "/bundle/capability-ceiling.js").href);
      if (session !== ctx) return;
      ceiling = api.registerSubagentCapabilityCeiling({
        sessionId: ctx.sessionManager.getSessionId(),
        source: "zhicode",
        ceiling: { allowedTools: READ_TOOLS },
      });
    } catch {
      ctx.ui.notify("子 Agent 权限接口加载失败，请重新安装 pi-subagents", "error");
    }
  });
  pi.on("session_shutdown", cleanup);
  pi.on("turn_end", () => launching.clear());
  pi.on("tool_execution_update", (event) => {
    if (event.toolName !== TOOL) return;
    rememberRun(subagentCardId(event.toolCallId), event.partialResult?.details?.results?.[0]?.runId);
  });

  pi.on("before_agent_start", (event, ctx) => {
    if (ctx.mode !== "rpc" || !session || !ceiling || !readState().subagentsEnabled) return;
    const entry = resolve(packagePath, "bundle/index.js");
    if (!pi.getAllTools().some(tool => tool.name === TOOL && tool.sourceInfo?.path === entry)) return;
    const active = pi.getActiveTools();
    if (!active.includes(TOOL)) pi.setActiveTools([...active, TOOL]);
    const options = event.systemPromptOptions;
    if (!options.selectedTools.includes(TOOL)) options.selectedTools.push(TOOL);
    options.promptGuidelines.push(
      "When the user asks to delegate, use the subagent tool for read-only work: one call per task with { agent, task } and no other parameters. Read-only agents: scout (locates code and answers questions about the project), reviewer (reviews a change), oracle (recommends the safest next step without editing). Do not substitute a shell-launched Pi process. Explain if the requested child task requires shell commands or file changes.",
    );
  });

  pi.on("tool_call", (event, ctx) => {
    if (event.toolName !== TOOL || !session) return;
    const input = event.input;
    const state = readState();
    if (!state.subagentsEnabled || !ceiling) return { block: true, reason: "子 Agent 未就绪" };
    const extra = Object.keys(input).filter(key => !["agent", "task", "model", "async", "label", "context", "timeoutMs"].includes(key));
    if (!input.agent || extra.length > 0) {
      return { block: true, reason: `请用 agent 和 task 启动子 Agent，可用 agent：scout、reviewer、oracle${extra.length ? `，不支持参数：${extra.join("、")}` : ""}` };
    }
    if (state.subagentModelError) return { block: true, reason: state.subagentModelError };
    const limit = Number.isInteger(state.subagentMaxConcurrent) ? state.subagentMaxConcurrent : 4;
    if (launching.size + jobs.size >= limit) {
      return { block: true, reason: `子 Agent 并发已达上限（${limit}），请等待现有任务结束` };
    }
    launching.add(event.toolCallId);
    const model = state.subagentModel || (ctx.model && ctx.model.provider + "/" + ctx.model.id);
    if (model) input.model = state.subagentThinking ? `${model}:${state.subagentThinking}` : model;
    const task = String(input.task || "").slice(0, 4096);
    rememberRun(subagentCardId(event.toolCallId), undefined, task);
    publish({
      runId: subagentCardId(event.toolCallId), toolCallId: event.toolCallId,
      agent: String(input.agent || "Agent").slice(0, 120),
      task, status: "running", model: model || "",
    }, {});
  });

  function queueRefresh() {
    if (!session || jobs.size === 0) return;
    if (refreshing) { refreshAgain = true; return; }
    if (refreshTimer) return;
    refreshTimer = setTimeout(() => {
      refreshTimer = undefined;
      const owner = session;
      if (!owner || jobs.size === 0) return;
      refreshing = true;
      const requestId = randomUUID();
      let unsubscribe;
      const finish = () => {
        clearTimeout(timeout);
        unsubscribe?.();
        refreshing = false;
        if (refreshAgain) { refreshAgain = false; queueRefresh(); }
      };
      const timeout = setTimeout(finish, 3000);
      unsubscribe = pi.events.on("subagents:rpc:v1:reply:" + requestId, (reply) => {
        try {
          if (session !== owner || reply?.success !== true) return;
          for (const row of reply.data?.asyncSnapshot?.runs || []) {
            const card = jobs.get(row.id);
            if (!card) continue;
            const child = row.children?.[0] || row;
            const status = STATUS[row.state];
            publish(card, {
              status: status === "queued" || status === "running" ? status : card.status,
              model: child.model || card.model,
              progress: (child.progressText || child.activity?.currentTool || "").slice(0, 4096),
              elapsedMs: row.startedAt ? Math.max(0, (row.endedAt || Date.now()) - row.startedAt) : 0,
            });
          }
        } finally { finish(); }
      });
      pi.events.emit("subagents:rpc:v1:request", { version: 1, requestId, method: "status", params: {} });
    }, 250);
  }

  pi.on("tool_result", (event) => {
    if (!session || event.toolName !== TOOL) return;
    launching.delete(event.toolCallId);
    if (!event.details?.asyncId || event.details.mode === "management") return;
    const { asyncId, results } = event.details;
    const child = results?.[0];
    const card = {
      runId: subagentCardId(event.toolCallId), toolCallId: event.toolCallId,
      agent: String(child?.agent || event.input?.agent || "Agent").slice(0, 120),
      task: String(child?.task || event.input?.task || "").slice(0, 4096),
      status: event.isError ? "failed" : "queued",
      model: child?.model || event.input?.model || "",
    };
    if (event.isError) return;
    if (jobs.size >= 64) jobs.delete(jobs.keys().next().value);
    jobs.set(asyncId, card);
    rememberRun(card.runId, asyncId, card.task);
    const completed = earlyCompletions.get(asyncId);
    if (completed) {
      earlyCompletions.delete(asyncId);
      jobs.delete(asyncId);
      complete(card, completed);
      return;
    }
    publish(card, {});
    queueRefresh();
  });

  for (const name of ["subagent:jobs-changed", "subagent:child-status", "subagent:process-terminal"]) {
    pi.events.on(name, queueRefresh);
  }
  pi.events.on("subagent:async-complete", (data) => {
    if (!session || data.awaitedByWorkflow) return;
    const id = data.id || data.runId;
    if (!id) return;
    const card = jobs.get(id) || jobs.get(data.runId);
    if (!card) {
      if (earlyCompletions.size >= 64) earlyCompletions.delete(earlyCompletions.keys().next().value);
      earlyCompletions.set(id, data);
      return;
    }
    jobs.delete(id);
    jobs.delete(data.runId);
    complete(card, data);
  });
}

