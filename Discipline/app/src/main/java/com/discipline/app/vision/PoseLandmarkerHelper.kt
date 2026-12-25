package com.discipline.app.vision

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import java.util.concurrent.atomic.AtomicLong

data class PosePoint(val x: Float, val y: Float, val visibility: Float = 1f, val presence: Float = 1f)

/** Runs MediaPipe Pose Landmarker in LIVE_STREAM mode on the device. */
class PoseLandmarkerHelper(
    context: Context,
    private val onLandmarks: (List<PosePoint>, Int, Int) -> Unit,
    private val onError: (String) -> Unit
) {
    private val lastTimestamp = AtomicLong(0L)
    private var landmarker: PoseLandmarker? = null
    @Volatile private var inputWidth: Int = 0
    @Volatile private var inputHeight: Int = 0
    @Volatile private var lastGoodPose: List<PosePoint> = emptyList()
    @Volatile private var lastGoodPoseAt: Long = 0L
    @Volatile private var pushUpMode: Boolean = false

    /** Push-ups are usually performed horizontally; legs may be occluded by the torso. */
    fun setExercise(exercise: String) {
        pushUpMode = exercise.contains("отжим", ignoreCase = true)
        lastGoodPose = emptyList()
        lastGoodPoseAt = 0L
    }

    init {
        try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath("pose_landmarker_lite.task")
                .build()

            val options = PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumPoses(1)
                .setMinPoseDetectionConfidence(0.5f)
                .setMinPosePresenceConfidence(0.5f)
                .setMinTrackingConfidence(0.5f)
                .setResultListener { result, _ ->
                    val pose = result.landmarks().firstOrNull()
                    val points = pose?.map { landmark ->
                        PosePoint(
                            x = landmark.x(),
                            y = landmark.y(),
                            visibility = landmark.visibility().orElse(0f),
                            presence = landmark.presence().orElse(0f)
                        )
                    }.orEmpty()
                    // Keep the last reliable pose for a very short grace period to avoid
                    // flicker when MediaPipe misses a single frame.
                    val now = SystemClock.uptimeMillis()
                    val output = if (isUsablePose(points)) {
                        lastGoodPose = points
                        lastGoodPoseAt = now
                        points
                    } else if (lastGoodPose.isNotEmpty() && now - lastGoodPoseAt <= 300L) {
                        lastGoodPose
                    } else {
                        emptyList()
                    }
                    onLandmarks(output, inputWidth, inputHeight)
                }
                .setErrorListener { error -> onError(error.message ?: "Ошибка MediaPipe") }
                .build()

            landmarker = PoseLandmarker.createFromOptions(context, options)
        } catch (exception: Exception) {
            onError(exception.message ?: "Не удалось загрузить модель распознавания")
        }
    }

    private fun isUsablePose(points: List<PosePoint>): Boolean {
        if (points.size < 33) return false
        if (pushUpMode) return isUsablePushUpPose(points)
        // A real full-body pose must contain confident shoulders, hips, knees and ankles.
        val required = listOf(11, 12, 23, 24, 25, 26, 27, 28)
        val confident = required.count { index ->
            val point = points[index]
            point.visibility >= 0.42f && point.presence >= 0.40f &&
                point.x in 0f..1f && point.y in 0f..1f
        }
        // Ankles/knees can briefly lose confidence even while the person remains in frame.
        if (confident < 6) return false
        if (points[11].visibility < 0.45f || points[12].visibility < 0.45f ||
            points[23].visibility < 0.40f || points[24].visibility < 0.40f) return false

        val visible = points.count { it.visibility >= 0.40f && it.presence >= 0.35f }
        if (visible < 13) return false

        // Validate actual body structure, not just the number of returned landmarks.
        val leftShoulder = points[11]
        val rightShoulder = points[12]
        val leftHip = points[23]
        val rightHip = points[24]
        val shoulderWidth = kotlin.math.hypot(
            (leftShoulder.x - rightShoulder.x).toDouble(),
            (leftShoulder.y - rightShoulder.y).toDouble()
        ).toFloat()
        val hipWidth = kotlin.math.hypot(
            (leftHip.x - rightHip.x).toDouble(),
            (leftHip.y - rightHip.y).toDouble()
        ).toFloat()
        val torsoLength = kotlin.math.hypot(
            ((leftShoulder.x + rightShoulder.x) / 2f - (leftHip.x + rightHip.x) / 2f).toDouble(),
            ((leftShoulder.y + rightShoulder.y) / 2f - (leftHip.y + rightHip.y) / 2f).toDouble()
        ).toFloat()
        if (shoulderWidth < 0.025f || hipWidth < 0.02f || torsoLength < 0.07f) return false

        // Reject tiny/noisy detections. Use the larger image dimension so horizontal
        // push-up poses remain valid as well as upright squats and lunges.
        val xs = points.filter { it.visibility >= 0.40f }.map { it.x }
        val ys = points.filter { it.visibility >= 0.40f }.map { it.y }
        if (xs.size < 13 || ys.size < 13) return false
        val width = (xs.maxOrNull() ?: 0f) - (xs.minOrNull() ?: 0f)
        val height = (ys.maxOrNull() ?: 0f) - (ys.minOrNull() ?: 0f)
        return maxOf(width, height) >= 0.30f && minOf(width, height) >= 0.07f
    }



    /**
     * Push-up validation intentionally does not depend on knees or ankles.
     * At least one complete shoulder-elbow-wrist chain must be visible, with
     * an additional torso anchor to reject isolated false detections.
     */
    private fun isUsablePushUpPose(points: List<PosePoint>): Boolean {
        fun reliable(index: Int, visibility: Float = 0.38f, presence: Float = 0.32f): Boolean {
            val p = points[index]
            return p.visibility >= visibility && p.presence >= presence &&
                p.x in 0f..1f && p.y in 0f..1f
        }

        val leftArm = reliable(11) && reliable(13) && reliable(15)
        val rightArm = reliable(12) && reliable(14) && reliable(16)
        if (!leftArm && !rightArm) return false

        // Require torso context, but not lower limbs: one hip or the opposite shoulder.
        val torsoAnchor = reliable(23, 0.30f, 0.25f) ||
            reliable(24, 0.30f, 0.25f) ||
            (reliable(11) && reliable(12))
        if (!torsoAnchor) return false

        val arm = if (leftArm) listOf(11, 13, 15) else listOf(12, 14, 16)
        val shoulder = points[arm[0]]
        val elbow = points[arm[1]]
        val wrist = points[arm[2]]
        val upperArm = kotlin.math.hypot(
            (shoulder.x - elbow.x).toDouble(),
            (shoulder.y - elbow.y).toDouble()
        ).toFloat()
        val forearm = kotlin.math.hypot(
            (wrist.x - elbow.x).toDouble(),
            (wrist.y - elbow.y).toDouble()
        ).toFloat()
        if (upperArm < 0.025f || forearm < 0.025f) return false

        // Horizontal poses occupy a long, shallow image region. Validate using the
        // visible arm + torso span rather than requiring a full-body bounding box.
        val visible = points.count { it.visibility >= 0.35f && it.presence >= 0.28f }
        return visible >= 4
    }

    fun detect(bitmap: Bitmap) {
        val detector = landmarker ?: return
        try {
            inputWidth = bitmap.width
            inputHeight = bitmap.height
            val mpImage = BitmapImageBuilder(bitmap).build()
            val now = SystemClock.uptimeMillis()
            val timestamp = lastTimestamp.updateAndGet { previous -> maxOf(now, previous + 1L) }
            detector.detectAsync(mpImage, timestamp)
        } catch (exception: Exception) {
            onError(exception.message ?: "Не удалось обработать кадр")
        }
    }

    fun close() {
        landmarker?.close()
        landmarker = null
        lastGoodPose = emptyList()
    }
}
