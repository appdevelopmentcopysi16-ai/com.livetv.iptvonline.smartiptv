package com.livetv.iptvonline.smartiptv.IPTV.ui.main

import android.view.View
import com.livetv.iptvonline.smartiptv.IPTV.domain.model.ChannelItem
import com.livetv.iptvonline.smartiptv.IPTV.ui.common.ChannelActionHandler
import com.livetv.iptvonline.smartiptv.IPTV.ui.player.PlayerSource
import com.livetv.iptvonline.smartiptv.IPTV.ui.search.SearchActivity

/** What the tab fragments need from the activity hosting them (LeftFragment or HomeScreen2). */
interface MainHost {
    val actions: ChannelActionHandler
    val messageAnchor: View
    val messageAbove: View
    fun openAddPlaylist(startOnFile: Boolean = false)
    fun openSearch(scope: SearchActivity.Scope)
    fun openPlayer(source: PlayerSource, channel: ChannelItem)
    fun goToTab(tab: Tab)
}

/** The four tabs hosted by [MainHost]. */
enum class Tab { PLAYLIST, CHANNEL, RECENT, FAVORITE }
