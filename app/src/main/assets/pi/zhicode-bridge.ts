import { createWriteToolDefinition, generateUnifiedPatch, type ExtensionAPI, type ExtensionContext } from "@earendil-works/pi-coding-agent";
import { Type } from "typebox";
import * as fs from "node:fs";
import * as path from "node:path";
import { installSubagentsBridge } from "./zhicode-subagents.mjs";

const RUNTIME_STATE_PATH = "/etc/zhicode/runtime-state.json";
const PLANS_DIR = "/etc/zhicode/plans";
const HOST_TOOLS = new Set(["AndroidShell", "Root", "Shizuku", "AndroidIntent", "Sandbox", "Debug", "ui_canvas", "WebSearch", "WebFetch"]);
const INTERNAL_INTERACTION_TOOLS = new Set(["AskUserQuestion", "EnterPlanMode", "ExitPlanMode"]);
const MAX_WRITE_DIFF_INPUT_BYTES = 128 * 1024;
const MAX_WRITE_DIFF_LINE_PAIRS = 4_000_000;

interface RuntimeState {
  permissionMode: string;
  previousPermissionMode: string;
  rootEnabled: boolean;
  shizukuEnabled: boolean;
  webSearchEnabled: boolean;
  subagentModel?: string;
  subagentModelError?: string;
  subagentThinking?: string;
  subagentsEnabled?: boolean;
  subagentMaxConcurrent?: number;
  subagentWatchRun?: string;
}

function readRuntimeState(): RuntimeState {
  const fallbackMode = process.env.ZHICODE_PERMISSION_MODE || "default";
  const fallback: RuntimeState = {
    permissionMode: fallbackMode,
    previousPermissionMode: fallbackMode === "plan" ? "default" : fallbackMode,
    rootEnabled: process.env.ZHICODE_ROOT_ENABLED === "1",
    shizukuEnabled: process.env.ZHICODE_SHIZUKU_ENABLED === "1",
    webSearchEnabled: process.env.ZHICODE_WEB_SEARCH_ENABLED !== "0",
  };
  try {
    const raw = fs.readFileSync(RUNTIME_STATE_PATH, "utf8");
    const parsed = JSON.parse(raw);
    const mode = String(parsed.permissionMode || fallback.permissionMode);
    const prev = String(parsed.previousPermissionMode || (mode === "plan" ? fallback.previousPermissionMode : mode));
    return {
      permissionMode: mode,
      previousPermissionMode: prev === "plan" ? "default" : prev,
      rootEnabled: Boolean(parsed.rootEnabled ?? fallback.rootEnabled),
      shizukuEnabled: Boolean(parsed.shizukuEnabled ?? fallback.shizukuEnabled),
      webSearchEnabled: Boolean(parsed.webSearchEnabled ?? fallback.webSearchEnabled),
      subagentModel: String(parsed.subagentModel || ""),
      subagentModelError: String(parsed.subagentModelError || ""),
      subagentThinking: String(parsed.subagentThinking || ""),
      subagentsEnabled: parsed.subagentsEnabled === true,
      subagentMaxConcurrent: Number(parsed.subagentMaxConcurrent),
      subagentWatchRun: String(parsed.subagentWatchRun || ""),
    };
  } catch {
    return fallback;
  }
}

function writeRuntimePermissionMode(permissionMode: string, previousPermissionMode: string) {
  try {
    let parsed: Record<string, unknown> = {};
    try {
      parsed = JSON.parse(fs.readFileSync(RUNTIME_STATE_PATH, "utf8")) as Record<string, unknown>;
    } catch {
      const live = readRuntimeState();
      parsed = {
        rootEnabled: live.rootEnabled,
        shizukuEnabled: live.shizukuEnabled,
        webSearchEnabled: live.webSearchEnabled,
      };
    }
    parsed.permissionMode = permissionMode;
    parsed.previousPermissionMode = previousPermissionMode === "plan" ? "default" : previousPermissionMode;
    fs.mkdirSync(path.dirname(RUNTIME_STATE_PATH), { recursive: true });
    const tmp = `${RUNTIME_STATE_PATH}.tmp`;
    fs.writeFileSync(tmp, JSON.stringify(parsed, null, 2), "utf8");
    fs.renameSync(tmp, RUNTIME_STATE_PATH);
  } catch {
    // 宿主侧仍会在下次配置同步时刷新状态。
  }
}

