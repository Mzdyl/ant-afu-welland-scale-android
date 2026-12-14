package io.github.afuwellandscale.model

import kotlin.math.round

data class BodyComposition(
    val model: String,
    val resistanceOhm: Double?,
    val bodyFatPercent: Double,
    val fatMassKg: Double,
    val fatFreeMassKg: Double,
    val musclePercent: Double,
    val muscleMassKg: Double,
    val waterPercent: Double,
    val waterMassKg: Double,
    val proteinPercent: Double,
    val proteinMassKg: Double,
    val bonePercent: Double,
    val boneMassKg: Double,
    val skeletalMusclePercent: Double,
    val skeletalMuscleMassKg: Double,
    val subcutaneousFatPercent: Double,
    val subcutaneousFatMassKg: Double,
)

object BodyCompositionEstimator {
    fun estimate(
        weightKg: Double,
        heightCm: Int,
        age: Int,
        sex: String,
        impedances: List<Double>,
    ): BodyComposition? {
        if (weightKg <= 0.0 || heightCm <= 0 || age <= 0) return null
        val isMale = sex.trim().lowercase() in setOf("male", "m", "man", "男", "1")
        val resistance = impedances.firstOrNull { it in 100.0..1500.0 }
        val sexValue = if (isMale) 1 else 0

        // 体脂率：优先用 AFU 官方 BIA 公式（已对官方 App 验证）；无阻抗时退回 BMI 公式。
        val (baseBodyFat, model) = if (resistance != null) {
            val bf = afuBodyFatPercent(weightKg, heightCm.toDouble(), age, sexValue, resistance)
            if (bf != null) {
                bf to "afu_official_bia"
            } else {
                val bmi = weightKg / ((heightCm / 100.0) * (heightCm / 100.0))
                ((1.20 * bmi) + (0.23 * age) - (10.8 * sexValue) - 5.4) to "deurenberg_bmi_fallback"
            }
        } else {
            val bmi = weightKg / ((heightCm / 100.0) * (heightCm / 100.0))
            ((1.20 * bmi) + (0.23 * age) - (10.8 * sexValue) - 5.4) to "deurenberg_bmi_fallback"
        }

        val bodyFat = baseBodyFat.coerceIn(if (isMale) 5.0 else 8.0, 80.0)
        val fatMass = weightKg * bodyFat / 100.0
        val fatFreeMass = weightKg - fatMass
        val bonePercent = if (isMale) 4.5 else 4.0
        val musclePercent = (100.0 - bodyFat - bonePercent).coerceIn(20.0, 95.0)
        val leanPercent = 100.0 - bodyFat
        val waterPercent = (leanPercent * 0.70).coerceIn(25.0, 80.0)
        val proteinPercent = (leanPercent * 0.238).coerceIn(5.0, 35.0)
        val skeletalPercent = (musclePercent * 0.527).coerceIn(10.0, 70.0)
        val subcutaneousPercent = (bodyFat * 0.72).coerceIn(1.0, bodyFat)

        return BodyComposition(
            model = model,
            resistanceOhm = resistance?.round1(),
            bodyFatPercent = bodyFat.round1(),
            fatMassKg = kg(weightKg, bodyFat),
            fatFreeMassKg = fatFreeMass.round1(),
            musclePercent = musclePercent.round1(),
            muscleMassKg = kg(weightKg, musclePercent),
            waterPercent = waterPercent.round1(),
            waterMassKg = kg(weightKg, waterPercent),
            proteinPercent = proteinPercent.round1(),
            proteinMassKg = kg(weightKg, proteinPercent),
            bonePercent = bonePercent.round1(),
            boneMassKg = kg(weightKg, bonePercent),
            skeletalMusclePercent = skeletalPercent.round1(),
            skeletalMuscleMassKg = kg(weightKg, skeletalPercent),
            subcutaneousFatPercent = subcutaneousPercent.round1(),
            subcutaneousFatMassKg = kg(weightKg, subcutaneousPercent),
        )
    }

    /**
     * AFU 官方体脂率公式（逆向自官方 App，经真机验证：444Ω/71.3kg/168cm/29岁男 -> 22.4%，
     * 官方 App 同次读数 21.8%）。精度敏感：float/double 混合与下方 `.toFloat()` 边界不可改动。
     * sex: 1 = 男, 0 = 女。返回 null 表示阻抗为 0（无有效测量）。
     */
    private fun afuBodyFatPercent(
        weightKg: Double,
        heightCm: Double,
        age: Int,
        sex: Int,
        resistanceOhm: Double,
    ): Double? {
        if (resistanceOhm == 0.0) return null
        val h = (heightCm / 100.0).toFloat()
        val hd = h.toDouble()
        val h2 = hd * hd
        val r: Double
        if (sex == 1) {
            val h2f = (h * (h * -486583.0f)).toDouble()
            r = 1625303.0 / resistanceOhm / resistanceOhm +
                9.146 * weightKg / h2 / resistanceOhm +
                h2f / weightKg / resistanceOhm + 61.8 -
                251.193 * h2 / weightKg / age -
                resistanceOhm * 0.0139 + age * 0.05975
        } else {
            val h2f = (h * (h * -382280.0f)).toDouble()
            r = -186.422 * h2 / weightKg + 58.82 +
                h2f / weightKg / resistanceOhm +
                128.005 * weightKg / hd / resistanceOhm -
                0.0728 * weightKg / hd +
                7816.359 / hd / resistanceOhm -
                3.333 * weightKg / h2 / age
        }
        return r.toFloat().coerceIn(5f, 80f).toDouble()
    }

    private fun kg(weight: Double, percent: Double): Double = (weight * percent / 100.0).round1()

    private fun Double.round1(): Double = round(this * 10.0) / 10.0
}
