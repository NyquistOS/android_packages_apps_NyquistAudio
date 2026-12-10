/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.ui

import android.os.Bundle
import androidx.fragment.app.Fragment
import com.android.settingslib.collapsingtoolbar.CollapsingToolbarBaseActivity
import com.android.settingslib.collapsingtoolbar.R as ToolbarR

/** A screen of the app: the SettingsLib collapsing toolbar over one fragment. */
abstract class ScreenActivity : CollapsingToolbarBaseActivity() {
    protected abstract fun createFragment(): Fragment

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(ToolbarR.id.content_frame, createFragment())
                .commit()
        }
    }
}

/** The app's entry: in Settings > Sound, and the tile's long press. */
class MainActivity : ScreenActivity() {
    override fun createFragment(): Fragment = MainFragment()
}

class DacActivity : ScreenActivity() {
    override fun createFragment(): Fragment = DacFragment()
}

class PlaybackActivity : ScreenActivity() {
    override fun createFragment(): Fragment = PlaybackFragment()
}

class PresetsActivity : ScreenActivity() {
    override fun createFragment(): Fragment = PresetsFragment()
}

class MicActivity : ScreenActivity() {
    override fun createFragment(): Fragment = MicFragment()
}
