package com.discipline.app.vision

import kotlin.math.acos
import kotlin.math.sqrt

data class ExerciseFeedback(
    val repetitions: Int,
    val jointAngle: Int?,
    val message: String,
    val personDetected: Boolean,
    val goodRepetitions: Int = 0,
    val badRepetitions: Int = 0,
    val techniqueScore: Int = 0,
    val lastRepScore: Int? = null,
    val repCompleted: Boolean = false,
    val issue: String? = null
)

/** Rule-based technique assessment. Scores are coaching heuristics, not medical measurements. */
class ExerciseAnalyzer {
    private enum class Phase { UNKNOWN, TOP, BOTTOM }
    private var phase = Phase.UNKNOWN
    private var repetitions = 0
    private var goodRepetitions = 0
    private var badRepetitions = 0
    private var bestBottomAngle = 180f
    private var topStableFrames = 0
    private var bottomStableFrames = 0
    private var lastMessage = "Встань в полный рост перед камерой"
    private var lastRepScore: Int? = null
    private var lastIssue: String? = null

    @Synchronized fun resetTracking() {
        phase = Phase.UNKNOWN; topStableFrames = 0; bottomStableFrames = 0
        bestBottomAngle = 180f
        lastMessage = "Камера переключена. Прими исходное положение"
    }

    @Synchronized fun reset() {
        phase = Phase.UNKNOWN; repetitions = 0; goodRepetitions = 0; badRepetitions = 0
        topStableFrames = 0; bottomStableFrames = 0; bestBottomAngle = 180f
        lastRepScore = null; lastIssue = null
        lastMessage = "Встань в полный рост перед камерой"
    }

    @Synchronized fun process(exercise: String, points: List<PosePoint>): ExerciseFeedback {
        val pushUp = exercise.contains("отжим", ignoreCase = true)
        if (pushUp) return processPushUp(points)

        if (points.size < 33 || !hasReliableBody(points)) {
            phase = Phase.UNKNOWN; topStableFrames = 0; bottomStableFrames = 0
            lastMessage = "Человек не распознан. Встань полностью в кадр"
            return snapshot(null, false, false, null)
        }
        val name = exercise.lowercase()
        val lunge = name.contains("выпад")
        val knees = listOf(Triple(23, 25, 27), Triple(24, 26, 28))
        val angle = (if (lunge) minimumAngle(points, knees) else averageAngle(points, knees))
            ?: run {
                lastMessage = "Повернись немного боком к камере, чтобы были видны ноги"
                return snapshot(null, true, false, null)
            }

        return processAngle(angle, pushUp = false)
    }

    /**
     * Push-up analyzer: counts repetitions from the best visible elbow angle.
     * A side view is preferred. Knees and ankles are deliberately not required,
     * because they are commonly occluded by the torso during this exercise.
     */
    private fun processPushUp(points: List<PosePoint>): ExerciseFeedback {
        if (points.size < 33) {
            phase = Phase.UNKNOWN
            topStableFrames = 0
            bottomStableFrames = 0
            lastMessage = "Повернись боком к камере и покажи руку полностью"
            return snapshot(null, false, false, null)
        }

        fun reliable(index: Int): Boolean {
            val p = points[index]
            return p.visibility >= 0.35f && p.presence >= 0.30f &&
                p.x in 0f..1f && p.y in 0f..1f
        }

        val leftVisible = listOf(11, 13, 15).all(::reliable)
        val rightVisible = listOf(12, 14, 16).all(::reliable)
        val candidates = mutableListOf<Pair<Float, Float>>()
        if (leftVisible) {
            angle(points[11], points[13], points[15])?.let {
                val confidence = minOf(points[11].visibility, points[13].visibility, points[15].visibility)
                candidates += it to confidence
            }
        }
        if (rightVisible) {
            angle(points[12], points[14], points[16])?.let {
                val confidence = minOf(points[12].visibility, points[14].visibility, points[16].visibility)
                candidates += it to confidence
            }
        }
        val best = candidates.maxByOrNull { it.second }?.first
        if (best == null) {
            phase = Phase.UNKNOWN
            topStableFrames = 0
            bottomStableFrames = 0
            lastMessage = "Покажи хотя бы одну руку целиком: плечо, локоть и запястье"
            return snapshot(null, true, false, null)
        }

        val torsoAnchor = (23..24).any { reliable(it) } || (reliable(11) && reliable(12))
        if (!torsoAnchor) {
            lastMessage = "Отодвинься немного, чтобы камера видела плечо и корпус"
            return snapshot(best.toInt(), false, false, null)
        }
        return processAngle(best, pushUp = true)
    }

