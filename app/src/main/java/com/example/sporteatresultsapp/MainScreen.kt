package com.example.sporteatresultsapp

import android.content.res.Configuration
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

data class NavItem(
    val label: String,
    val iconSelected: Int,
    val iconUnselected: Int,
)

// Модель данных для упражнения
data class Exercise(
    val number: String,
    val name: String,
    val setsAndReps: String,
    val notes: String = ""
)

// Модель для тренировочного дня
data class WorkoutDay(
    val name: String,
    val exercises: List<Exercise>
)

// Модель для программы с периодизацией
data class WorkoutProgram(
    val name: String,
    val days: List<WorkoutDay>
)

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun MainScreen(
    isDarkTheme: Boolean,
    onThemeChange: (Boolean) -> Unit,
    weightUnit: String,
    onWeightUnitChange: (String) -> Unit,
    heightUnit: String,
    onHeightUnitChange: (String) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {

    var selectedIndex by remember { mutableIntStateOf(0) }
    var isSettingsOpen by remember { mutableStateOf(false) }

    val items = listOf(
        NavItem("Программа", R.drawable.gym, R.drawable.gym),
        NavItem("КБЖУ", R.drawable.food, R.drawable.food),
        NavItem("Результаты", R.drawable.crown, R.drawable.crown),
        NavItem("Профиль", R.drawable.baseline_person_24, R.drawable.baseline_person_outline_24)
    )

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    if (isLandscape) {
        Surface(
            modifier = modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    if (isSettingsOpen) {
                        SettingsScreen(
                            onBackClick = { isSettingsOpen = false },
                            isDarkTheme = isDarkTheme,
                            onThemeChange = onThemeChange,
                            weightUnit = weightUnit,
                            onWeightUnitChange = onWeightUnitChange,
                            heightUnit = heightUnit,
                            onHeightUnitChange = onHeightUnitChange,
                            onLogout = onLogout
                        )
                    } else {
                        when (selectedIndex) {
                            0 -> ProgramScreen()
                            1 -> FoodScreen()
                            2 -> ResultsScreen(weightUnit = weightUnit)
                            3 -> ProfileScreen(
                                weightUnit = weightUnit,
                                heightUnit = heightUnit,
                                onSettingsClick = { isSettingsOpen = true }
                            )
                        }
                    }
                }

                if (!isSettingsOpen) {
                    NavigationRail {
                        items.forEachIndexed { index, item ->
                            NavigationRailItem(
                                icon = {
                                    Icon(
                                        painter = painterResource(id = if (selectedIndex == index) item.iconSelected else item.iconUnselected),
                                        contentDescription = item.label,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                label = { Text(item.label) },
                                selected = selectedIndex == index,
                                onClick = { selectedIndex = index }
                            )
                        }
                    }
                }
            }
        }
    } else {
        Scaffold(
            modifier = modifier,
            bottomBar = {
                if (!isSettingsOpen) {
                    NavigationBar {
                        items.forEachIndexed { index, item ->
                            NavigationBarItem(
                                icon = {
                                    Icon(
                                        painter = painterResource(id = if (selectedIndex == index) item.iconSelected else item.iconUnselected),
                                        contentDescription = item.label,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                label = { Text(item.label) },
                                selected = selectedIndex == index,
                                onClick = { selectedIndex = index }
                            )
                        }
                    }
                }
            }
        ) { paddingValues ->
            val screenModifier = Modifier.padding(paddingValues)

            if (isSettingsOpen) {
                SettingsScreen(
                    onBackClick = { isSettingsOpen = false },
                    isDarkTheme = isDarkTheme,
                    onThemeChange = onThemeChange,
                    weightUnit = weightUnit,
                    onWeightUnitChange = onWeightUnitChange,
                    heightUnit = heightUnit,
                    onHeightUnitChange = onHeightUnitChange,
                    onLogout = onLogout,
                    modifier = screenModifier,
                )
            } else {
                when (selectedIndex) {
                    0 -> ProgramScreen(modifier = screenModifier)
                    1 -> FoodScreen(modifier = screenModifier)
                    2 -> ResultsScreen(
                        modifier = screenModifier,
                        weightUnit = weightUnit
                    )
                    3 -> ProfileScreen(
                        modifier = screenModifier,
                        weightUnit = weightUnit,
                        heightUnit = heightUnit,
                        onSettingsClick = { isSettingsOpen = true }
                    )
                }
            }
        }
    }
}
