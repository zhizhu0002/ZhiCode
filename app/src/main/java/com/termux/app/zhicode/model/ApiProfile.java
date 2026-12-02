package com.termux.app.zhicode.model;

import org.json.JSONObject;

import java.util.UUID;

/**
 * 一条 API 配置的**元数据**。
 *
 * <h3>密钥不在这里</h3>
 * 这个对象的 {@link #toJson()} 会写进设置的 {@code api_profiles_v1}，
 * 而设置是一个明文 JSON。所以密钥放在 {@code AndroidSecretStore}（Keystore 加密），
 * 这里只留一个 {@link #credentialRevision} 作为「密钥换过第几版」的指针 ——
 * 两者靠这个版本号对应起来，改密钥不需要重写整条配置。
 *
 * <h3>JSON 键是存盘格式</h3>
 * {@link #toJson()} 的键名与 {@link #fromJson} 读的键名必须严格对应，
 * 且不能随手改名：改了之后旧配置的字段会读成默认值，
 * 表现为「配置里的地址/模型莫名其妙没了」。
 */
public final class ApiProfile {

    /** 记录格式版本。将来要迁移时用它区分老数据。 */
    public static final int SCHEMA_VERSION = 1;

    private static final String DEFAULT_NAME = "API 配置";
    private static final String DEFAULT_PROTOCOL = "openai-responses";
    private static final int FIRST_REVISION = 1;

    private static final String KEY_SCHEMA_VERSION = "schema_version";
    private static final String KEY_ID = "id";
    private static final String KEY_NAME = "name";
    private static final String KEY_PROTOCOL = "protocol";
    private static final String KEY_BASE_URL = "base_url";
    /** 额外请求头的存盘键。键名一旦发布就不能改（改了旧配置读不回这个字段）。 */
    private static final String KEY_EXTRA_HEADERS = "extra_headers";
    private static final String KEY_DEFAULT_MODEL = "default_model";
    private static final String KEY_PROVIDER_KEY = "provider_key";
    private static final String KEY_PI_SUBSCRIPTION = "pi_subscription";
    private static final String KEY_COMPAT_JSON = "compat_json";
    private static final String KEY_MODELS_JSON = "models_json";
    private static final String KEY_REVISION = "revision";
    private static final String KEY_CREDENTIAL_REVISION = "credential_revision";

    public String id;
    /** 显示给用户的名字。空名字在界面上是一条无法分辨的配置，所以有默认值。 */
    public String name;
    public String protocol;
    public String baseUrl;
    /**
     * 额外请求头（JSON 对象文本，可为空）。
     *
     * <p>放在**明文设置**里而不是密钥槽：它通常只是几个头名，而且用户要能看见自己填了什么；
     * 真需要保密的令牌应该填进密钥框（那个走 Keystore 加密）。
     */
    public String extraHeaders;
    /** 新建会话时预填的模型名；用户可以为单次会话改掉它。 */
    public String defaultModel;
    /** Pi models.json 中的供应商 key（可为空，由同步层按名称派生）。 */
    public String providerKey;
    public String piSubscription = "";
    /** 供应商级 compat JSON 对象文本（可为空）。 */
    public String compatJson;
    /** 该供应商下配置的多模型 JSON 数组文本（可为空，兼容旧单模型记录）。 */
    public String modelsJson;
    /** 配置本身的版本号，每次修改 +1。 */
    public int revision;
    /** 密钥的版本号，指向 AndroidSecretStore 里的那个槽位。 */
    public int credentialRevision;

    public ApiProfile() {
        id = UUID.randomUUID().toString();
        name = DEFAULT_NAME;
        protocol = DEFAULT_PROTOCOL;
        baseUrl = "";
        // 必须给非 null 初值：JSONObject.put(key, null) 会**删掉**这个键，
        // 于是新建的配置序列化出来就没有 extra_headers，来回读一遍变成 null，
        // 而 null 传到请求头解析那边又会被当成"没配" —— 一路都不报错，只是很绕。
        extraHeaders = "";
        defaultModel = "";
        providerKey = "";
        compatJson = "";
        modelsJson = "";
        revision = FIRST_REVISION;
        credentialRevision = FIRST_REVISION;
    }

