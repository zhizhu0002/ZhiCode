import assert from "node:assert/strict";

export const getAgentDir = () => process.env.ZHI_TEST_AGENT_DIR;
export const SettingsManager = { create: () => ({ getOrCreateDeviceId: () => "test-device" }) };
const models = [{ id: "test-model", name: "Test", baseUrl: "https://example.test/v1", input: ["text"] }];
export const ModelRuntime = {
    async create() {
        return {
            async login(provider, type, interaction) {
                assert.equal(type, "oauth");
                switch (process.env.ZHI_TEST_LOGIN_SCENARIO) {
                    case "select": {
                        const answer = await interaction.prompt({
                            type: "select",
                            message: "Choose login method",
                            options: [{ id: "browser", label: "Browser" }, { id: "device", label: "Device code" }],
                        });
                        assert.equal(answer, "device");
                        interaction.notify({ type: "device_code", verificationUri: "https://example.test/login", userCode: "ABCD" });
                        break;
                    }
                    case "text":
                        assert.equal(await interaction.prompt({ type: "text", message: "Enterprise domain (blank for public)" }), "");
                        break;
                    case "callback": {
                        interaction.notify({ type: "auth_url", url: "https://example.test/authorize" });
                        const abort = new AbortController();
                        const result = interaction.prompt({ type: "manual_code", message: "Paste redirect URL", signal: abort.signal });
                        setTimeout(() => abort.abort(), 100);
                        await assert.rejects(result, { name: "AbortError" });
                        break;
                    }
                    case "error":
                        throw new Error("private-token-must-not-be-logged");
                }
            },
            async logout() {},
            async refresh() { throw new Error("offline"); },
            async settleCredentialWrites() {},
            async getAvailable() { throw new Error("offline"); },
            getModels() { return models; },
        };
    },
};
