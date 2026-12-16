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

    fun shouldAskForOptionalSupplement(afterStage: Int, capacity: Int): Boolean =
        afterStage == 0 && nextStage(afterStage, capacity) != null

    /**
     * Leaving after a first-stage photo has been taken always completes the guided flow.
     * A review that has not yet been confirmed still counts; leaving before any capture
     * remains a cancellation.
     */
    fun shouldSaveOnExit(
        firstStageAccepted: Boolean,
        pendingFirstStageReview: Boolean,
    ): Boolean = firstStageAccepted || pendingFirstStageReview
}

data class GuidedCaptureResult(
    val photoPaths: List<String>,
    val recognizedSpot: String?,
    val location: ParkingLocation? = null,
)
