package app.planner.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import app.planner.data.Repo
import app.planner.ui.FeedBoard
import app.planner.ui.Fmt
import app.planner.ui.kit.Button
import app.planner.ui.kit.ButtonKind
import app.planner.ui.kit.LargeTitle
import app.planner.ui.theme.LocalGlass
import app.planner.ui.theme.PlannerTheme
import app.planner.ui.theme.c
import kotlinx.coroutines.delay
import java.time.LocalDateTime

/** Lets Compose run in a window that no Activity owns (the launcher page and the edge swipe panel). */
internal class PageOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry
    override val viewModelStore = ViewModelStore()
    init { saved.performRestore(null) }
}

/** The customised Planner page: today's date, the cards as arranged, and a way to rearrange them. */
@Composable
internal fun PlannerPage(notice: @Composable () -> Unit = {}, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val repo = Repo.get(ctx)
    val s by repo.state.collectAsState()
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = LocalDateTime.now() } }
    PlannerTheme(s.prefs.theme) {
        val g = LocalGlass.current
        Column(
            Modifier.fillMaxSize().background(g.bg.c).windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        ) {
            LargeTitle(Fmt.relative(now.toLocalDate(), now.toLocalDate()), Fmt.dayLong(now.toLocalDate()))
            notice()
            FeedBoard(s.feed, s, now) { onOpen(it) }
            Spacer(Modifier.height(16.dp))
            Button("Arrange this page", Modifier.fillMaxWidth(), ButtonKind.TINTED) { onOpen("feed") }
            Spacer(Modifier.height(32.dp))
        }
    }
}
