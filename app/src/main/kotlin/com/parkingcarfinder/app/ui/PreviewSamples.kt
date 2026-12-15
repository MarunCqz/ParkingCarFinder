package com.parkingcarfinder.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.parkingcarfinder.app.ParkingUiState
import com.parkingcarfinder.app.data.ParkingRecord
import com.parkingcarfinder.app.data.ParkingRules
import com.parkingcarfinder.app.data.ParkingStatus

private fun previewNow() = 1_800_000_000_000L

private fun previewState(): ParkingUiState {
    val now = previewNow()
    return ParkingUiState(
        loading = false,
        now = now,
        records = listOf(
            ParkingRecord(
                id = "preview",
                createdAt = now - 36 * 60 * 1000L,
                expiresAt = now + ParkingRules.expiryFrom(0, 7) - 36 * 60 * 1000L,
                floor = "B2",
                zone = "C 区",
                space = "C-128",
                nearby = "3 号电梯厅旁，靠近蓝色立柱",
                status = ParkingStatus.CURRENT,
                triggerSource = "demo",
                photos = emptyList(),
            ),
        ),
    )
}

@Preview(name = "找车首页", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun HomePreview() {
    ParkingTheme {
        HomeScreen(
            state = previewState(),
            onOpenRecord = {},
            onNewRecord = {},
            onMarkFound = {},
            onLoadDemo = {},
        )
    }
}

@Preview(name = "记录车位", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
fun RecordFormPreview() {
    ParkingTheme {
        RecordFormScreen(
            initial = null,
            saving = false,
            onBack = {},
            onCreate = { _, _ -> },
            onUpdate = { _, _ -> },
            onSaved = {},
        )
    }
}
