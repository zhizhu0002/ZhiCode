package com.zhizhu.zhicode.compose.data

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.zhizhu.zhicode.compose.model.SearchFieldName
import com.zhizhu.zhicode.compose.model.SearchServiceType
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchServiceMigrationTest {
    private val url = "https://search.example.test"
    private val values = mutableMapOf<String, Any>(
        "web_search_provider" to "searxng",
        "web_search_searxng_url" to url,
    )
    private val context = object : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
            proxy { method, args ->
                when (method) {
                    "getString", "getBoolean" -> values[args[0]] ?: args[1]
                    "contains" -> values.containsKey(args[0])
                    "edit" -> editor()
                    else -> error(method)
                }
            }
    }

    private fun editor(): SharedPreferences.Editor {
        val pending = mutableMapOf<String, Any>()
        lateinit var editor: SharedPreferences.Editor
        editor = proxy { method, args ->
            when (method) {
                "putString", "putBoolean" -> {
                    pending[args[0] as String] = requireNotNull(args[1])
                    editor
                }
                "apply", "commit" -> {
                    values.putAll(pending)
                    true
                }
                else -> error(method)
            }
        }
        return editor
    }

    private inline fun <reified T> proxy(crossinline call: (String, Array<out Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
            call(method.name, args ?: emptyArray())
        } as T

    @Test fun firstEngineReadUsesLegacyEndpoint() {
        val active = SearchServiceStore.active(context)
        assertEquals(SearchServiceType.SEARXNG, active?.type)
        assertEquals(url, active?.config?.get(SearchFieldName.BASE_URL))
        assertEquals(active, SearchServiceStore.active(context))
    }

    @Test fun restoresLegacyEndpointAfterOldVersionSeededAndMarkedDone() {
        values["search_services_v1"] = """[{"id":"search-duckduckgo","name":"DuckDuckGo","type":"DUCKDUCKGO"},{"id":"search-bing","name":"Bing RSS","type":"BING","enabled":false}]"""
        values["active_search_service_id"] = "search-duckduckgo"
        values["search_service_seed_v1"] = true
        values["search_service_migration_v1"] = true
        assertEquals(url, SearchServiceStore.active(context)?.config?.get(SearchFieldName.BASE_URL))
        assertEquals(1, SearchServiceStore.read(context).services.count { it.type == SearchServiceType.SEARXNG })
    }

    @Test fun keepsUsersServiceSelection() {
        values["search_services_v1"] = """[{"id":"mine","name":"My search","type":"BING"}]"""
        values["active_search_service_id"] = "mine"
        assertEquals("mine", SearchServiceStore.active(context)?.id)
    }

    @Test fun keepsExplicitlyEmptyListOnUpgrade() {
        values["search_services_v1"] = "[]"
        assertNull(SearchServiceStore.active(context))
    }

    @Test fun deletingRecoveredServiceDoesNotMigrateItAgain() {
        val migrated = requireNotNull(SearchServiceStore.active(context))
        SearchServiceStore.delete(context, migrated.id).getOrThrow()
        assertEquals(0, SearchServiceStore.read(context).services.count { it.id == migrated.id })
    }

    @Test fun legacyBingUsesEnabledPreset() {
        values["web_search_provider"] = "bing"
        assertEquals("search-bing", SearchServiceStore.active(context)?.id)
        assertEquals(1, SearchServiceStore.read(context).services.count { it.type == SearchServiceType.BING })
    }

    @Test fun cleanInstallGetsFreePresets() {
        values.clear()
        val state = SearchServiceStore.read(context)
        assertEquals(listOf(SearchServiceType.DUCKDUCKGO, SearchServiceType.BING), state.services.map { it.type })
        assertEquals("search-duckduckgo", state.activeId)
    }
}
