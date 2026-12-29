package com.example.pixelclonelauncher.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.pixelclonelauncher.data.local.ItemType
import com.example.pixelclonelauncher.data.local.WorkspaceItemEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppCustomizeSheet(
    item: WorkspaceItemEntity,
    onDismissRequest: () -> Unit,
    onCustomLabelChange: (String) -> Unit,
    onCoverModeChange: (Boolean) -> Unit
) {
    var labelText by remember(item.id) {
        mutableStateOf(
            if (item.type == ItemType.FOLDER) item.folderName ?: "Folder" else item.customLabel ?: ""
        )
    }

    ModalBottomSheet(onDismissRequest = onDismissRequest) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Text("Customize", style = MaterialTheme.typography.titleLarge)

            OutlinedTextField(
                value = labelText,
                onValueChange = { updated ->
                    labelText = updated
                    onCustomLabelChange(updated)
                },
                label = { Text(if (item.type == ItemType.FOLDER) "Folder name" else "Custom label") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
            )

            if (item.type == ItemType.FOLDER) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Cover Mode (show first icon only)", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = item.isCoverMode, onCheckedChange = onCoverModeChange)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
