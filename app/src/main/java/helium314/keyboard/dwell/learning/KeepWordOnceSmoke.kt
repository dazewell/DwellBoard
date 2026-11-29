// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.learning

import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.utils.Log

/** Temporary reachability markers; never include editor text or suggestions. */
object KeepWordOnceSmoke {
    private var reportedPick = false

    @JvmStatic fun begin() {
        reportedPick = false
        Log.i("KeepWordOnce", "DWELL_SMOKE_keep-word-once BEGIN build=${BuildConfig.VERSION_NAME} package=${BuildConfig.APPLICATION_ID} scenario=typed-word-right-swipe")
    }

    @JvmStatic fun ordinaryPick() {
        if (reportedPick) return
        reportedPick = true
        Log.i("KeepWordOnce", "DWELL_SMOKE_keep-word-once COMPETING ordinary-pick")
    }

    @JvmStatic fun kept() {
        Log.i("KeepWordOnce", "DWELL_SMOKE_keep-word-once PATH keep-once")
        Log.i("KeepWordOnce", "DWELL_SMOKE_keep-word-once END")
    }
}
