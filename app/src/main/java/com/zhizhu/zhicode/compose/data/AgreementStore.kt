package com.zhizhu.zhicode.compose.data

import android.content.Context
import android.content.SharedPreferences
import com.termux.shared.termux.TermuxConstants

/** 记录已同意的协议版本号，协议改版时递增 [CURRENT_VERSION] 即可重新征询。 */
internal object AgreementStore {

    /** 协议内容版本。 */
    const val CURRENT_VERSION = 1

    private const val KEY_ACCEPTED_VERSION = "agreement_accepted_version"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences("${TermuxConstants.BRAND_SLUG}_agreement", Context.MODE_PRIVATE)

    /** 是否已经同意当前版本的协议。 */
    fun accepted(context: Context, version: Int = CURRENT_VERSION): Boolean =
        prefs(context).getInt(KEY_ACCEPTED_VERSION, 0) >= version

    fun accept(context: Context, version: Int = CURRENT_VERSION) {
        prefs(context).edit().putInt(KEY_ACCEPTED_VERSION, version).apply()
    }

    fun reset(context: Context) {
        prefs(context).edit().remove(KEY_ACCEPTED_VERSION).apply()
    }
}