    public ApiProfile copy() {
        ApiProfile copy = new ApiProfile();
        copy.id = id;
        copy.name = name;
        copy.protocol = protocol;
        copy.baseUrl = baseUrl;
        copy.extraHeaders = extraHeaders;
        copy.defaultModel = defaultModel;
        copy.providerKey = providerKey;
        copy.piSubscription = piSubscription;
        copy.compatJson = compatJson;
        copy.modelsJson = modelsJson;
        copy.revision = revision;
        copy.credentialRevision = credentialRevision;
        return copy;
    }

    public JSONObject toJson() {
        try {
            return new JSONObject()
                .put(KEY_SCHEMA_VERSION, SCHEMA_VERSION)
                .put(KEY_ID, id)
                .put(KEY_NAME, name)
                .put(KEY_PROTOCOL, protocol)
                .put(KEY_BASE_URL, baseUrl)
                .put(KEY_EXTRA_HEADERS, extraHeaders)
                .put(KEY_DEFAULT_MODEL, defaultModel)
                .put(KEY_PROVIDER_KEY, providerKey == null ? "" : providerKey)
                .put(KEY_PI_SUBSCRIPTION, piSubscription)
                .put(KEY_COMPAT_JSON, compatJson == null ? "" : compatJson)
                .put(KEY_MODELS_JSON, modelsJson == null ? "" : modelsJson)
                .put(KEY_REVISION, revision)
                .put(KEY_CREDENTIAL_REVISION, credentialRevision);
        } catch (Exception impossible) {
            // 这里的键与值都是本类自己给的，不存在编码失败的可能；
            // 真出现了说明 JSONObject 的实现变了，报出来比吞掉好。
            throw new IllegalStateException("Unable to encode API profile", impossible);
        }
    }

    /**
     * 从设置里读回来。
     *
     * <p>缺字段一律落回默认值（而不是抛错）：老版本写下的配置里可能没有后来才加的键，
     * 读不回来等于把用户的配置丢了。缺失、空白、以及不认识的字段都按同一套规则处理。
     */
    public static ApiProfile fromJson(JSONObject json) {
        ApiProfile profile = new ApiProfile();
        profile.id = trimmed(json.optString(KEY_ID, profile.id));
        profile.name = trimmed(json.optString(KEY_NAME, profile.name));
        profile.protocol = trimmed(json.optString(KEY_PROTOCOL, profile.protocol));
        profile.baseUrl = trimmed(json.optString(KEY_BASE_URL, profile.baseUrl));
        profile.extraHeaders = trimmed(json.optString(KEY_EXTRA_HEADERS, profile.extraHeaders));
        profile.defaultModel = trimmed(json.optString(KEY_DEFAULT_MODEL, profile.defaultModel));
        profile.providerKey = trimmed(json.optString(KEY_PROVIDER_KEY, profile.providerKey));
        profile.piSubscription = trimmed(json.optString(KEY_PI_SUBSCRIPTION));
        profile.compatJson = trimmed(json.optString(KEY_COMPAT_JSON, profile.compatJson));
        profile.modelsJson = trimmed(json.optString(KEY_MODELS_JSON, profile.modelsJson));
        profile.revision = Math.max(FIRST_REVISION, json.optInt(KEY_REVISION, profile.revision));
        profile.credentialRevision = Math.max(FIRST_REVISION,
            json.optInt(KEY_CREDENTIAL_REVISION, profile.credentialRevision));
        // 空白的 id/名字/协议会被上面归一化成空串，这里补回可用的值。
        if (profile.id.isEmpty()) profile.id = UUID.randomUUID().toString();
        if (profile.name.isEmpty()) profile.name = DEFAULT_NAME;
        if (profile.protocol.isEmpty()) profile.protocol = DEFAULT_PROTOCOL;
        return profile;
    }

    /** 去掉首尾空白；null 归到空串。 */
    private static String trimmed(String value) {
        return value == null ? "" : value.trim();
    }
}