    private fun processAngle(angle: Float, pushUp: Boolean): ExerciseFeedback {
        val topThreshold = 155f
        val bottomThreshold = if (pushUp) 105f else 130f
        var completed = false
        var issue: String? = null

        when {
            angle >= topThreshold -> {
                topStableFrames++
                bottomStableFrames = 0
                if (topStableFrames >= 2) {
                    if (phase == Phase.BOTTOM) {
                        repetitions++
                        completed = true
                        val requiredDepth = if (pushUp) 110f else 115f
                        val score = when {
                            bestBottomAngle > requiredDepth -> 55
                            bestBottomAngle > 95f -> 82
                            else -> 96
                        }
                        issue = if (bestBottomAngle > requiredDepth)
                            "Недостаточная амплитуда — опускайся немного ниже" else null
                        lastRepScore = score
                        lastIssue = issue
                        if (score >= 75) goodRepetitions++ else badRepetitions++
                        bestBottomAngle = 180f
                    }
                    phase = Phase.TOP
                }
            }
            angle <= bottomThreshold -> {
                bottomStableFrames++
                topStableFrames = 0
                bestBottomAngle = minOf(bestBottomAngle, angle)
                if (bottomStableFrames >= 2) phase = Phase.BOTTOM
            }
            else -> {
                if (phase == Phase.BOTTOM) bestBottomAngle = minOf(bestBottomAngle, angle)
                topStableFrames = 0
                bottomStableFrames = 0
            }
        }

        lastMessage = when {
            completed && issue != null -> issue
            completed -> "Повтор засчитан. Хорошая амплитуда!"
            phase == Phase.BOTTOM -> "Хорошо! Теперь выпрями руки"
            angle >= topThreshold -> "Верхняя позиция. Начинай опускаться"
            pushUp -> "Опускайся плавно, контролируй локоть"
            else -> "Опускайся немного ниже"
        }
        return ExerciseFeedback(
            repetitions, angle.toInt(), lastMessage, true,
            goodRepetitions, badRepetitions, overallScore(),
            lastRepScore, completed, issue
        )
    }

    private fun snapshot(angle: Int?, detected: Boolean, completed: Boolean, issue: String?) =
        ExerciseFeedback(repetitions, angle, lastMessage, detected, goodRepetitions, badRepetitions,
            overallScore(), lastRepScore, completed, issue ?: lastIssue)

    private fun overallScore(): Int = if (repetitions == 0) 0 else
        ((goodRepetitions * 100f + badRepetitions * 55f) / repetitions).toInt()

    private fun hasReliableBody(points: List<PosePoint>): Boolean {
        val required = listOf(11, 12, 23, 24, 25, 26, 27, 28)
        return required.count { points[it].visibility >= 0.42f && points[it].presence >= 0.40f } >= 6
    }
    private fun averageAngle(points: List<PosePoint>, triples: List<Triple<Int, Int, Int>>): Float? {
        val values = triples.mapNotNull { (a,b,c) -> angle(points[a], points[b], points[c]) }
        return values.takeIf { it.isNotEmpty() }?.average()?.toFloat()
    }
    private fun minimumAngle(points: List<PosePoint>, triples: List<Triple<Int, Int, Int>>): Float? =
        triples.mapNotNull { (a,b,c) -> angle(points[a], points[b], points[c]) }.minOrNull()
    private fun angle(a: PosePoint, b: PosePoint, c: PosePoint): Float? {
        val abx=a.x-b.x; val aby=a.y-b.y; val cbx=c.x-b.x; val cby=c.y-b.y
        val ab=sqrt(abx*abx+aby*aby); val cb=sqrt(cbx*cbx+cby*cby)
        if (ab < 0.0001f || cb < 0.0001f) return null
        val cosine=((abx*cbx+aby*cby)/(ab*cb)).coerceIn(-1f,1f)
        return Math.toDegrees(acos(cosine).toDouble()).toFloat()
    }
}
