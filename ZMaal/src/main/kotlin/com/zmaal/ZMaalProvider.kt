package com.zmaal

import android.content.Context
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin

@CloudstreamPlugin
class ZMaalProvider : Plugin() {
    override fun load(context: Context) {
        registerMainAPI(ZMaal())
    }
}
