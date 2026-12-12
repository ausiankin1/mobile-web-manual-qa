package com.example.qatracker

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Notifier.createChannel(this)
        setContent {
            MaterialTheme {
                TrackerApp()
            }
        }
    }
}

@Composable
fun TrackerApp(vm: MainViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        vm.refresh()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Expenses") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Tasks") })
            }

            state.error?.let { message ->
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFFFDE8E8)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(message, color = Color(0xFF8A1C1C), modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.refresh() }) { Text("Retry") }
                    TextButton(onClick = { vm.clearError() }) { Text("Dismiss") }
                }
            }

            if (tab == 0) ExpensesTab(state, vm) else TasksTab(state, vm)
        }

        if (state.isLoading) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0x66000000))
                    .pointerInput(Unit) { detectTapGestures { } },
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
    }
}

@Composable
fun ExpensesTab(state: UiState, vm: MainViewModel) {
    val context = LocalContext.current
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            AddExpenseForm { request, jpeg ->
                vm.addExpense(request, jpeg) { saved -> Notifier.expenseSaved(context, saved) }
            }
        }
        item {
            Text("Total: ${"%.2f".format(state.total)}", style = MaterialTheme.typography.titleMedium)
        }
        items(state.expenses, key = { it.id }) { expense ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(expense.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${expense.category} · ${expense.spentOn}" +
                                if (expense.latitude != null) " · tagged" else "",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text("%.2f".format(expense.amount), style = MaterialTheme.typography.titleSmall)
                    TextButton(onClick = { vm.deleteExpense(expense.id) }) { Text("Delete") }
                }
            }
        }
    }
}

@Composable
fun AddExpenseForm(onSubmit: (ExpenseRequest, ByteArray?) -> Unit) {
    val context = LocalContext.current

    var title by rememberSaveable { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("food") }
    var location by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var photo by remember { mutableStateOf<Bitmap?>(null) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) photo = bitmap
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) camera.launch(null)
        else Toast.makeText(context, "Camera permission is needed to attach a receipt", Toast.LENGTH_SHORT).show()
    }
    val locationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        location = readLocation(context)
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Add expense", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it },
                label = { Text("Amount") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("food", "transport", "shopping", "other").forEach { name ->
                    FilterChip(
                        selected = category == name,
                        onClick = { category = name },
                        label = { Text(name) },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
                    if (granted) camera.launch(null) else cameraPermission.launch(Manifest.permission.CAMERA)
                }) { Text(if (photo == null) "Add receipt" else "Retake") }

                OutlinedButton(onClick = {
                    val granted = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        location = readLocation(context)
                    } else {
                        locationPermission.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            )
                        )
                    }
                }) { Text(if (location == null) "Tag location" else "Re-tag") }
            }
            photo?.let {
                Image(it.asImageBitmap(), contentDescription = "Receipt preview", modifier = Modifier.size(96.dp))
            }
            location?.let {
                Text("Location: %.4f, %.4f".format(it.first, it.second), style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = {
                    val parsed = amount.toDoubleOrNull()
                    if (title.isBlank() || parsed == null) {
                        Toast.makeText(context, "Enter a title and a valid amount", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    onSubmit(
                        ExpenseRequest(title.trim(), parsed, category, location?.first, location?.second),
                        photo?.toJpegBytes(),
                    )
                    title = ""
                    amount = ""
                    location = null
                    photo = null
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save expense") }
        }
    }
}

private fun readLocation(context: android.content.Context): Pair<Double, Double>? {
    val fix = LocationHelper.lastKnown(context)
    if (fix == null) {
        Toast.makeText(context, "No location fix available", Toast.LENGTH_SHORT).show()
        return null
    }
    return fix.latitude to fix.longitude
}

@Composable
fun TasksTab(state: UiState, vm: MainViewModel) {
    var newTask by rememberSaveable { mutableStateOf("") }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newTask,
                    onValueChange = { newTask = it },
                    label = { Text("New task") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = {
                    if (newTask.isNotBlank()) {
                        vm.addTask(newTask.trim())
                        newTask = ""
                    }
                }) { Text("Add") }
            }
            Spacer(Modifier.height(4.dp))
        }
        items(state.tasks, key = { it.id }) { task ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = task.done, onCheckedChange = { vm.toggleTask(task) })
                    Text(task.title, modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.deleteTask(task.id) }) { Text("Delete") }
                }
            }
        }
    }
}
