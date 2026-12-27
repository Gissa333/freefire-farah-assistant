package com.waqas.farahassistant

// © 2026 وقاص عباس جاويش — جميع الحقوق محفوظة.

/**
 * تحليل محلي صادق للقطة شاشة يختارها المستخدم بنفسه.
 * لا ذكاء اصطناعي سحابي ولا ادّعاء رؤية أعداء: نقيس مؤشرات
 * لونية ظاهرة فقط (أحمر الخطر/الضرر، ذهبي اللوت، أزرق/بنفسجي
 * الزون، سطوع المشهد، ونقاط حمراء في ربع الخريطة المصغرة)
 * ونحوّلها إلى تنبيهات احتمالية يتحقق منها اللاعب بعينه.
 * لا تصويب، لا تتبّع، لا إدخال في اللعبة — التصويب والإطلاق
 * بيد المستخدم فقط.
 */
enum class PlayMode(val label: String) {
    ATTACK("هجوم"), DEFENSE("دفاع"), RETREAT("انسحاب"), END_ZONE("نهاية زون")
}

enum class DangerSide(val label: String) {
    LEFT("يسار الشاشة"), CENTER("وسط الشاشة"), RIGHT("يمين الشاشة"), NONE("غير محدد")
}

data class Analysis(
    val redRatio: Double,
    val goldRatio: Double,
    val zoneRatio: Double,
    val brightness: Double,
    val minimapRedRatio: Double,
    val dangerSide: DangerSide,
    val dangerLevel: Int, // 0..3
    val lootHint: Boolean,
    val zoneHint: Boolean
)

object Analyzer {