function isRiskyCommand(cmd: string): boolean {
  const trimmed = (cmd || "").trim();
  if (!trimmed) return false;
  const patterns = [
    /\b(sudo|su|doas|run-as|reboot|shutdown|halt|poweroff|mkfs\S*|fdisk|parted|shred|fastboot|setprop|svc|mount|umount|insmod|rmmod|modprobe)\b/i,
    /\brm\s+(-[A-Za-z]*r[A-Za-z]*f|-[A-Za-z]*f[A-Za-z]*r|--recursive\s+--force|--force\s+--recursive)\b/,
    /\bdd\b[^\n]*\bof=\/dev\//,
    /\bpm\s+(install|uninstall|clear|enable|disable|grant|revoke)\b/,
    /\bam\s+(start|startservice|force-stop|kill|broadcast)\b/,
    /(?:curl|wget)[^\n|]*\|\s*(?:sh|bash)\b/,
    /\bgit\s+(push\s+--force|push\s+-f|reset\s+--hard|clean\s+-[A-Za-z]*f)\b/,
    /(?:^|\s)\/(system|vendor|product|data\/adb|init\.rc|boot)\b/,
  ];
  return patterns.some((re) => re.test(trimmed));
}

function classifyTool(toolName: string, input: Record<string, unknown>): {
  kind: "read" | "write" | "exec" | "system";
  highRisk: boolean;
  summary: string;
} {
  const lower = toolName.toLowerCase();
  if (lower === "read" || lower === "grep" || lower === "find" || lower === "ls") {
    const target = String(input.path ?? input.query ?? input.url ?? "");
    return { kind: "read", highRisk: false, summary: target };
  }
  if (lower === "write" || lower === "edit") {
    return { kind: "write", highRisk: false, summary: String(input.path ?? "") };
  }
  if (lower === "bash") {
    const cmd = String(input.command ?? "");
    return { kind: "exec", highRisk: isRiskyCommand(cmd), summary: cmd };
  }
  return { kind: "system", highRisk: false, summary: JSON.stringify(input).slice(0, 180) };
}

async function callBridge(
  ctx: ExtensionContext,
  toolCallId: string,
  tool: string,
  input: Record<string, unknown>,
  signal?: AbortSignal,
) {
  const raw = await ctx.ui.input("zhicode_host_tool", JSON.stringify({ toolCallId, tool, input }), { signal });
  const payload = raw ? JSON.parse(raw) as {
    isError?: boolean;
    exitCode?: number;
    text?: string;
    images?: Array<{ data: string; mimeType?: string }>;
  } : { isError: true, exitCode: 1, text: "Android 宿主工具调用已取消或不可用" };

  const isError = payload.isError === true;
  const content: Array<{ type: "text"; text: string } | { type: "image"; data: string; mimeType: string }> = [
    { type: "text", text: payload.text ?? "" },
  ];
  for (const img of payload.images ?? []) {
    if (img.data) content.push({ type: "image", data: img.data, mimeType: img.mimeType || "image/png" });
  }
  return { content, isError, details: { exitCode: payload.exitCode ?? (isError ? 1 : 0), isError } };
}

async function readWriteDiffBase(filePath: string, remainingBytes: number) {
  try {
    const stat = await fs.promises.stat(filePath);
    if (!stat.isFile() || stat.size > remainingBytes) return undefined;
    const bytes = await fs.promises.readFile(filePath);
    if (bytes.length > remainingBytes || bytes.includes(0)) return undefined;
    const text = new TextDecoder("utf-8", { fatal: true, ignoreBOM: true }).decode(bytes);
    return { existed: true, text };
  } catch (error) {
    if ((error as NodeJS.ErrnoException).code === "ENOENT") return { existed: false, text: "" };
    return undefined;
  }
}

