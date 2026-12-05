import { randomUUID } from "node:crypto";
import { pathToFileURL } from "node:url";

const STATUS_KEY = "zhicode_subagent";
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

export function installSubagentsBridge(pi, readState, packagePath = "/root/.pi/agent/npm/node_modules/pi-subagents") {
  let session;
  let ceiling;
  let refreshTimer;
  let refreshing = false;
  let refreshAgain = false;
  const jobs = new Map();
  const launching = new Set();
  const earlyCompletions = new Map();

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
    refreshTimer = undefined;
  }

  pi.on("session_start", async (_event, ctx) => {
    cleanup();
    if (ctx.mode !== "rpc" || !readState().subagentsEnabled) return;
    session = ctx;
    try {
      const api = await import(pathToFileURL(packagePath + "/bundle/capability-ceiling.js").href);
      if (session !== ctx) return;
      ceiling = api.registerSubagentCapabilityCeiling({
        sessionId: ctx.sessionManager.getSessionId(),
        source: "zhicode",
        ceiling: { allowedTools: READ_TOOLS, denyExtensions: true },
      });
    } catch {
      ctx.ui.notify("子 Agent 权限接口加载失败，请重新安装 pi-subagents", "error");
    }
  });
  pi.on("session_shutdown", cleanup);
  pi.on("turn_end", () => launching.clear());

  pi.on("tool_call", (event, ctx) => {
    if (event.toolName !== TOOL || !session) return;
    const input = event.input;
    const state = readState();
    if (!state.subagentsEnabled || !ceiling) return { block: true, reason: "子 Agent 未就绪" };
    if (!input.agent && !input.workflow && !input.tasks && !input.chain) {
      if (["guide", "list", "status", "wait", "stop", "reply", "interrupt"].includes(input.action)) return;
      return { block: true, reason: "此子 Agent 操作在 ZhiCode 中不可用" };
    }
    if (Object.keys(input).some(key => !["agent", "task", "model", "async", "label", "context", "timeoutMs"].includes(key))) {
      return { block: true, reason: "请在当前工作区用 agent 和 task 启动子 Agent，可分别启动多个任务" };
    }
    if (state.subagentModelError) return { block: true, reason: state.subagentModelError };
    const limit = Number.isInteger(state.subagentMaxConcurrent) ? state.subagentMaxConcurrent : 4;
    if (launching.size + jobs.size >= limit) {
      return { block: true, reason: `子 Agent 并发已达上限（${limit}），请等待现有任务结束` };
    }
    launching.add(event.toolCallId);
    const model = state.subagentModel || (ctx.model && ctx.model.provider + "/" + ctx.model.id);
    if (model) input.model = state.subagentThinking ? `${model}:${state.subagentThinking}` : model;
    publish({
      runId: subagentCardId(event.toolCallId), toolCallId: event.toolCallId,
      agent: String(input.agent || "Agent").slice(0, 120),
      task: String(input.task || "").slice(0, 4096), status: "running", model: model || "",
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

