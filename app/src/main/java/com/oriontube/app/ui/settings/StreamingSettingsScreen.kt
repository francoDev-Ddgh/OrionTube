package com.oriontube.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.oriontube.app.player.StreamingPreferences

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamingSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { StreamingPreferences(context) }
    var normal by remember { mutableIntStateOf(settings.normal) }
    var pip by remember { mutableIntStateOf(settings.pip) }
    var dialog by remember { mutableStateOf<Boolean?>(null) }
    Scaffold(topBar = { TopAppBar(title = { Text("Preferencias de streaming") }, navigationIcon = {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás") }
    }) }) { padding ->
        Column(Modifier.padding(padding)) {
            ListItem(headlineContent = { Text("Calidad en la aplicación") }, supportingContent = { Text("Hasta ${normal}p") },
                modifier = Modifier.clickable { dialog = false })
            ListItem(headlineContent = { Text("Calidad en Picture-in-Picture") }, supportingContent = { Text("Hasta ${pip}p") },
                modifier = Modifier.clickable { dialog = true })
            Text("Se elige la calidad más alta disponible que no supere el límite. Si no hay una compatible, continúa solo el audio. El idioma y la calidad del audio no cambian.", modifier = Modifier.padding(16.dp))
        }
    }
    val selected = dialog
    if (selected != null) AlertDialog(onDismissRequest = { dialog = null },
        title = { Text(if (selected) "Calidad en PiP" else "Calidad en la aplicación") },
        text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            StreamingPreferences.qualities.forEach { height ->
                ListItem(headlineContent = { Text("${height}p") },
                    leadingContent = { RadioButton(selected = height == (if (selected) pip else normal), onClick = null) },
                    modifier = Modifier.clickable {
                        settings.save(selected, height)
                        if (selected) pip = height else normal = height
                        dialog = null
                    })
            }
        } }, confirmButton = { TextButton(onClick = { dialog = null }) { Text("Cancelar") } })
}
