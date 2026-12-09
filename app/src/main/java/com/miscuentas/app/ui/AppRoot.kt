package com.miscuentas.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.miscuentas.app.app
import com.miscuentas.app.domain.title
import com.miscuentas.app.notify.DueCheckWorker
import com.miscuentas.app.notify.Notifications
import java.time.YearMonth

private enum class Tab(val label: String) { MONTH("Mes"), FIXED("Fijas"), HISTORY("Gastos"), SETTINGS("Ajustes") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(vm: MainViewModel = viewModel()) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    val month by vm.month.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }
    var showAddFixed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.messages.collect { msg ->
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = msg.text,
                actionLabel = if (msg.undo != null) "Deshacer" else null,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) msg.undo?.invoke()
        }
    }
    LifecycleResumeEffect(Unit) {
        vm.refreshToday()
        onPauseOrDispose { }
    }

    // Pedir POST_NOTIFICATIONS (Android 13+) la primera vez que se abre la app.
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) DueCheckWorker.schedule(context)
    }
    LaunchedEffect(Unit) {
        val settings = context.app.settings
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !Notifications.hasPermission(context) && !settings.notificationPermissionAsked
        ) {
            settings.notificationPermissionAsked = true
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val current = Tab.entries[tab]
    Scaffold(
        topBar = {
            when (current) {
                Tab.MONTH -> CenterAlignedTopAppBar(
                    title = { Text(month.title()) },
                    navigationIcon = {
                        IconButton(onClick = vm::previousMonth) {
                            Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "Mes anterior")
                        }
                    },
                    actions = {
                        if (month != YearMonth.now()) TextButton(onClick = vm::goToCurrentMonth) { Text("Hoy") }
                        IconButton(onClick = vm::nextMonth) {
                            Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "Mes siguiente")
                        }
                    },
                )
                Tab.FIXED -> TopAppBar(title = { Text("Cuentas fijas") })
                Tab.HISTORY -> TopAppBar(title = { Text("Gastos por mes") })
                Tab.SETTINGS -> TopAppBar(title = { Text("Ajustes") })
            }
        },
        floatingActionButton = {
            when (current) {
                Tab.MONTH -> ExtendedFloatingActionButton(
                    onClick = { showAdd = true },
                    icon = { Icon(Icons.Filled.Add, null) },
                    text = { Text("Agregar") },
                )
                Tab.FIXED -> ExtendedFloatingActionButton(
                    onClick = { showAddFixed = true },
                    icon = { Icon(Icons.Filled.Add, null) },
                    text = { Text("Nueva fija") },
                )
                Tab.HISTORY, Tab.SETTINGS -> {}
            }
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = {
                            Icon(
                                when (t) {
                                    Tab.MONTH -> Icons.Filled.DateRange
                                    Tab.FIXED -> Icons.Filled.Refresh
                                    Tab.HISTORY -> BarChartIcon
                                    Tab.SETTINGS -> Icons.Filled.Settings
                                },
                                contentDescription = null,
                            )
                        },
                        label = { Text(t.label) },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (current) {
            Tab.MONTH -> MonthScreen(vm, modifier)
            Tab.FIXED -> AccountsScreen(vm, modifier)
            Tab.HISTORY -> HistoryScreen(vm, onOpenMonth = { vm.goToMonth(it); tab = Tab.MONTH.ordinal }, modifier = modifier)
            Tab.SETTINGS -> SettingsScreen(vm, modifier, onRequestPermission = {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            })
        }
    }

    if (showAdd) {
        AddBillDialog(
            month = month,
            onDismiss = { showAdd = false },
            onAddOneOff = { name, amount, day -> vm.addOneOff(name, amount, day) },
            onAddRecurring = { name, day, amount, includeCurrent -> vm.addRecurring(name, day, amount, includeCurrent) },
        )
    }
    if (showAddFixed) {
        AccountDialog(
            account = null,
            onDismiss = { showAddFixed = false },
            onSave = { name, day, amount, _, includeCurrent -> vm.addRecurring(name, day, amount, includeCurrent) },
            onDelete = {},
        )
    }
}
