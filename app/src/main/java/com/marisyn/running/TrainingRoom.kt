package com.marisyn.running

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

object TrainingRoom {
    private data class Step(val title: String, val seconds: Int, val instruction: String)

    fun show(context: Context, warmup: Boolean) {
        val steps = if (warmup) listOf(
            Step("Brisk walk", 120, "Walk purposefully. Let your breathing and heart rate rise gradually."),
            Step("Ankle circles", 60, "Stand tall and circle each ankle slowly. Change direction halfway through."),
            Step("Leg swings", 60, "Hold a support if needed. Swing each leg gently forward and back, then switch."),
            Step("Easy jog", 60, "Jog very gently. Keep your stride relaxed and prepare to start your run.")
        ) else listOf(
            Step("Easy walk", 120, "Walk slowly until your breathing settles. Do not stop abruptly."),
            Step("Calf stretch", 60, "Hold a gentle calf stretch for 30 seconds per side. Keep your heel down."),
            Step("Quadriceps stretch", 60, "Stand tall and gently bring one heel toward your glutes. 30 seconds per side."),
            Step("Hamstring stretch", 60, "Hinge at the hips with a soft knee. Stretch gently for 30 seconds per side."),
            Step("Hip flexor stretch", 60, "Use a comfortable split stance and gently shift forward. 30 seconds per side.")
        )
        val handler = Handler(Looper.getMainLooper())
        var index = 0
        var remaining = steps[0].seconds
        var paused = true
        var completed = false
        lateinit var dialog: AlertDialog

        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 18, 24, 12)
            setBackgroundColor(Color.rgb(14, 18, 16))
        }
        fun text(value: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(context).apply {
                text = value
                textSize = size
                setTextColor(color)
                if (bold) setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding(0, 8, 0, 8)
            }
        val lime = Color.rgb(190, 245, 75)
        val counter = text("", 12f, lime, true)
        val title = text("", 23f, Color.WHITE, true)
        val timer = text("", 42f, lime, true)
        val instruction = text("", 14f, Color.WHITE)
        val status = text("Session ready", 12f, Color.LTGRAY)
        val controls = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val startPause = Button(context).apply { this.text = "START"; isAllCaps = false }
        val next = Button(context).apply { this.text = "NEXT"; isAllCaps = false }
        controls.addView(startPause, LinearLayout.LayoutParams(0, -2, 1f))
        controls.addView(next, LinearLayout.LayoutParams(0, -2, 1f))
        layout.addView(counter)
        layout.addView(title)
        layout.addView(timer)
        layout.addView(instruction)
        layout.addView(status)
        layout.addView(controls)

        fun render() {
            counter.text = "STEP " + (index + 1) + " OF " + steps.size
            title.text = steps[index].title
            timer.text = String.format(Locale.getDefault(), "%02d:%02d", remaining / 60, remaining % 60)
            instruction.text = steps[index].instruction
        }
        val ticker = object : Runnable {
            override fun run() {
                if (!dialog.isShowing || paused || completed) return
                remaining--
                if (remaining <= 0) {
                    if (index < steps.lastIndex) {
                        index++
                        remaining = steps[index].seconds
                        render()
                    } else {
                        completed = true
                        paused = true
                        timer.text = "DONE"
                        status.text = "Session complete. Nice work!"
                        startPause.text = "FINISHED"
                        startPause.isEnabled = false
                        return
                    }
                } else {
                    timer.text = String.format(Locale.getDefault(), "%02d:%02d", remaining / 60, remaining % 60)
                }
                handler.postDelayed(this, 1000L)
            }
        }

        render()
        status.text = "Session ready • " + (steps.sumOf { it.seconds } / 60) + " minutes total"
        dialog = AlertDialog.Builder(context)
            .setTitle(if (warmup) "PRE-RUN WARM-UP" else "POST-RUN COOL-DOWN")
            .setView(layout)
            .setNegativeButton("CLOSE") { _, _ -> handler.removeCallbacks(ticker) }
            .create()
        startPause.setOnClickListener {
            if (completed) return@setOnClickListener
            paused = !paused
            startPause.text = if (paused) "RESUME" else "PAUSE"
            status.text = if (paused) "Paused" else "Session in progress"
            if (paused) handler.removeCallbacks(ticker) else handler.postDelayed(ticker, 1000L)
        }
        next.setOnClickListener {
            if (completed) return@setOnClickListener
            if (index < steps.lastIndex) {
                index++
                remaining = steps[index].seconds
                render()
            } else {
                completed = true
                paused = true
                handler.removeCallbacks(ticker)
                timer.text = "DONE"
                status.text = "Session complete. Nice work!"
                startPause.text = "FINISHED"
                startPause.isEnabled = false
            }
        }
        dialog.setOnDismissListener { handler.removeCallbacks(ticker) }
        dialog.show()
    }

    fun showTips(context: Context) {
        val tips = "PACE\nKeep most easy runs at a pace where you can speak in short sentences.\n\nBUILDING ENDURANCE\nIncrease weekly distance gradually and avoid suddenly adding lots of hard sessions.\n\nRECOVERY\nAllow easier days between demanding runs. Sleep, hydration and regular meals support recovery.\n\nSAFETY\nChoose visible routes and stay aware of traffic. Stop and seek medical help for chest pain, faintness or severe breathlessness."
        AlertDialog.Builder(context).setTitle("RUN SMART").setMessage(tips).setPositiveButton("GOT IT", null).show()
    }
}
