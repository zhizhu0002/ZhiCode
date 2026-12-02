import { createInterface } from "node:readline/promises";
import { join } from "node:path";
import { pathToFileURL } from "node:url";

const [sdkPath, provider, mode] = process.argv.slice(2);
const send = (data) => process.stdout.write("ZHICODE_SUBSCRIPTION:" + JSON.stringify(data) + "\n");
const cancellation = new AbortController();
const timeout = AbortSignal.timeout(300_000);
const signal = AbortSignal.any([cancellation.signal, timeout]);

try {
    const { ModelRuntime, SettingsManager, getAgentDir } =
        await import(pathToFileURL(sdkPath).href);
    const agentDir = getAgentDir();
    const authPath = join(agentDir, "auth.json");
    const runtime = await ModelRuntime.create({
        authPath,
        modelsPath: "/etc/zhicode/subscription-models.json",
        modelsStorePath: join(agentDir, "models-store.json"),
        refreshOnCreate: false,
        signal,
    });
    if (mode === "logout") {
        await runtime.logout(provider, { signal });
        send({ type: "success" });
    } else {
        const input = createInterface({ input: process.stdin, output: process.stdout, terminal: false });
        const cancel = () => cancellation.abort();
        input.once("close", cancel);
        try {
            const settings = SettingsManager.create(process.cwd(), agentDir, { projectTrusted: false });
            await runtime.login(provider, "oauth", {
                signal,
                prompt(prompt) {
                    if (prompt.type === "select") return Promise.resolve(prompt.options[0].id);
                    if (provider === "github-copilot" && prompt.type === "text") return Promise.resolve("");
                    send({ type: "prompt" });
                    const promptSignal = prompt.signal ? AbortSignal.any([signal, prompt.signal]) : signal;
                    return input.question("", { signal: promptSignal });
                },
                notify(event) {
                    if (event.type === "auth_url") send({ type: "browser", url: event.url });
                    if (event.type === "device_code") {
                        send({ type: "browser", url: event.verificationUri, code: event.userCode });
                    }
                },
            }, { getDeviceId: () => settings.getOrCreateDeviceId() });
        } finally {
            input.off("close", cancel);
            input.close();
            process.stdin.unref?.();
        }
        send({ type: "authorized" });
        const refreshSignal = AbortSignal.any([signal, AbortSignal.timeout(15_000)]);
        await runtime.refresh({ providers: [provider], signal: refreshSignal }).catch(() => {});
        await runtime.settleCredentialWrites();
        const models = await runtime.getAvailable(provider, { signal: AbortSignal.timeout(10_000) })
            .catch(() => runtime.getModels(provider));
        send({
            type: "success",
            baseUrl: models[0]?.baseUrl,
            models: models.map(({ id, name, reasoning, input, contextWindow, maxTokens, thinkingLevelMap }) =>
                ({ id, name, reasoning, input, contextWindow, maxTokens, thinkingLevelMap })),
        });
    }
} catch (error) {
    send({
        type: "error",
        reason: timeout.aborted ? "timeout" : error?.name === "CredentialSynchronizationError" ? "sync" : "login",
    });
    process.exitCode = 1;
}
