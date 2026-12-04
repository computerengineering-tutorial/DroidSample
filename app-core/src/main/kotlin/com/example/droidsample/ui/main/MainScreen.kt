package com.example.droidsample.ui.main

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import com.example.droidsample.data.DefaultDataRepository
import com.example.droidsample.theme.DroidSampleTheme

/**
 * Stateful main screen that observes [MainScreenViewModel] and renders loading, error, or data states.
 */
@Composable
fun MainScreen(
  onItemClick: (NavKey) -> Unit,
  modifier: Modifier = Modifier,
  viewModel: MainScreenViewModel = viewModel { MainScreenViewModel(DefaultDataRepository()) },
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  when (state) {
    MainScreenUiState.Loading -> {
      // Blank
    }
    is MainScreenUiState.Success -> {
      MainScreen(data = (state as MainScreenUiState.Success).data, modifier = modifier)
    }
    is MainScreenUiState.Error -> {
      Text("Error loading data: ${(state as MainScreenUiState.Error).throwable.message}")
    }
  }
}

/**
 * Stateless main screen rendering a vertical list of [Greeting] items from [data].
 */
@Composable
internal fun MainScreen(data: List<String>, modifier: Modifier = Modifier) {
  Column(modifier) { data.forEach { Greeting(it) } }
}

/**
 * Displays a greeting text for the given [name].
 */
@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
  Text(text = "Hello $name!", modifier = modifier)
}

/**
 * Design-time preview of [MainScreen] with sample data.
 */
@Preview(showBackground = true)
@Composable
fun MainScreenPreview() {
  DroidSampleTheme { MainScreen(listOf("Android")) }
}

/**
 * Narrow portrait design-time preview of [MainScreen] with sample data.
 */
@Preview(showBackground = true, widthDp = 340)
@Composable
fun MainScreenPortraitPreview() {
  DroidSampleTheme { MainScreen(listOf("Android")) }
}
