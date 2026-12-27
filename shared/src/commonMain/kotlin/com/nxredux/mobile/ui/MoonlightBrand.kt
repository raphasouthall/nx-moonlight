package com.nxredux.mobile.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.nxredux.mobile.shared.res.Res
import com.nxredux.mobile.shared.res.menu_icon_moonlight
import com.nxredux.mobile.ui.theme.LocalSystemFont
import com.nxredux.mobile.ui.theme.NxColors
import com.nxredux.mobile.ui.theme.NxTheme

/**
 * The app's name, mark and font, in one place:
 * - [LOGO]: a plain crescent on the idle top screen and the empty PC list. The same shape is in the launcher icon
 *   (`moonlightApp/src/main/res/drawable/ic_launcher_*.xml`) and on the skins' MENU button (`runner/MenuMark.kt`);
 * - the name is `moonlightApp/src/main/res/values/strings.xml`; it reaches the pages from there ([MoonlightState.appName]);
 * - the font is the phone's own ([MoonlightFont], [MoonlightTheme]).
 */
internal object MoonlightBrand {
    val LOGO get() = Res.drawable.menu_icon_moonlight
}

/** [content] and the skins drawn in it in the phone's own font. */
@Composable
fun MoonlightFont(content: @Composable () -> Unit) = CompositionLocalProvider(LocalSystemFont provides true, content = content)

/** The app's [colors] and font. */
@Composable
fun MoonlightTheme(colors: NxColors, content: @Composable () -> Unit) = MoonlightFont { NxTheme(colors, content) }
