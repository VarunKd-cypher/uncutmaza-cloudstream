package com.uncutmazayou

import android.content.Context
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin

@CloudstreamPlugin
class UncutMazaYouProvider : Plugin() {
    override fun load(context: Context) {
        registerMainAPI(UncutMazaYou())
    }
}
