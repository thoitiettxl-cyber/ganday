package com.ganday.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class TravelMode(val apiCode: String, val labelVi: String) {
    MOTORBIKE("l", "Xe máy"),
    CAR("d", "Ô tô"),
    WALK("w", "Đi bộ"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceDetailSheet(
    place: Place,
    travelMode: TravelMode,
    onTravelMode: (TravelMode) -> Unit,
    onDirections: (Place) -> Unit,
    onViewOnMaps: (Place) -> Unit,
    onToggleVisited: (Place) -> Unit,
    onSetDestination: (Place) -> Unit,
    isDestination: Boolean,
    onSaveEdit: (Place) -> Unit,
    onDelete: (Place) -> Unit,
    onDismiss: () -> Unit,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    var editing by remember { mutableStateOf(false) }

    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    // ModalBottomSheet runs in its own window, where the activity-window miuix
    // backdrop cannot sample the page behind it. Use a fully opaque surface so
    // text behind is unreadable and the drag handle sits inside the sheet.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = sheetShape,
        containerColor = opaqueSurfaceColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .verticalScroll(rememberScrollState()),
        ) {
                if (!editing) {
                    Text(
                        place.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = onSurface,
                    )
                    if (place.address.isNotBlank()) {
                        Text(
                            place.address,
                            style = MaterialTheme.typography.bodyMedium,
                            color = onSurface.copy(alpha = 0.8f),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    val meta = buildString {
                        append("Loại: ${place.category.labelVi}")
                        place.city?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                        append(" · Nguồn: ${place.source.labelVi}")
                        if (place.fetchedAt > 0) {
                            val fmt = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("vi"))
                            append(" · Toạ độ lấy ${fmt.format(Date(place.fetchedAt))}")
                        }
                    }
                    Text(
                        meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = onSurface.copy(alpha = 0.82f),
                    )
                    Text(
                        "Toạ độ: ${String.format(Locale.US, "%.6f, %.6f", place.lat, place.lon)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = onSurface.copy(alpha = 0.82f),
                    )
                    if (!place.note.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Ghi chú: ${place.note}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = onSurface.copy(alpha = 0.85f),
                        )
                    }
                    if (place.visited) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "✓ Đã đi",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    // travel mode picker
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TravelMode.entries.forEach { mode ->
                            val sel = mode == travelMode
                            TextButton(
                                onClick = { onTravelMode(mode) },
                                colors = ButtonDefaults.textButtonColors(
                                    containerColor = if (sel) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                    } else {
                                        Color.Transparent
                                    },
                                    contentColor = if (sel) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        onSurface.copy(alpha = 0.8f)
                                    },
                                ),
                            ) { Text(mode.labelVi) }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onDirections(place) },
                            modifier = Modifier.weight(1f),
                        ) { Text("Chỉ đường") }
                        Button(
                            onClick = { onViewOnMaps(place) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                contentColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.weight(1f),
                        ) { Text("Xem trên Maps") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onToggleVisited(place) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                contentColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.weight(1f),
                        ) { Text(if (place.visited) "Bỏ đã đi" else "Đã đi") }
                        Button(
                            onClick = { onSetDestination(place) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isDestination) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                },
                                contentColor = if (isDestination) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            ),
                            modifier = Modifier.weight(1f),
                        ) { Text(if (isDestination) "Bỏ đích" else "Đặt làm đích") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { editing = true }) { Text("Sửa") }
                        Spacer(Modifier.width(4.dp))
                        TextButton(
                            onClick = { onDelete(place) },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                        ) { Text("Xoá") }
                    }
                } else {
                    EditPlaceForm(
                        place = place,
                        onSave = {
                            onSaveEdit(it)
                            editing = false
                        },
                        onCancel = { editing = false },
                    )
                }
                Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun EditPlaceForm(
    place: Place,
    onSave: (Place) -> Unit,
    onCancel: () -> Unit,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    var name by remember { mutableStateOf(place.name) }
    var address by remember { mutableStateOf(place.address) }
    var city by remember { mutableStateOf(place.city ?: "") }
    var note by remember { mutableStateOf(place.note ?: "") }
    var category by remember { mutableStateOf(place.category) }

    Text(
        "Sửa địa điểm",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = onSurface,
    )
    Spacer(Modifier.height(10.dp))
    OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text("Tên (bắt buộc)") },
        singleLine = true,
        isError = name.isBlank(),
        modifier = Modifier.fillMaxWidth(),
    )
    if (name.isBlank()) {
        Text(
            "Tên địa điểm là bắt buộc",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
        )
    }
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = address,
        onValueChange = { address = it },
        label = { Text("Địa chỉ") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PlaceCategory.entries.forEach { cat ->
            val sel = cat == category
            TextButton(
                onClick = { category = cat },
                colors = ButtonDefaults.textButtonColors(
                    containerColor = if (sel) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    } else {
                        Color.Transparent
                    },
                    contentColor = if (sel) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        onSurface.copy(alpha = 0.8f)
                    },
                ),
            ) { Text(cat.labelVi) }
        }
    }
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = city,
        onValueChange = { city = it },
        label = { Text("Thành phố") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = note,
        onValueChange = { note = it },
        label = { Text("Ghi chú") },
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TextButton(onClick = onCancel) { Text("Huỷ") }
        Button(
            onClick = {
                onSave(
                    place.copy(
                        name = name.trim(),
                        address = address.trim(),
                        category = category,
                        city = city.trim().ifBlank { null },
                        note = note.trim().ifBlank { null },
                    ),
                )
            },
            enabled = name.isNotBlank(),
            modifier = Modifier.weight(1f),
        ) { Text("Lưu") }
    }
}
