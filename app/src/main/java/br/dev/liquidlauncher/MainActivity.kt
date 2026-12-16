@file:OptIn(ExperimentalFoundationApi::class)

package br.dev.liquidlauncher

import android.app.role.RoleManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var apps by mutableStateOf(emptyList<AppInfo>())
    private var resumes by mutableIntStateOf(0)
    private var searching by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        setContent {
            // recarrega ao voltar, para refletir apps instalados/removidos
            LaunchedEffect(resumes) { apps = withContext(Dispatchers.IO) { loadApps(applicationContext) } }
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val w = constraints.maxWidth
                val h = constraints.maxHeight
                val wallpaper = remember(w, h) { createWallpaper(w, h) }
                CompositionLocalProvider(LocalWallpaper provides wallpaper) {
                    Box(Modifier.fillMaxSize()) {
                        Image(wallpaper.sharp.asImageBitmap(), null, Modifier.fillMaxSize())
                        BackHandler { searching = false }
                        if (searching) Search(apps) { searching = false }
                        else Home(apps, onSearch = { searching = true }, onSetDefault = ::askDefault)
                    }
                }
            }
        }
    }

    override fun onResume() { super.onResume(); resumes++ }

    // botão Home pressionado com o launcher já aberto
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); searching = false }

    private fun askDefault() {
        val roles = getSystemService(RoleManager::class.java)
        if (!roles.isRoleHeld(RoleManager.ROLE_HOME))
            startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), 1)
    }
}

@Composable
fun Home(apps: List<AppInfo>, onSearch: () -> Unit, onSetDefault: () -> Unit) {
    val context = LocalContext.current
    val dock = remember(apps) { dockApps(context, apps) }
    val pages = remember(apps, dock) { apps.filter { it !in dock }.chunked(20) }
    val pager = rememberPagerState { pages.size }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Clock(onSetDefault)
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            LazyVerticalGrid(
                GridCells.Fixed(4), Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(14.dp), userScrollEnabled = false
            ) { items(pages[page]) { AppIcon(it) } }
        }
        Glass(Modifier.clickable(onClick = onSearch), corner = 20.dp) {
            Text("Buscar", color = Color.White, fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp))
        }
        Spacer(Modifier.height(12.dp))
        Glass(Modifier.fillMaxWidth(), corner = 36.dp) {
            Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), Arrangement.SpaceEvenly) {
                dock.forEach { AppIcon(it, showLabel = false) }
            }
        }
    }
}

@Composable
fun Clock(onLongPress: () -> Unit) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { now = LocalDateTime.now(); delay(1000) } }
    val date = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", Locale("pt", "BR"))

    Glass(Modifier.fillMaxWidth().padding(bottom = 18.dp)
        .combinedClickable(onClick = {}, onLongClick = onLongPress)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(now.format(date), color = Color.White, fontSize = 15.sp)
            Text(now.format(DateTimeFormatter.ofPattern("HH:mm")), color = Color.White, fontSize = 56.sp)
        }
    }
}

@Composable
fun AppIcon(app: AppInfo, showLabel: Boolean = true) {
    val context = LocalContext.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            app.icon, app.label,
            Modifier.size(62.dp)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                .combinedClickable(onClick = { context.open(app) }, onLongClick = { context.details(app) })
        )
        if (showLabel) Text(
            app.label, color = Color.White, fontSize = 12.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp)
        )
    }
}

@Composable
fun Search(apps: List<AppInfo>, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glass(Modifier.weight(1f), corner = 24.dp) {
                BasicTextField(
                    query, { query = it }, singleLine = true,
                    textStyle = TextStyle(Color.White, 18.sp), cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    decorationBox = { field ->
                        if (query.isEmpty()) Text("Buscar apps", color = Color.White.copy(alpha = 0.7f), fontSize = 18.sp)
                        field()
                    }
                )
            }
            Text("Fechar", color = Color.White,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onClose).padding(12.dp))
        }
        LazyVerticalGrid(
            GridCells.Fixed(4), Modifier.padding(top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) { items(apps.filter { it.label.contains(query, ignoreCase = true) }) { AppIcon(it) } }
    }
}
