package com.rovian.capture.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import com.rovian.capture.account.Backup
import com.rovian.capture.account.CaptureCloud
import com.rovian.capture.data.Album
import com.rovian.capture.data.MediaLibrary
import com.rovian.capture.data.Photo
import com.rovian.capture.data.YearWrap
import com.rovian.capture.design.FloatingTabs
import com.rovian.capture.design.Rovian
import com.rovian.capture.wrap.WrapIntro
import com.rovian.capture.wrap.WrapShare
import com.rovian.capture.wrap.WrapStory
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

sealed interface Screen {
    data object Home : Screen
    data class AlbumOf(val album: Album) : Screen
    data class View(val photo: Photo) : Screen
    data class Edit(val photo: Photo) : Screen
    data object WrapStart : Screen
    data object Wrap : Screen
    data object Cloud : Screen
}

/** Everything the app shows, fed by the library. */
@Composable
fun CaptureApp(photos: List<Photo>?, granted: Boolean, partial: Boolean, clock: Float, onAllow: () -> Unit, onCamera: () -> Unit,
               authMessage: String? = null, openCloud: Int = 0) {
    val ctx = LocalContext.current
    val cloud = remember { CaptureCloud.get(ctx) }
    val user by cloud.id.user.collectAsState()
    val valeFiles by cloud.files.collectAsState()
    val me by cloud.me.collectAsState()
    val backup by cloud.backup.collectAsState()
    val problem by cloud.problem.collectAsState()
    val auto by cloud.auto.collectAsState()
    val mobileData by cloud.mobileData.collectAsState()
    var signInProblem by remember { mutableStateOf<String?>(null)}
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
    var tab by remember { mutableStateOf(0) }
    var filter by remember { mutableStateOf(AlbumFilter.ALL) }
    val prefs = remember { ctx.getSharedPreferences("capture", android.content.Context.MODE_PRIVATE) }
    var pinned by remember { mutableStateOf(prefs.getStringSet("pinned", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()) }
    var toast by remember { mutableStateOf<String?>(null) }
    val year = remember { LocalDate.now().year }
    var wrap by remember { mutableStateOf<YearWrap?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(toast) { if (toast != null) { delay(2600); toast = null } }

    if (!granted || photos == null) {
        if (!granted) Onboarding(partial, clock, onAllow) else Box(Modifier.fillMaxSize())
        return
    }
    LaunchedEffect(user?.sub) { cloud.refresh() }
    val elsewhere = remember(photos, valeFiles) { cloud.elsewhere(photos, valeFiles) }
    val backedUp = remember(photos, valeFiles) { cloud.countBackedUp(photos, valeFiles) }
    val albums = remember(photos, elsewhere) {
        MediaLibrary.albums(photos) + listOfNotNull(elsewhere.takeIf { it.isNotEmpty() }?.let { Album(CaptureCloud.VALE_BUCKET, "In Vale", it) })
    }
    val badge = when {
        user == null -> CloudBadge.OFF
        backup is Backup.Working -> CloudBadge.WORKING
        valeFiles != null && backedUp >= photos.size -> CloudBadge.DONE
        else -> CloudBadge.WAITING
    }
    fun push(s: Screen) { stack.add(s) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    BackHandler(stack.size > 1) { pop() }
    LaunchedEffect(openCloud) { if (openCloud > 0 && stack.last() != Screen.Cloud) push(Screen.Cloud) }

    LaunchedEffect(stack.lastOrNull()) {
        if ((stack.last() is Screen.WrapStart || stack.last() is Screen.Wrap) && wrap == null) wrap = YearWrap.build(ctx, photos, year)
    }

    AnimatedContent(
        targetState = stack.last(),
        transitionSpec = {
            (fadeIn(spring(stiffness = 500f)) + scaleIn(spring(dampingRatio = 0.86f, stiffness = 420f), initialScale = 0.94f)) togetherWith
                (fadeOut(spring(stiffness = 700f)) + scaleOut(spring(stiffness = 500f), targetScale = 1.02f))
        },
        label = "screens",
    ) { s ->
        when (s) {
            Screen.Home -> Box(Modifier.fillMaxSize()) {
                when (tab) {
                    0 -> AlbumsScreen(albums, photos.take(3), pinned, filter, year,
                        onFilter = { filter = it },
                        onPin = { a -> pinned = if (a.id in pinned) pinned - a.id else pinned + a.id; prefs.edit().putStringSet("pinned", pinned.map { "$it" }.toSet()).apply() },
                        onOpen = { push(Screen.AlbumOf(it)) }, onWrap = { push(Screen.WrapStart) }, onCamera = onCamera, onSearch = { tab = 2 },
                        cloud = badge, onCloud = { push(Screen.Cloud) })
                    2 -> SearchScreen(photos) { push(Screen.View(it)) }
                    3 -> FavouritesScreen(photos) { push(Screen.View(it)) }
                }
                FloatingTabs(
                    listOf(Icons.Rounded.PhotoLibrary to "Albums", Icons.Rounded.AutoAwesome to "Frozen in Time", Icons.Rounded.Search to "Search", Icons.Rounded.FavoriteBorder to "Favourites"),
                    selected = tab, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp).width(300.dp),
                ) { i -> if (i == 1) push(Screen.WrapStart) else tab = i }
            }
            is Screen.AlbumOf -> AlbumScreen(s.album, onBack = { pop() }, onOpen = { push(Screen.View(it)) },
                onShare = { if (CaptureCloud.fileIdOf(it) != null) toast = "Save it to this phone first, then share it" else share(ctx, it) })
            is Screen.View -> Viewer(s.photo, onBack = { pop() }, onEdit = { push(Screen.Edit(s.photo)) }, onSave = {
                CaptureCloud.fileIdOf(s.photo)?.let { id ->
                    toast = "Saving to this phone…"
                    scope.launch { toast = if (cloud.saveToPhone(id)) "Saved to Pictures › Capture" else "Couldn't save it. Check your connection." }
                }
            })
            Screen.Cloud -> CloudScreen(
                CloudView(user, me, photos.size, backedUp, elsewhere.size, backup, valeFiles != null, signInProblem ?: authMessage ?: problem, auto, mobileData),
                onBack = { pop() },
                onSignIn = { scope.launch { signInProblem = cloud.signIn(ctx) } },
                onSignOut = { cloud.signOut() },
                onBackUp = { cloud.backUp(photos) },
                onStop = { cloud.stop() },
                onOpenElsewhere = { albums.firstOrNull { it.id == CaptureCloud.VALE_BUCKET }?.let { push(Screen.AlbumOf(it)) } },
                onAuto = { cloud.setAuto(it) }, onMobileData = { cloud.setMobileData(it) },
            )
            is Screen.Edit -> EditorScreen(s.photo, onBack = { pop() }, onSaved = { toast = it; pop() })
            Screen.WrapStart -> WrapIntro(year, wrap?.highlights?.ifEmpty { null } ?: photos.filter { !it.video }.take(8), wrap, onClose = { pop() },
                onCreate = { stack.removeAt(stack.lastIndex); push(Screen.Wrap) }, clock = clock)
            Screen.Wrap -> wrap?.let { w ->
                WrapStory(w, onClose = { pop() }, onShare = {
                    scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        val cover = w.highlights.firstOrNull()?.let { runCatching { com.rovian.capture.data.LibraryPictures(ctx).decode(it.uri, 900) }.getOrNull() }
                        runCatching { WrapShare.share(ctx, w, cover) }
                    }
                })
            } ?: Box(Modifier.fillMaxSize())
        }
    }
    toast?.let {
        Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 110.dp), contentAlignment = Alignment.BottomCenter) {
            com.rovian.capture.design.Tag(it, light = true)
        }
    }
}
