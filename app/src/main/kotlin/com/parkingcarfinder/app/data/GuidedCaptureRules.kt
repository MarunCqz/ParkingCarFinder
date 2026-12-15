package com.parkingcarfinder.app.data

/** Pure rules for the three guided photo stages. Stage 0 is always mandatory. */
object GuidedCaptureRules {
    const val STAGE_COUNT = 3

    fun capacity(remainingPhotoSlots: Int): Int =
        remainingPhotoSlots.coerceIn(1, STAGE_COUNT)

    fun isRequired(stageIndex: Int): Boolean = stageIndex == 0

    fun canSkip(stageIndex: Int, capacity: Int): Boolean =
        stageIndex in 1 until capacity

    /** Returns the next available stage, or null when the guided flow is complete. */
    fun nextStage(currentStage: Int, capacity: Int): Int? {
        if (currentStage !in 0 until capacity) return null
        return (currentStage + 1).takeIf { it < capacity }
    }
}

data class GuidedCaptureResult(
    val photoPaths: List<String>,
    val recognizedSpot: String?,
)