    /**
     * @param pixels بكسلات ARGB للقطة مصغّرة
     * @param sensitivity حساسية التنبيه 1..10 (الأعلى = تنبيه أبكر)
     */
    fun analyze(pixels: IntArray, width: Int, height: Int, sensitivity: Int): Analysis {
        require(width > 0 && height > 0 && pixels.size >= width * height) { "لقطة غير صالحة" }
        val sens = sensitivity.coerceIn(1, 10)
        var red = 0; var gold = 0; var zone = 0; var brightSum = 0L
        var redXSum = 0L
        var miniRed = 0; var miniTotal = 0
        val miniW = width / 3
        val miniH = height / 3
        for (y in 0 until height) {
            for (x in 0 until width) {
                val p = pixels[y * width + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                brightSum += (r + g + b) / 3
                val isRed = r > 150 && g < 95 && b < 95 && r - g > 70
                if (isRed) { red++; redXSum += x }
                // ذهبي/أصفر ساطع: مؤشر محتمل لعناصر لوت أو تنبيهات ذهبية
                if (r > 190 && g > 140 && b < 110 && r - b > 100) gold++
                // أزرق/بنفسجي مشبع: مؤشر محتمل لحافة الزون أو سمائه
                if (b > 140 && b - r > 45 && b - g > 25) zone++
                if (x < miniW && y < miniH) {
                    miniTotal++
                    if (isRed) miniRed++
                }
            }
        }
        val total = (width * height).toDouble()
        val redRatio = red / total
        val goldRatio = gold / total
        val zoneRatio = zone / total
        val minimapRedRatio = if (miniTotal == 0) 0.0 else miniRed / miniTotal.toDouble()
        // عتبات تنخفض مع رفع الحساسية
        val factor = 1.6 - sens * 0.1 // حساسية 1 => 1.5، حساسية 10 => 0.6
        val dangerScore = redRatio * 100 + minimapRedRatio * 60
        val dangerLevel = when {
            dangerScore > 6.0 * factor -> 3
            dangerScore > 2.5 * factor -> 2
            dangerScore > 0.8 * factor -> 1
            else -> 0
        }
        val side = if (red == 0) DangerSide.NONE else {
            val cx = redXSum.toDouble() / red / width
            when {
                cx < 0.38 -> DangerSide.LEFT
                cx > 0.62 -> DangerSide.RIGHT
                else -> DangerSide.CENTER
            }
        }
        return Analysis(
            redRatio = redRatio,
            goldRatio = goldRatio,
            zoneRatio = zoneRatio,
            brightness = brightSum.toDouble() / total / 255.0,
            minimapRedRatio = minimapRedRatio,
            dangerSide = side,
            dangerLevel = dangerLevel,
            lootHint = goldRatio > 0.004 * factor,
            zoneHint = zoneRatio > 0.03 * factor
        )
    }

    fun dangerText(a: Analysis): String = when (a.dangerLevel) {
        3 -> "خطر مرتفع: مؤشرات حمراء كثيفة (${pct(a.redRatio)}) باتجاه ${a.dangerSide.label}. " +
            "قد يكون ضررًا واردًا أو عدوًا ظاهرًا؛ تحقق بعينك وغيّر موضعك فورًا."
        2 -> "خطر متوسط: مؤشرات حمراء واضحة (${pct(a.redRatio)}) باتجاه ${a.dangerSide.label}. " +
            "انتبه لذلك الاتجاه وخذ ساترًا قبل أي اشتباك."
        1 -> "مؤشرات حمراء خفيفة (${pct(a.redRatio)}) باتجاه ${a.dangerSide.label}. " +
            "راقب الاتجاه ولا تتقدم مكشوفًا."
        else -> "لا مؤشرات حمراء بارزة في اللقطة. هذا لا يعني غياب الأعداء؛ " +
            "المساعد يقرأ الألوان الظاهرة فقط، وعينك هي الحكم."
    }

    fun lootText(a: Analysis): String =
        if (a.lootHint) "بريق ذهبي ظاهر (${pct(a.goldRatio)}): قد يكون لوتًا قريبًا أو عنصرًا مميزًا. " +
            "اقترب بحذر بعد تأمين محيطك."
        else "لا بريق ذهبي بارز في اللقطة؛ اللوت القريب غير مؤكد من هذه الصورة."

    fun zoneText(a: Analysis): String =
        if (a.zoneHint) "زرقة/بنفسجية الزون ظاهرة (${pct(a.zoneRatio)}): أنت قرب حافة الزون أو خارجها. " +
            "تحرك نحو الدائرة الآن ولا تنتظر الضرر."
        else "لا مؤشر زون بارز في اللقطة؛ راقب مؤقّت الزون والخريطة المصغرة بنفسك."

    fun positioningText(a: Analysis, mode: PlayMode): String {
        val dark = a.brightness < 0.28
        val base = when (mode) {
            PlayMode.ATTACK ->
                if (a.dangerLevel >= 2) "الهجوم الآن مخاطرة: ثبّت ساترًا، بدّل زاويتك، ثم ادخل من جهة غير الجهة الحمراء."
                else "تقدم على دفعات قصيرة بين السواتر، ولا تعبر أرضًا مفتوحة دفعة واحدة."
            PlayMode.DEFENSE ->
                "تمركز خلف ساتر صلب يغطي ظهرك، وراقب ${a.dangerSide.label} إن ظهرت مؤشرات، ولا تثبت في نافذة واحدة طويلًا."
            PlayMode.RETREAT ->
                "انسحب قطريًا بعيدًا عن ${a.dangerSide.label} مع إبقاء ساتر بينك وبين الخطر، وعالج نفسك قبل أي عودة."
            PlayMode.END_ZONE ->
                "العب حافة الدائرة من الداخل، احفظ قنابلك للنهاية، ولا تطلق إلا على هدف مؤكد حتى لا تكشف موضعك."
        }
        return if (dark) "$base المشهد مظلم نسبيًا؛ ارفع سطوع شاشتك حتى لا يفوتك عدو في الظل."
        else base
    }

    fun spokenSummary(a: Analysis, mode: PlayMode): String {
        val danger = when (a.dangerLevel) {
            3 -> "خطر مرتفع باتجاه ${a.dangerSide.label}، غيّر موضعك فورًا"
            2 -> "خطر متوسط باتجاه ${a.dangerSide.label}، خذ ساترًا"
            1 -> "مؤشرات خطر خفيفة باتجاه ${a.dangerSide.label}"
            else -> "لا مؤشرات خطر بارزة في اللقطة"
        }
        val loot = if (a.lootHint) "، وبريق لوت محتمل قريب" else ""
        val zone = if (a.zoneHint) "، وانتبه: الزون قريب منك" else ""
        return "$danger$loot$zone. وضعك: ${mode.label}."
    }

    fun pct(ratio: Double): String = String.format(java.util.Locale.US, "%.1f%%", ratio * 100)
}
