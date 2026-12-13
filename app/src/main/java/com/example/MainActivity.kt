/*
 * Botlang — NBot Language System
 * Copyright (C) 2026 Tamal Mitra
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.ConsoleScreen
import com.example.ui.DashboardScreen
import com.example.ui.NBotUiState
import com.example.ui.NBotViewModel
import com.example.ui.SpecsAndLabScreen
import com.example.ui.WorkspaceTab
import com.example.ui.theme.BotlangTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      BotlangTheme {
        BotlangAppRoot()
      }
    }
  }
}

@Composable
fun BotlangAppRoot(viewModel: NBotViewModel = viewModel()) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 700.dp

    if (useRail) {
      Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
      ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          NavigationRail(modifier = Modifier.fillMaxHeight()) {
            WorkspaceTab.entries.forEach { tab ->
              NavigationRailItem(
                selected = state.selectedTab == tab,
                onClick = { viewModel.selectTab(tab) },
                icon = { TabIcon(tab, state.selectedTab == tab) },
                label = { Text(tab.label) },
                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
              )
            }
          }
          MainContentArea(
            state = state,
            viewModel = viewModel,
            modifier = Modifier.weight(1f).fillMaxHeight(),
          )
        }
      }
    } else {
      Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
          NavigationBar {
            WorkspaceTab.entries.forEach { tab ->
              NavigationBarItem(
                selected = state.selectedTab == tab,
                onClick = { viewModel.selectTab(tab) },
                icon = { TabIcon(tab, state.selectedTab == tab) },
                label = { Text(tab.label) },
                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
              )
            }
          }
        },
      ) { innerPadding ->
        MainContentArea(
          state = state,
          viewModel = viewModel,
          modifier = Modifier.fillMaxSize().padding(innerPadding),
        )
      }
    }
  }
}

@Composable
private fun TabIcon(tab: WorkspaceTab, selected: Boolean) {
  val icon =
    when (tab) {
      WorkspaceTab.CONSOLE -> if (selected) Icons.Filled.Terminal else Icons.Outlined.Terminal
      WorkspaceTab.DASHBOARD -> if (selected) Icons.Filled.Analytics else Icons.Outlined.Analytics
      WorkspaceTab.LAB -> if (selected) Icons.Filled.Science else Icons.Outlined.Science
    }
  Icon(imageVector = icon, contentDescription = tab.label)
}

@Composable
private fun MainContentArea(
  state: NBotUiState,
  viewModel: NBotViewModel,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier.verticalScroll(rememberScrollState()),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier
          .widthIn(max = 720.dp)
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      CompactTopHeader(state = state)

      if (state.isBusy) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
      }

      state.statusBanner?.let { msg ->
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
          modifier = Modifier.fillMaxWidth().testTag("status_banner"),
        ) {
          Text(
            text = msg,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
      }

      when (state.selectedTab) {
        WorkspaceTab.CONSOLE ->
          ConsoleScreen(
            state = state,
            onSelectMode = viewModel::setDeploymentMode,
            onSelectDomain = viewModel::setDomain,
            onSelectFunction = viewModel::selectFunctionMode,
            onInputChange = viewModel::updateInputText,
            onLabelChange = viewModel::updateIngestLabel,
            onClassesChange = viewModel::updateClassesText,
            onNewFieldChange = viewModel::updateNewFieldName,
            onAddField = viewModel::addSchemaField,
            onRemoveField = viewModel::removeSchemaField,
            onPromptChange = viewModel::updatePromptText,
            onTemplateChange = viewModel::updateFormatTemplate,
            onStrengthChange = viewModel::updateConstraintStrength,
            onToggleAutoStrength = viewModel::toggleAutoStrength,
            onLoadCorpus = viewModel::loadSampleCorpus,
            onReset = viewModel::resetSystem,
            onExecute = viewModel::executePrimaryAction,
          )
        WorkspaceTab.DASHBOARD ->
          DashboardScreen(
            snapshot = state.inspection,
            selectedBotId = state.selectedBotId,
            onSelectBot = viewModel::selectBot,
          )
        WorkspaceTab.LAB ->
          SpecsAndLabScreen(
            snapshot = state.inspection,
            evalResults = state.evalResults,
            isBusy = state.isBusy,
            onRunEval = viewModel::runEvaluationSuite,
          )
      }

      Text(
        text = stringResource(R.string.botlang_copyright_notice),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp).testTag("copyright_footer"),
      )
    }
  }
}

@Composable
private fun CompactTopHeader(state: NBotUiState) {
  val gradient =
    Brush.linearGradient(
      colors =
        listOf(
          MaterialTheme.colorScheme.primaryContainer,
          MaterialTheme.colorScheme.secondaryContainer,
        )
    )
  Box(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(20.dp))
        .background(gradient)
        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
        .padding(14.dp)
        .testTag("hero_header_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          modifier = Modifier.size(44.dp),
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surface,
        ) {
          Image(
            painter = painterResource(id = R.drawable.ic_launcher_foreground),
            contentDescription = stringResource(R.string.botlang_icon_desc),
            modifier = Modifier.fillMaxSize().padding(2.dp),
          )
        }
        Column {
          Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
          Text(
            text = "NBot Engine · ${state.inspection.vitals.totalBotCount} bots · ${state.inspection.vitals.edgeCount} edges",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
      ) {
        Text(
          text = "v${BuildConfig.VERSION_NAME}",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp).testTag("version_badge"),
        )
      }
    }
  }
}
