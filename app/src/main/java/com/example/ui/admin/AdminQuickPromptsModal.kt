package com.example.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ai.AiAssistantPresets
import com.example.data.ai.AssistantRole
import com.example.data.model.ShopConfig
import com.example.data.model.SupportQuickPrompt
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.SuccessGreen

@Composable
fun AdminQuickPromptsManagerDialog(
  shopConfig: ShopConfig,
  onSavePrompts: (prompts: List<SupportQuickPrompt>, hasCustom: Boolean) -> Unit,
  onShowMessage: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val brand = LocalStoreBrandColors.current
  val assistantName = shopConfig.aiAssistantName.ifBlank { "Riya" }

  var selectedRole by remember { mutableStateOf(AssistantRole.CUSTOMER_SUPPORT) }
  var editingPrompt by remember { mutableStateOf<SupportQuickPrompt?>(null) }
  var showItemEditor by remember { mutableStateOf(false) }

  val currentAllPrompts =
    remember(shopConfig.hasCustomQuickPrompts, shopConfig.customQuickPrompts) {
      if (shopConfig.hasCustomQuickPrompts) shopConfig.customQuickPrompts
      else AiAssistantPresets.defaultSupportQuickPrompts()
    }

  val rolePrompts =
    remember(currentAllPrompts, selectedRole) {
      currentAllPrompts.filter { it.role.equals(selectedRole.name, ignoreCase = true) }
    }

  fun commitUpdatedList(updatedAll: List<SupportQuickPrompt>) {
    onSavePrompts(updatedAll, true)
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          "Edit $assistantName Suggestion Chips",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        Text(
          "Changes sync live to all users' phones via Cloud Firestore.",
          style = MaterialTheme.typography.labelSmall,
          color = Color(0xFF64748B),
        )
      }
    },
    text = {
      Column(modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          AssistantRole.entries.forEach { role ->
            val selected = selectedRole == role
            FilterChip(
              selected = selected,
              onClick = { selectedRole = role },
              label = {
                Text(
                  if (role == AssistantRole.CUSTOMER_SUPPORT) "Customer Chips" else "Seller Chips",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                )
              },
              modifier = Modifier.weight(1f).testTag("quick_prompt_role_${role.name.lowercase()}"),
            )
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = {
              editingPrompt = null
              showItemEditor = true
            },
            modifier = Modifier.weight(1f).testTag("add_quick_prompt_button"),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Add Suggestion", style = MaterialTheme.typography.labelMedium)
          }
          OutlinedButton(
            onClick = {
              onSavePrompts(emptyList(), false)
              onShowMessage("Default suggestions restored!")
            },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
          ) {
            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Reset", style = MaterialTheme.typography.labelMedium)
          }
        }

        if (rolePrompts.isEmpty()) {
          Surface(
            color = Color(0xFFF8FAFC),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text("No suggestion chips in this tab", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
              Text("Tap 'Add Suggestion' or 'Reset' to add chips.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
            }
          }
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            itemsIndexed(rolePrompts, key = { _, item -> item.id }) { idx, item ->
              Surface(
                color = if (item.isEnabled) Color.White else Color(0xFFF8FAFC),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (item.isEnabled) Color(0xFFE2E8F0) else Color(0xFFF1F5F9)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        item.chipLabelBn.ifBlank { item.chipLabelEn },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (item.isEnabled) Color(0xFF0F172A) else Color(0xFF94A3B8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      if (item.chipLabelEn.isNotBlank() && item.chipLabelBn.isNotBlank()) {
                        Text(
                          "EN: ${item.chipLabelEn}",
                          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                          color = brand.primary,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                    }
                    Switch(
                      checked = item.isEnabled,
                      onCheckedChange = { enabled ->
                        val next = currentAllPrompts.map {
                          if (it.id == item.id) it.copy(isEnabled = enabled) else it
                        }
                        commitUpdatedList(next)
                      },
                    )
                  }

                  val previewPrompt = item.promptBn.ifBlank { item.promptEn }
                  if (previewPrompt.isNotBlank()) {
                    Text(
                      previewPrompt,
                      style = MaterialTheme.typography.bodySmall,
                      color = Color(0xFF475569),
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }

                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                      IconButton(
                        enabled = idx > 0,
                        onClick = {
                          val mutableRole = rolePrompts.toMutableList()
                          val swapped = mutableRole.removeAt(idx)
                          mutableRole.add(idx - 1, swapped)
                          val others = currentAllPrompts.filterNot { it.role.equals(selectedRole.name, ignoreCase = true) }
                          commitUpdatedList(others + mutableRole)
                        },
                        modifier = Modifier.size(34.dp),
                      ) {
                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move Up", modifier = Modifier.size(18.dp))
                      }
                      IconButton(
                        enabled = idx < rolePrompts.lastIndex,
                        onClick = {
                          val mutableRole = rolePrompts.toMutableList()
                          val swapped = mutableRole.removeAt(idx)
                          mutableRole.add(idx + 1, swapped)
                          val others = currentAllPrompts.filterNot { it.role.equals(selectedRole.name, ignoreCase = true) }
                          commitUpdatedList(others + mutableRole)
                        },
                        modifier = Modifier.size(34.dp),
                      ) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move Down", modifier = Modifier.size(18.dp))
                      }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                      TextButton(
                        onClick = {
                          editingPrompt = item
                          showItemEditor = true
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                      ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Edit", style = MaterialTheme.typography.labelSmall)
                      }
                      IconButton(
                        onClick = {
                          val next = currentAllPrompts.filterNot { it.id == item.id }
                          commitUpdatedList(next)
                          onShowMessage("Suggestion deleted")
                        },
                        modifier = Modifier.size(34.dp),
                      ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = onDismiss) {
        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("Done")
      }
    },
  )

  if (showItemEditor) {
    QuickPromptItemDialog(
      initial = editingPrompt,
      defaultRole = selectedRole,
      onSave = { saved ->
        val updated =
          if (currentAllPrompts.any { it.id == saved.id }) {
            currentAllPrompts.map { if (it.id == saved.id) saved else it }
          } else {
            currentAllPrompts + saved
          }
        commitUpdatedList(updated)
        showItemEditor = false
        editingPrompt = null
        onShowMessage("Suggestion chip saved & synced!")
      },
      onDismiss = {
        showItemEditor = false
        editingPrompt = null
      },
    )
  }
}

@Composable
private fun QuickPromptItemDialog(
  initial: SupportQuickPrompt?,
  defaultRole: AssistantRole,
  onSave: (SupportQuickPrompt) -> Unit,
  onDismiss: () -> Unit,
) {
  var roleName by remember { mutableStateOf(initial?.role ?: defaultRole.name) }
  var labelEn by remember { mutableStateOf(initial?.chipLabelEn.orEmpty()) }
  var labelBn by remember { mutableStateOf(initial?.chipLabelBn.orEmpty()) }
  var promptEn by remember { mutableStateOf(initial?.promptEn.orEmpty()) }
  var promptBn by remember { mutableStateOf(initial?.promptBn.orEmpty()) }
  var isEnabled by remember { mutableStateOf(initial?.isEnabled ?: true) }
  var errorMsg by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial == null) "Add Quick Suggestion" else "Edit Quick Suggestion") },
    text = {
      LazyColumn(modifier = Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            AssistantRole.entries.forEach { r ->
              FilterChip(
                selected = roleName.equals(r.name, ignoreCase = true),
                onClick = { roleName = r.name },
                label = { Text(if (r == AssistantRole.CUSTOMER_SUPPORT) "Customer" else "Seller", style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.weight(1f),
              )
            }
          }
          OutlinedTextField(
            value = labelBn,
            onValueChange = { labelBn = it; errorMsg = "" },
            label = { Text("Chip Title (বাংলা)") },
            placeholder = { Text("যেমন: অর্ডার ট্র্যাক করুন") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("quick_prompt_label_bn"),
          )
          OutlinedTextField(
            value = labelEn,
            onValueChange = { labelEn = it; errorMsg = "" },
            label = { Text("Chip Title (English)") },
            placeholder = { Text("e.g. Track My Order") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("quick_prompt_label_en"),
          )
          OutlinedTextField(
            value = promptBn,
            onValueChange = { promptBn = it; errorMsg = "" },
            label = { Text("Question Sent When Tapped (বাংলা)") },
            placeholder = { Text("ক্লিক করলে চ্যাটে যে প্রশ্নটি যাবে...") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth().testTag("quick_prompt_text_bn"),
          )
          OutlinedTextField(
            value = promptEn,
            onValueChange = { promptEn = it; errorMsg = "" },
            label = { Text("Question Sent When Tapped (English)") },
            placeholder = { Text("Full message sent when customer/seller taps chip...") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth().testTag("quick_prompt_text_en"),
          )
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = isEnabled, onCheckedChange = { isEnabled = it })
            Text("Visible in Support Chat", style = MaterialTheme.typography.bodySmall)
          }
          if (errorMsg.isNotBlank()) {
            Text(errorMsg, color = Color(0xFFDC2626), style = MaterialTheme.typography.labelSmall)
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val cleanEn = labelEn.trim()
          val cleanBn = labelBn.trim()
          if (cleanEn.isBlank() && cleanBn.isBlank()) {
            errorMsg = "Please enter at least one chip title (English or বাংলা)."
            return@Button
          }
          onSave(
            SupportQuickPrompt(
              id = initial?.id ?: "qp_${System.currentTimeMillis()}",
              role = roleName,
              chipLabelEn = cleanEn.ifBlank { cleanBn },
              chipLabelBn = cleanBn.ifBlank { cleanEn },
              promptEn = promptEn.trim().ifBlank { promptBn.trim().ifBlank { cleanEn.ifBlank { cleanBn } } },
              promptBn = promptBn.trim().ifBlank { promptEn.trim().ifBlank { cleanBn.ifBlank { cleanEn } } },
              isEnabled = isEnabled,
            )
          )
        },
        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
      ) {
        Text("Save Chip")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
