package io.github.stardust.myvodafone.ui.navigation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.launch

/** The four tabs, in the order the site's own app puts them. */
private enum class Tab(val title: String, val icon: ImageVector) {
    HOME("الرئيسية", Icons.Filled.Home),
    PLAN("الباقة", Icons.AutoMirrored.Filled.List),
    SERVICES("الخدمات", Icons.Filled.Widgets),
    MORE("المزيد", Icons.Filled.MoreHoriz)
}

/**
 * The dashboard: four pages a finger can swipe between, with the bar underneath following.
 *
 * <p>The pager is the swipe, so a page change and a tab tap are the same gesture as far as the state
 * is concerned, and in a right-to-left layout the pages run right to left without anything being
 * reversed by hand.
 */
@Composable
fun DashboardScaffold(
    home: @Composable (PaddingValues) -> Unit,
    plan: @Composable (PaddingValues) -> Unit,
    services: @Composable (PaddingValues) -> Unit,
    more: @Composable (PaddingValues) -> Unit,
    moreBadge: Boolean = false
) {
    val pagerState = rememberPagerState(pageCount = { Tab.entries.size })
    val scope = rememberCoroutineScope()
    Scaffold(
        // Edge to edge is on, so the scaffold hands the screens the room the system bars take.
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            NavigationBar {
                Tab.entries.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = pagerState.currentPage == index,
                        onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                        icon = {
                            // A new release is said once, as a dot on the tab that holds the update row:
                            // quiet enough to ignore, visible enough to find later.
                            if (tab == Tab.MORE && moreBadge) {
                                BadgedBox(badge = { Badge() }) {
                                    Icon(tab.icon, contentDescription = tab.title)
                                }
                            } else {
                                Icon(tab.icon, contentDescription = tab.title)
                            }
                        },
                        label = { Text(tab.title, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }
        }
    ) { padding ->
        // The screens take the scaffold's padding into their own list padding: applied to the pager it
        // left the last row of every list underneath the bottom bar, where it could not be scrolled to.
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            when (Tab.entries[page]) {
                Tab.HOME -> home(padding)
                Tab.PLAN -> plan(padding)
                Tab.SERVICES -> services(padding)
                Tab.MORE -> more(padding)
            }
        }
    }
}
