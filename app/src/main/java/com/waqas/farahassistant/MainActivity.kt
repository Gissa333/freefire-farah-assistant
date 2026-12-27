package com.waqas.farahassistant

// © 2026 وقاص عباس جاويش — جميع الحقوق محفوظة.

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.CountDownTimer
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.text.SpannableString
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * مساعد فرح للعب Free Fire — مساعد مشروع فقط.
 * يقرأ لقطة يختارها المستخدم بنفسه ويحلّل ألوانها محليًا على
 * الجهاز، ثم يعرض تنبيهات نصية وصوتية عربية. لا تصويب تلقائي،
 * لا تتبّع عدو، لا حقن لمس، لا قراءة ذاكرة لعبة، لا طبقة فوق
 * اللعبة. التصويب والإطلاق بيد المستخدم فقط.
 */
class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private val purple = Color.parseColor("#6D28D9")
    private val deepPurple = Color.parseColor("#4C1D95")
    private val pink = Color.parseColor("#DB2777")
    private val gold = Color.parseColor("#F59E0B")
    private val ink = Color.parseColor("#241B3A")
    private val muted = Color.parseColor("#6B6480")

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var mode = PlayMode.DEFENSE
    private var currentBitmap: Bitmap? = null
    private var cameraUri: Uri? = null
    private var zoneTimer: CountDownTimer? = null

    private lateinit var preview: ImageView
    private lateinit var dangerCard: TextView
    private lateinit var lootCard: TextView
    private lateinit var zoneCard: TextView
    private lateinit var positionCard: TextView
    private lateinit var historyView: TextView
    private lateinit var thumbsRow: LinearLayout
    private lateinit var timerView: TextView
    private lateinit var sensitivityLabel: TextView
    private lateinit var muteSwitch: Switch
    private val modeButtons = mutableListOf<Button>()

    private val prefs by lazy { getSharedPreferences("farah_assistant", MODE_PRIVATE) }
    private val sensitivity get() = prefs.getInt("sensitivity", 6)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
            setBackgroundColor(Color.parseColor("#FAF7FF"))
        }
        root.addView(header())
        root.addView(disclaimerCard())
        root.addView(sectionTitle("١) لقطة اللعب"))
        preview = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, dp(220))
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = rounded(Color.WHITE, purple, 18)
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        root.addView(preview)
        root.addView(rowOf(
            primaryButton("اختيار لقطة من المعرض") { pickFromGallery() },
            secondaryButton("التقاط صورة") { takePhoto() }
        ))
        root.addView(sectionTitle("٢) وضع اللعب"))
        val modesRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        PlayMode.values().forEach { m ->
            val b = Button(this).apply {
                text = m.label
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) }
                setOnClickListener { mode = m; refreshModeButtons(); analyzeCurrent(speak = false) }
            }
            modeButtons.add(b); modesRow.addView(b)
        }
        root.addView(modesRow)
        refreshModeButtons()
        root.addView(primaryButton("حلّل اللقطة الآن وانطق التنبيه") { analyzeCurrent(speak = true) })
        root.addView(sectionTitle("٣) تنبيهات فرح"))
        dangerCard = alertCard("⚠ الخطر", Color.parseColor("#FEF2F2"), Color.parseColor("#B91C1C"))
        lootCard = alertCard("✦ اللوت القريب", Color.parseColor("#FFFBEB"), Color.parseColor("#B45309"))
        zoneCard = alertCard("◉ الزون", Color.parseColor("#EFF6FF"), Color.parseColor("#1D4ED8"))
        positionCard = alertCard("◎ التمركز والتكتيك", Color.parseColor("#F5F3FF"), deepPurple)
        listOf(dangerCard, lootCard, zoneCard, positionCard).forEach { root.addView(it) }

        root.addView(sectionTitle("٤) مؤقّت الزون اليدوي"))
        timerView = TextView(this).apply {
            text = "الزون: --:--"
            textSize = 26f; setTextColor(deepPurple); gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        root.addView(timerView)
        val minutesInput = EditText(this).apply {
            hint = "الدقائق حتى إغلاق الزون (مثال 1.5)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            gravity = Gravity.CENTER
        }
        root.addView(minutesInput)
        root.addView(rowOf(
            primaryButton("ابدأ المؤقّت") {
                val mins = minutesInput.text.toString().toDoubleOrNull()
                if (mins == null || mins <= 0) toast("اكتب الدقائق أولًا")
                else startZoneTimer((mins * 60_000).toLong())
            },
            secondaryButton("إيقاف") { stopZoneTimer() }
        ))
        root.addView(rowOf(
            secondaryButton("٣٠ ثانية") { startZoneTimer(30_000) },
            secondaryButton("دقيقة") { startZoneTimer(60_000) },
            secondaryButton("دقيقتان") { startZoneTimer(120_000) }
        ))

        root.addView(sectionTitle("٥) الإعدادات"))
        sensitivityLabel = TextView(this).apply { setTextColor(ink); textSize = 15f }
        root.addView(sensitivityLabel)
        root.addView(SeekBar(this).apply {
            max = 9; progress = sensitivity - 1
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    prefs.edit().putInt("sensitivity", p + 1).apply(); refreshSensitivity()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) { analyzeCurrent(speak = false) }
            })
        })
        refreshSensitivity()
        muteSwitch = Switch(this).apply {
            text = "كتم النطق الصوتي"
            isChecked = prefs.getBoolean("muted", false)
            setTextColor(ink); textSize = 16f
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean("muted", checked).apply()
                if (checked) tts?.stop()
            }
        }
        root.addView(muteSwitch)
        root.addView(secondaryButton("اختبار النطق العربي") {
            speak("أنا فرح، مساعدتك في اللعب. التصويب والإطلاق بيدك أنت، وأنا أنبّهك فقط.")
        })

        root.addView(sectionTitle("٦) سجل الجلسات واللقطات"))
        thumbsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(HorizontalScrollView(this).apply { addView(thumbsRow) })
        historyView = TextView(this).apply {
            setTextColor(ink); textSize = 14f
            background = rounded(Color.WHITE, Color.parseColor("#E9E2F7"), 14)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        root.addView(historyView)
        root.addView(secondaryButton("مسح السجل") {
            prefs.edit().remove("history").apply()
            File(filesDir, "shots").listFiles()?.forEach { it.delete() }
            refreshHistory(); toast("مُسح السجل")
        })
        refreshHistory()

        root.addView(sectionTitle("٧) عن التطبيق / الحقوق"))
        root.addView(rightsCard())
        root.addView(secondaryButton("فتح شاشة الحقوق") { showRightsDialog() })

        setContentView(ScrollView(this).apply { addView(root) })
        showIdleCards()
    }

    // ---------- الواجهة ----------
    private fun header(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable(
            GradientDrawable.Orientation.RIGHT_LEFT, intArrayOf(purple, pink)
        ).apply { cornerRadius = dp(20).toFloat() }
        setPadding(dp(18), dp(18), dp(18), dp(18))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
        addView(TextView(context).apply {
            text = "✦ مساعد فرح للعب Free Fire"
            textSize = 23f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
        })
        addView(TextView(context).apply {
            text = "أقرأ لقطتك وأنبّهك بالخطر واللوت والزون والتمركز — بلا غش، وبلا لمس لعبك."
            textSize = 15f; setTextColor(Color.parseColor("#FDE68A"))
        })
    }

    private fun disclaimerCard(): View = TextView(this).apply {
        text = "مساعد مشروع فقط: لا تصويب تلقائي، لا تتبّع عدو، لا حقن لمس، لا قراءة ذاكرة لعبة، " +
            "ولا طبقة فوق اللعبة. أحلّل ألوان لقطة تختارها أنت، والتصويب والإطلاق بيدك أنت وحدك."
        textSize = 14f; setTextColor(Color.parseColor("#7C2D12"))
        background = rounded(Color.parseColor("#FFF7ED"), gold, 14)
        setPadding(dp(12), dp(12), dp(12), dp(12))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
    }

    private fun rightsText(): SpannableString {
        val email = "wjaweesh@gmail.com"
        val tiktok = "@7_upu"
        val full = "المطوّر: وقاص عباس جاويش\n" +
            "البريد: $email\n" +
            "تيك توك: $tiktok\n" +
            "© 2026 وقاص عباس جاويش — جميع الحقوق محفوظة."
        val span = SpannableString(full)
        val emailStart = full.indexOf(email)
        span.setSpan(object : ClickableSpan() {
            override fun onClick(v: View) {
                startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email")))
            }
        }, emailStart, emailStart + email.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        span.setSpan(ForegroundColorSpan(purple), emailStart, emailStart + email.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val ttStart = full.indexOf(tiktok)
        span.setSpan(object : ClickableSpan() {
            override fun onClick(v: View) {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.tiktok.com/$tiktok")))
            }
        }, ttStart, ttStart + tiktok.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        span.setSpan(ForegroundColorSpan(pink), ttStart, ttStart + tiktok.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return span
    }

    private fun rightsCard(): View = TextView(this).apply {
        text = rightsText()
        movementMethod = LinkMovementMethod.getInstance()
        textSize = 16f; setTextColor(ink); setLineSpacing(0f, 1.35f)
        background = rounded(Color.WHITE, gold, 16)
        setPadding(dp(14), dp(14), dp(14), dp(14))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
    }

    private fun showRightsDialog() {
        val tv = TextView(this).apply {
            text = rightsText()
            movementMethod = LinkMovementMethod.getInstance()
            textSize = 17f; setTextColor(ink); setLineSpacing(0f, 1.4f)
            setPadding(dp(20), dp(16), dp(20), dp(8))
        }
        AlertDialog.Builder(this)
            .setTitle("عن التطبيق / الحقوق")
            .setView(tv)
            .setPositiveButton("إغلاق", null)
            .show()
    }

    private fun sectionTitle(t: String) = TextView(this).apply {
        text = t; textSize = 18f; setTextColor(deepPurple); typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dp(14), 0, dp(6))
    }

    private fun alertCard(title: String, bg: Int, fg: Int) = TextView(this).apply {
        tag = title
        textSize = 15f; setTextColor(ink); setLineSpacing(0f, 1.3f)
        background = rounded(bg, fg, 14)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
    }

    private fun setCard(card: TextView, body: String) {
        card.text = "${card.tag}\n$body"
    }

    private fun showIdleCards() {
        setCard(dangerCard, "اختر لقطة من المعرض أو التقط صورة، وسأقرأ مؤشرات الخطر فيها.")
        setCard(lootCard, "سأبحث في اللقطة عن بريق ذهبي قد يدل على لوت قريب.")
        setCard(zoneCard, "سأبحث عن زرقة الزون، ويمكنك تشغيل مؤقّت الزون اليدوي أسفل.")
        setCard(positionCard, Analyzer.positioningText(
            Analysis(0.0, 0.0, 0.0, 0.5, 0.0, DangerSide.NONE, 0, false, false), mode))
    }

    private fun primaryButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 16f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
        background = GradientDrawable(
            GradientDrawable.Orientation.RIGHT_LEFT, intArrayOf(purple, pink)
        ).apply { cornerRadius = dp(14).toFloat() }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(8); bottomMargin = dp(4)
        }
        setOnClickListener { action() }
    }

    private fun secondaryButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 15f; setTextColor(deepPurple)
        background = rounded(Color.WHITE, purple, 14)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(6); bottomMargin = dp(4)
        }
        setOnClickListener { action() }
    }

    private fun rowOf(vararg buttons: Button): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            buttons.forEach { b ->
                b.layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply {
                    marginEnd = dp(6); topMargin = dp(8); bottomMargin = dp(4)
                }
                addView(b)
            }
        }

    private fun rounded(bg: Int, stroke: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(bg); cornerRadius = dp(radiusDp).toFloat(); setStroke(dp(1), stroke)
    }

    private fun refreshModeButtons() {
        modeButtons.forEachIndexed { i, b ->
            val selected = PlayMode.values()[i] == mode
            b.setTextColor(if (selected) Color.WHITE else deepPurple)
            b.background = if (selected)
                GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT,
                    intArrayOf(purple, pink)).apply { cornerRadius = dp(12).toFloat() }
            else rounded(Color.WHITE, purple, 12)
        }
    }

    private fun refreshSensitivity() {
        sensitivityLabel.text = "حساسية التنبيه: $sensitivity من ١٠ " +
            "(الأعلى ينبّه من مؤشرات أخف، وقد يزيد الإنذارات الكاذبة)"
    }

    // ---------- اللقطة والتحليل ----------
    private fun pickFromGallery() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply { type = "image/*" }
        startActivityForResult(Intent.createChooser(intent, "اختر لقطة لعب"), 41)
    }

    private fun takePhoto() {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "farah-shot-${System.currentTimeMillis()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        }
        cameraUri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            cameraUri?.let { putExtra(MediaStore.EXTRA_OUTPUT, it) }
        }
        try { startActivityForResult(intent, 42) }
        catch (e: Exception) { toast("لا تطبيق كاميرا متاح") }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = when (requestCode) {
            41 -> data?.data
            42 -> cameraUri
            else -> null
        } ?: return
        try {
            val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            if (bmp == null) { toast("تعذّرت قراءة الصورة"); return }
            currentBitmap = bmp
            preview.setImageBitmap(bmp)
            analyzeCurrent(speak = true)
        } catch (e: Exception) {
            toast("تعذّرت قراءة الصورة: ${e.message}")
        }
    }

    private fun analyzeCurrent(speak: Boolean) {
        val bmp = currentBitmap ?: run {
            if (speak) toast("اختر لقطة أولًا")
            return
        }
        val small = Bitmap.createScaledBitmap(bmp, 160, (160f * bmp.height / bmp.width)
            .toInt().coerceIn(40, 320), true)
        val pixels = IntArray(small.width * small.height)
        small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
        val a = Analyzer.analyze(pixels, small.width, small.height, sensitivity)
        setCard(dangerCard, Analyzer.dangerText(a))
        setCard(lootCard, Analyzer.lootText(a))
        setCard(zoneCard, Analyzer.zoneText(a))
        setCard(positionCard, Analyzer.positioningText(a, mode))
        if (speak) {
            speak(Analyzer.spokenSummary(a, mode))
            saveSession(bmp, a)
        }
    }

    private fun saveSession(bmp: Bitmap, a: Analysis) {
        try {
            val dir = File(filesDir, "shots").apply { mkdirs() }
            val file = File(dir, "shot-${System.currentTimeMillis()}.jpg")
            file.outputStream().use { out ->
                Bitmap.createScaledBitmap(bmp, 240, (240f * bmp.height / bmp.width)
                    .toInt().coerceIn(60, 480), true)
                    .compress(Bitmap.CompressFormat.JPEG, 80, out)
            }
            // احتفظ بآخر ١٢ لقطة فقط
            dir.listFiles()?.sortedByDescending { it.lastModified() }
                ?.drop(12)?.forEach { it.delete() }
        } catch (e: Exception) { /* السجل النصي يكفي إن تعذّر حفظ الصورة */ }
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val line = "$stamp | ${mode.label} | خطر ${a.dangerLevel}/3 ${a.dangerSide.label} | " +
            "أحمر ${Analyzer.pct(a.redRatio)} | لوت ${if (a.lootHint) "محتمل" else "—"} | " +
            "زون ${if (a.zoneHint) "قريب" else "—"}"
        val old = prefs.getString("history", "") ?: ""
        val lines = (listOf(line) + old.lines().filter { it.isNotBlank() }).take(30)
        prefs.edit().putString("history", lines.joinToString("\n")).apply()
        refreshHistory()
    }

    private fun refreshHistory() {
        val history = prefs.getString("history", "") ?: ""
        historyView.text = if (history.isBlank())
            "لا جلسات بعد. حلّل أول لقطة وستُحفظ نتيجتها هنا محليًا على جهازك."
        else history
        thumbsRow.removeAllViews()
        File(filesDir, "shots").listFiles()
            ?.sortedByDescending { it.lastModified() }?.take(6)?.forEach { f ->
                val iv = ImageView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(84), dp(120)).apply {
                        marginEnd = dp(8)
                    }
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    background = rounded(Color.WHITE, purple, 10)
                    setImageBitmap(BitmapFactory.decodeFile(f.absolutePath))
                }
                thumbsRow.addView(iv)
            }
    }

    // ---------- مؤقّت الزون ----------
    private fun startZoneTimer(durationMs: Long) {
        stopZoneTimer()
        var warned10 = false
        zoneTimer = object : CountDownTimer(durationMs, 250) {
            override fun onTick(msLeft: Long) {
                val s = (msLeft / 1000).toInt()
                timerView.text = "الزون يغلق بعد %d:%02d".format(s / 60, s % 60)
                timerView.setTextColor(if (s <= 10) Color.parseColor("#B91C1C") else deepPurple)
                if (s <= 10 && !warned10) {
                    warned10 = true
                    speak("عشر ثوانٍ على إغلاق الزون، تحرك الآن")
                    vibrate(300)
                }
            }
            override fun onFinish() {
                timerView.text = "الزون يغلق الآن!"
                timerView.setTextColor(Color.parseColor("#B91C1C"))
                speak("الزون يغلق الآن، ادخل الدائرة فورًا")
                vibrate(700)
            }
        }.start()
        speak("بدأ مؤقّت الزون")
    }

    private fun stopZoneTimer() {
        zoneTimer?.cancel(); zoneTimer = null
        if (::timerView.isInitialized) {
            timerView.text = "الزون: --:--"; timerView.setTextColor(deepPurple)
        }
    }

    private fun vibrate(ms: Long) {
        try {
            val v = getSystemService(Vibrator::class.java)
            v?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (e: Exception) { /* الاهتزاز اختياري */ }
    }

    // ---------- النطق ----------
    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale("ar"))
            ttsReady = result != TextToSpeech.LANG_MISSING_DATA &&
                result != TextToSpeech.LANG_NOT_SUPPORTED
            if (!ttsReady) toast("النطق العربي غير متاح على هذا الجهاز؛ التنبيهات النصية تعمل")
        }
    }

    private fun speak(text: String) {
        if (prefs.getBoolean("muted", false)) return
        if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "farah")
    }

    override fun onDestroy() {
        zoneTimer?.cancel()
        tts?.stop(); tts?.shutdown()
        super.onDestroy()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
}
