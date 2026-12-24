package com.maxrave.simpmusic.ui.screen.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.maxrave.domain.data.model.home.RecapPage
import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.domain.repository.HomeRepository
import com.maxrave.domain.utils.Resource
import com.maxrave.simpmusic.expect.openUrl
import com.maxrave.simpmusic.ui.component.ytm.Ytm
import com.maxrave.simpmusic.ui.component.ytm.YtmOutlinedPill
import com.maxrave.simpmusic.ui.component.ytm.YtmShelf
import com.maxrave.simpmusic.ui.component.ytm.YtmTopBar
import com.maxrave.simpmusic.ui.navigation.destination.login.LoginDestination
import com.maxrave.simpmusic.ui.theme.typo
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import simpmusic.composeapp.generated.resources.Res
import simpmusic.composeapp.generated.resources.retry
import simpmusic.composeapp.generated.resources.song
import simpmusic.composeapp.generated.resources.view_count
import simpmusic.composeapp.generated.resources.ytm_page_failed
import simpmusic.composeapp.generated.resources.ytm_recap
import simpmusic.composeapp.generated.resources.ytm_recap_elsewhere
import simpmusic.composeapp.generated.resources.ytm_recap_open
import simpmusic.composeapp.generated.resources.ytm_recap_sign_in
import simpmusic.composeapp.generated.resources.ytm_sign_in

private const val RECAP_URL = "https://music.youtube.com/recap"

@Composable
fun RecapScreen(
    navController: NavController,
    innerPadding: PaddingValues,
    homeRepository: HomeRepository = koinInject(),
    dataStoreManager: DataStoreManager = koinInject(),
) {
    val cookie by dataStoreManager.cookie.collectAsStateWithLifecycle(null)
    var attempt by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<Resource<RecapPage>?>(null) }
    val views = stringResource(Res.string.view_count)
    val song = stringResource(Res.string.song)
    LaunchedEffect(cookie, attempt) {
        if (cookie.isNullOrEmpty()) return@LaunchedEffect
        result = null
        homeRepository.getRecap(views, song).collect { result = it }
    }
    val page = result?.data
    Column(Modifier.fillMaxSize().background(Ytm.Background)) {
        YtmTopBar(
            navController = navController,
            title = page?.title ?: stringResource(Res.string.ytm_recap),
            onBack = { navController.navigateUp() },
            background = Ytm.Background,
            showActions = false,
        )
        when {
            cookie == null -> Unit
            cookie.isNullOrEmpty() ->
                RecapNotice(stringResource(Res.string.ytm_recap_sign_in), stringResource(Res.string.ytm_sign_in)) {
                    navController.navigate(LoginDestination) { launchSingleTop = true }
                }
            result == null ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White) }
            result is Resource.Error ->
                RecapNotice(stringResource(Res.string.ytm_page_failed), stringResource(Res.string.retry)) { attempt++ }
            page == null || page.shelves.isEmpty() ->
                RecapNotice(stringResource(Res.string.ytm_recap_elsewhere), stringResource(Res.string.ytm_recap_open)) { openUrl(RECAP_URL) }
            else ->
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding() + 16.dp)) {
                    itemsIndexed(page.shelves, key = { index, shelf -> "$index|${shelf.title}" }) { _, shelf ->
                        YtmShelf(item = shelf, navController = navController)
                    }
                    item(key = "open") {
                        Box(Modifier.padding(16.dp)) {
                            YtmOutlinedPill(stringResource(Res.string.ytm_recap_open)) { openUrl(RECAP_URL) }
                        }
                    }
                }
        }
    }
}

@Composable
private fun RecapNotice(
    message: String,
    action: String,
    onAction: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(message, style = typo().bodyLarge, color = Ytm.TextSecondary, textAlign = TextAlign.Center)
        YtmOutlinedPill(action, onClick = onAction)
    }
}