export default function (pi: ExtensionAPI) {
  pi.on("before_provider_headers", ({ headers }) => {
    for (const name of Object.keys(headers)) {
      if (name.toLowerCase() === "authorization" && headers[name] === "Bearer zhicode-kilo-anonymous") {
        headers[name] = null;
      }
    }
  });

  const state = readRuntimeState();
  let planStatus: "idle" | "planning" | "awaiting_approval" | "executing" | "cancelled" =
    state.permissionMode === "plan" ? "planning" : "idle";
  let planRevision = 0;
  let planFile = "";
  let previousPermissionMode = state.previousPermissionMode || "default";

  function notifyPlanStatus(ctx: ExtensionContext, permissionMode: string, text?: string) {
    ctx.ui.setStatus("zhicode_plan", JSON.stringify({
      status: planStatus,
      revision: planRevision,
      planFile,
      permissionMode,
      previousPermissionMode,
      planText: text ?? "",
    }));
  }

  pi.on("tool_call", async (event, ctx) => {
    if (HOST_TOOLS.has(event.toolName) || INTERNAL_INTERACTION_TOOLS.has(event.toolName)) return;
    const live = readRuntimeState();
    const input = (event.input ?? {}) as Record<string, unknown>;
    const info = classifyTool(event.toolName, input);

    if (info.kind === "read") return;

    const mode = (planStatus === "planning" || planStatus === "awaiting_approval")
      ? "plan"
      : (live.permissionMode || "default");
    if (mode === "plan") {
      return { block: true, reason: `Plan 只读模式已拦截 ${event.toolName}` };
    }
    if (mode === "bypassPermissions") {
      return;
    }

    const title = `zhi-perm:${event.toolName}:${info.highRisk ? "1" : "0"}`;
    const allowed = await ctx.ui.confirm(title, info.summary || event.toolName);
    if (!allowed) {
      return { block: true, reason: "用户拒绝了本次操作" };
    }
  });

  installSubagentsBridge(pi, readRuntimeState);

  pi.registerTool({
    ...createWriteToolDefinition(process.cwd()),
    defaultActive: false,
    renderResult: undefined,
    async execute(id, params, signal, _onUpdate, ctx) {
      let before: Awaited<ReturnType<typeof readWriteDiffBase>>;
      const tool = createWriteToolDefinition(ctx.cwd, {
        operations: {
          async mkdir(dir) {
            await fs.promises.mkdir(dir, { recursive: true });
          },
          async writeFile(filePath, content) {
            const remainingBytes = MAX_WRITE_DIFF_INPUT_BYTES - Buffer.byteLength(content, "utf8");
            if (remainingBytes >= 0 && !content.includes("\0")) {
              before = await readWriteDiffBase(filePath, remainingBytes);
            }
            if (signal?.aborted) throw new Error("Operation aborted");
            await fs.promises.writeFile(filePath, content, "utf8");
          },
        },
      });
      const result = await tool.execute(id, params, signal, undefined, ctx);
      if (!before || (before.existed && before.text === params.content)) return result;
      if (before.text.split("\n").length * params.content.split("\n").length > MAX_WRITE_DIFF_LINE_PAIRS) return result;

      const patch = generateUnifiedPatch(params.path, before.text, params.content);
      const diff = before.existed ? patch : patch.replace(/^--- [^\n]*/, "--- /dev/null");
      return { ...result, details: { diff } };
    },
  });

  pi.registerTool({
    name: "AskUserQuestion",
    label: "向用户提问",
    description: "Ask the user one or more structured or open-ended clarifying questions and wait for their answers.",
    promptSnippet: "Ask the user clarifying questions via an interactive card when requirements or trade-offs are ambiguous",
    parameters: Type.Object({
      questions: Type.Array(
        Type.Object({
          question: Type.String({ description: "Clear question text for the user" }),
          header: Type.Optional(Type.String({ description: "Short header label" })),
          multiSelect: Type.Optional(Type.Boolean()),
          options: Type.Optional(
            Type.Array(
              Type.Object({
                label: Type.String(),
                description: Type.Optional(Type.String()),
              }),
            ),
          ),
        }),
        { minItems: 1 },
      ),
    }),
    async execute(id, params, signal, _onUpdate, ctx) {
      const raw = await ctx.ui.input(
        "zhicode_question",
        JSON.stringify({ toolCallId: id, questions: params.questions }),
        { signal },
      );
      if (!raw) {
        return { content: [{ type: "text", text: "User cancelled answering questions." }], isError: true };
      }
      try {
        const reply = JSON.parse(raw) as { cancelled?: boolean; answers?: Record<string, unknown> };
        if (reply.cancelled || !reply.answers) {
          return { content: [{ type: "text", text: "User cancelled answering questions." }], isError: true };
        }
        const entries = Object.entries(reply.answers);
        const formatted = entries.length === 0
          ? "User submitted empty answers."
          : "User answers:\n" + entries.map(([q, a]) => `- ${q}: ${Array.isArray(a) ? a.join(", ") : String(a)}`).join("\n");
        return { content: [{ type: "text", text: formatted }], details: { answers: reply.answers } };
      } catch {
        return { content: [{ type: "text", text: raw }] };
      }
    },
  });

  pi.registerTool({
    name: "EnterPlanMode",
    label: "进入规划模式",
    description: "Switch to read-only planning mode to explore the codebase before proposing an implementation plan via ExitPlanMode.",
    promptSnippet: "Enter read-only plan mode before proposing a complex implementation plan",
    parameters: Type.Object({}),
    async execute(_id, _params, _signal, _onUpdate, ctx) {
      const live = readRuntimeState();
      if (live.permissionMode !== "plan") {
        previousPermissionMode = live.permissionMode || "default";
      } else if (live.previousPermissionMode) {
        previousPermissionMode = live.previousPermissionMode;
      }
      if (planStatus === "planning" || planStatus === "awaiting_approval") {
        return {
          content: [{ type: "text", text: `Already in plan mode. Continue read-only exploration and submit the complete plan with ExitPlanMode.\nPlan file: ${planFile || `${PLANS_DIR}/plan.md`}` }],
        };
      }
      planStatus = "planning";
      planRevision = Math.max(1, planRevision + 1);
      fs.mkdirSync(PLANS_DIR, { recursive: true });
      planFile = path.join(PLANS_DIR, `plan-${Date.now()}.md`);
      writeRuntimePermissionMode("plan", previousPermissionMode);
      notifyPlanStatus(ctx, "plan");
      return {
        content: [{
          type: "text",
          text: `Entered plan mode (read-only). Explore with read/grep/find/ls, clarify if needed via AskUserQuestion, then call ExitPlanMode with the full markdown plan.\nPlan file: ${planFile}`,
        }],
      };
    },
  });

  pi.registerTool({
    name: "ExitPlanMode",
    label: "提交实施计划",
    description: "Submit the complete implementation plan for user approval and exit read-only planning mode once approved.",
    promptSnippet: "Submit the finished markdown implementation plan for user approval",
    parameters: Type.Object({
      plan: Type.String({ description: "Complete implementation plan in Markdown" }),
    }),
    async execute(id, params, signal, _onUpdate, ctx) {
      const planText = String(params.plan ?? "").trim();
      if (!planText) {
        return { content: [{ type: "text", text: "ExitPlanMode requires a non-empty implementation plan." }], isError: true };
      }
      const live = readRuntimeState();
      if (live.permissionMode !== "plan" && planStatus !== "planning" && planStatus !== "awaiting_approval") {
        return { content: [{ type: "text", text: "ExitPlanMode requires an active planning workflow (call EnterPlanMode first)." }], isError: true };
      }
      if (!planFile) {
        fs.mkdirSync(PLANS_DIR, { recursive: true });
        planFile = path.join(PLANS_DIR, `plan-${Date.now()}.md`);
      }
      fs.mkdirSync(path.dirname(planFile), { recursive: true });
      fs.writeFileSync(planFile, planText, "utf8");
      planRevision = Math.max(1, planRevision);
      planStatus = "awaiting_approval";
      notifyPlanStatus(ctx, "plan", planText);

      const raw = await ctx.ui.input(
        "zhicode_plan_approval",
        JSON.stringify({ toolCallId: id, plan: planText, revision: planRevision, path: planFile }),
        { signal },
      );
      if (!raw) {
        planStatus = "cancelled";
        const restoreMode = previousPermissionMode || "default";
        writeRuntimePermissionMode(restoreMode, restoreMode);
        notifyPlanStatus(ctx, restoreMode);
        return { content: [{ type: "text", text: "Plan approval request was cancelled." }], isError: true };
      }

      let decision = "cancel";
      let feedback = "";
      try {
        const reply = JSON.parse(raw) as { cancelled?: boolean; decision?: string; feedback?: string };
        if (reply.cancelled) {
          decision = "cancel";
        } else {
          decision = String(reply.decision || "cancel");
          feedback = String(reply.feedback || "").trim();
        }
      } catch {
        decision = raw === "approve" ? "approve" : "cancel";
      }

      if (decision === "approve") {
        planStatus = "executing";
        const restoreMode = previousPermissionMode || "default";
        writeRuntimePermissionMode(restoreMode, restoreMode);
        notifyPlanStatus(ctx, restoreMode, planText);
        return {
          content: [{
            type: "text",
            text: `The user approved the plan (revision ${planRevision}). Continue implementation under permission mode "${restoreMode}".\nPlan file: ${planFile}`,
          }],
        };
      }

      if (decision === "keep_planning") {
        planRevision += 1;
        planStatus = "planning";
        writeRuntimePermissionMode("plan", previousPermissionMode);
        notifyPlanStatus(ctx, "plan", planText);
        return {
          content: [{
            type: "text",
            text: `The user requested plan revisions (remain in read-only plan mode and call ExitPlanMode again after revising).\nFeedback: ${feedback || "(no extra feedback)"}`,
          }],
        };
      }

      planStatus = "cancelled";
      const restoreMode = previousPermissionMode || "default";
      writeRuntimePermissionMode(restoreMode, restoreMode);
      notifyPlanStatus(ctx, restoreMode);
      return {
        content: [{
          type: "text",
          text: `The user cancelled the plan workflow.${feedback ? `\nFeedback: ${feedback}` : ""}`,
        }],
        isError: true,
      };
    },
  });

  if (state.rootEnabled) {
    pi.registerTool({
      name: "Root",
      label: "Root 命令",
      description: "Execute a command on the Android host as root (uid 0) via su.",
      promptSnippet: "Run Android host superuser commands when explicitly needed",
      promptGuidelines: ["Use Root only when app-level Debian bash is insufficient and user requested privileged host operations."],
      parameters: Type.Object({
        command: Type.String({ description: "Command to execute as Android root (uid 0)" }),
        cwd: Type.Optional(Type.String()),
        timeout_ms: Type.Optional(Type.Number()),
      }),
      async execute(id, params, signal, _onUpdate, ctx) {
        return callBridge(ctx, id, "Root", params as unknown as Record<string, unknown>, signal);
      },
    });
  }

  if (state.shizukuEnabled) {
    pi.registerTool({
      name: "Shizuku",
      label: "Shizuku 命令",
      description: "Execute a command on the Android host as the shell user (uid 2000) via Shizuku.",
      promptSnippet: "Run Android shell commands via Shizuku without requiring Root",
      parameters: Type.Object({
        command: Type.String({ description: "Command to execute via Shizuku" }),
        cwd: Type.Optional(Type.String()),
        timeout_ms: Type.Optional(Type.Number()),
      }),
      async execute(id, params, signal, _onUpdate, ctx) {
        return callBridge(ctx, id, "Shizuku", params as unknown as Record<string, unknown>, signal);
      },
    });
  }

  pi.registerTool({
    name: "AndroidShell",
    label: "设备 Shell",
    description: "Run a native command on the Android host OS via /system/bin/sh using ZhiCode's app UID (no Root or Shizuku required).",
    promptSnippet: "Run native Android host commands via /system/bin/sh without Root or Shizuku",
    promptGuidelines: [
      "AndroidShell runs under ZhiCode's own app UID (untrusted_app), not uid 2000 or uid 0; use Bash for Ubuntu container tools (apt, git, node, python).",
      "Subject to Android app sandbox/SELinux limits: privileged commands (pm install, settings put, global input, screencap) require Shizuku or Root.",
    ],
    parameters: Type.Object({
      command: Type.String({ description: "Command to execute via Android /system/bin/sh" }),
      cwd: Type.Optional(Type.String()),
      timeout_ms: Type.Optional(Type.Number()),
    }),
    async execute(id, params, signal, _onUpdate, ctx) {
      return callBridge(ctx, id, "AndroidShell", params as unknown as Record<string, unknown>, signal);
    },
  });

  pi.registerTool({
    name: "AndroidIntent",
    label: "手机操作",
    description: "Launch Android intents, open URLs or apps, or trigger APK installation.",
    parameters: Type.Object({
      operation: Type.Optional(Type.String()),
      action: Type.Optional(Type.String()),
      uri: Type.Optional(Type.String()),
      path: Type.Optional(Type.String()),
      package: Type.Optional(Type.String()),
      app_name: Type.Optional(Type.String()),
      component: Type.Optional(Type.String()),
      mime_type: Type.Optional(Type.String()),
      categories: Type.Optional(Type.Array(Type.String())),
      flags: Type.Optional(Type.Number()),
    }),
    async execute(id, params, signal, _onUpdate, ctx) {
      return callBridge(ctx, id, "AndroidIntent", params as unknown as Record<string, unknown>, signal);
    },
  });

  pi.registerTool({
    name: "Sandbox",
    label: "Sandbox",
    description: "Control and inspect ZhiCode's built-in Android virtual app sandbox.",
    parameters: Type.Object({
      action: Type.String(),
      path: Type.Optional(Type.String()),
      package: Type.Optional(Type.String()),
      node: Type.Optional(Type.String()),
      text: Type.Optional(Type.String()),
      match: Type.Optional(Type.String()),
      annotate: Type.Optional(Type.Boolean()),
      with_ui: Type.Optional(Type.Boolean()),
      full_tree: Type.Optional(Type.Boolean()),
      x: Type.Optional(Type.Number()),
      y: Type.Optional(Type.Number()),
      x1: Type.Optional(Type.Number()),
      y1: Type.Optional(Type.Number()),
      x2: Type.Optional(Type.Number()),
      y2: Type.Optional(Type.Number()),
      duration_ms: Type.Optional(Type.Number()),
    }),
    async execute(id, params, signal, _onUpdate, ctx) {
      return callBridge(ctx, id, "Sandbox", params as unknown as Record<string, unknown>, signal);
    },
  });

  pi.registerTool({
    name: "Debug",
    label: "Debug",
    description: "Inspect Android sandbox guest or host process maps, modules, threads, memory, and Frida runtime.",
    parameters: Type.Object({
      scope: Type.Optional(Type.String()),
      action: Type.String(),
      package: Type.Optional(Type.String()),
      pid: Type.Optional(Type.Number()),
      filter: Type.Optional(Type.String()),
      address: Type.Optional(Type.String()),
      size: Type.Optional(Type.Number()),
      data: Type.Optional(Type.String()),
      format: Type.Optional(Type.String()),
      path: Type.Optional(Type.String()),
      script: Type.Optional(Type.String()),
      signal: Type.Optional(Type.Number()),
      max_lines: Type.Optional(Type.Number()),
      max_modules: Type.Optional(Type.Number()),
      max: Type.Optional(Type.Number()),
      timeout_ms: Type.Optional(Type.Number()),
    }),
    async execute(id, params, signal, _onUpdate, ctx) {
      return callBridge(ctx, id, "Debug", params as unknown as Record<string, unknown>, signal);
    },
  });

  pi.registerTool({
    name: "ui_canvas",
    label: "ui_canvas",
    description: "Inspect or customize ZhiCode's live UI canvas palette and layout parameters.",
    parameters: Type.Object({
      operation: Type.String(),
      palette: Type.Optional(Type.Record(Type.String(), Type.Unknown())),
      operations: Type.Optional(Type.Array(Type.Record(Type.String(), Type.Unknown()))),
    }),
    async execute(id, params, signal, _onUpdate, ctx) {
      return callBridge(ctx, id, "ui_canvas", params as unknown as Record<string, unknown>, signal);
    },
  });

  if (state.webSearchEnabled) {
    pi.registerTool({
      name: "WebSearch",
      label: "WebSearch",
      description: "Search the web using ZhiCode's configured search backend.",
      parameters: Type.Object({
        query: Type.String({ description: "Search query" }),
      }),
      async execute(id, params, signal, _onUpdate, ctx) {
        return callBridge(ctx, id, "WebSearch", params as unknown as Record<string, unknown>, signal);
      },
    });

    pi.registerTool({
      name: "WebFetch",
      label: "WebFetch",
      description: "Fetch and extract readable text from a web URL.",
      parameters: Type.Object({
        url: Type.String({ description: "HTTP/HTTPS URL to fetch" }),
      }),
      async execute(id, params, signal, _onUpdate, ctx) {
        return callBridge(ctx, id, "WebFetch", params as unknown as Record<string, unknown>, signal);
      },
    });
  }
}
