package io.github.nullangst.corkcam

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.nullangst.corkcam.core.storage.FolderGrants
import io.github.nullangst.corkcam.core.storage.StorageFolder
import io.github.nullangst.corkcam.jobs.DevelopQueue
import io.github.nullangst.corkcam.jobs.FolderScanJob
import io.github.nullangst.corkcam.ui.CameraScreen
import io.github.nullangst.corkcam.ui.CorkCamTheme
import io.github.nullangst.corkcam.ui.CrashReportDialog
import io.github.nullangst.corkcam.ui.EditScreen
import io.github.nullangst.corkcam.ui.GalleryScreen
import io.github.nullangst.corkcam.ui.SettingsScreen
import io.github.nullangst.corkcam.ui.ViewerScreen
import io.github.nullangst.corkcam.ui.resolveTheme
import kotlinx.coroutines.launch

/** The screens. Viewer and Edit carry the frame's name. */
sealed interface Screen {
    data object Camera : Screen
    data object Gallery : Screen
    data class Viewer(val frameName: String) : Screen
    data class Edit(val frameName: String) : Screen
    data object Settings : Screen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

@Composable
private fun App() {
    val app = CorkCamApp.instance
    val settings by app.settings.state.collectAsState()
    val scope = rememberCoroutineScope()
    var screen by remember { mutableStateOf<Screen>(Screen.Camera) }
    var hasCamera by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(app, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var storageOk by remember { mutableStateOf(FolderGrants.isGranted(app.contentResolver, settings.storageUri, true)) }

    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCamera = it }
    val storagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                FolderGrants.persist(app.contentResolver, uri, write = true)
                StorageFolder(app, uri).ensureLayout()
                app.settings.update { it.copy(storageUri = uri.toString()) }
                storageOk = true
                scope.launch { DevelopQueue.refresh() }
            }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        storageOk = FolderGrants.isGranted(app.contentResolver, app.settings.current.storageUri, true)
        scope.launch {
            FolderScanJob.run()
            DevelopQueue.refresh()
        }
    }
    LaunchedEffect(Unit) { if (!hasCamera) cameraPermission.launch(Manifest.permission.CAMERA) }

    BackHandler(enabled = screen != Screen.Camera) {
        screen = when (val s = screen) {
            is Screen.Edit -> Screen.Viewer(s.frameName)
            is Screen.Viewer -> Screen.Gallery
            else -> if (s == Screen.Camera) s else Screen.Camera
        }
    }

    val theme = resolveTheme(settings, cameraScreen = screen == Screen.Camera)
    CorkCamTheme(theme) {
        CrashReportDialog()
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when {
                !hasCamera -> Setup(
                    "CorkCam needs the camera to take pictures.",
                    "Allow camera",
                ) { cameraPermission.launch(Manifest.permission.CAMERA) }
                !storageOk -> Setup(
                    "Make a folder for CorkCam in Pictures, such as Pictures/CorkCam, and pick it. " +
                        "CorkCam keeps RAW files in RAW and exports in PNG-Export and JPG-Export inside it. " +
                        "Nothing goes to the camera roll.",
                    if (settings.storageUri.isBlank()) "Pick storage folder" else "Pick the storage folder again",
                ) { storagePicker.launch(null) }
                else -> when (val s = screen) {
                    Screen.Camera -> CameraScreen(
                        onGallery = { screen = Screen.Gallery },
                        onSettings = { screen = Screen.Settings },
                    )
                    Screen.Gallery -> GalleryScreen(
                        onBack = { screen = Screen.Camera },
                        onOpen = { screen = Screen.Viewer(it) },
                    )
                    is Screen.Viewer -> ViewerScreen(
                        startFrame = s.frameName,
                        onBack = { screen = Screen.Gallery },
                        onEdit = { screen = Screen.Edit(it) },
                    )
                    is Screen.Edit -> EditScreen(
                        frameName = s.frameName,
                        onBack = { screen = Screen.Viewer(s.frameName) },
                        onDeleted = { screen = Screen.Gallery },
                    )
                    Screen.Settings -> SettingsScreen(onBack = { screen = Screen.Camera })
                }
            }
        }
    }
}

@Composable
private fun Setup(text: String, button: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
        Button(onClick = onClick, modifier = Modifier.padding(top = 24.dp)) { Text(button) }
    }
}
