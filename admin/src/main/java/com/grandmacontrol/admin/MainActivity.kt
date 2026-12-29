package com.grandmacontrol.admin

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.*

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
            setBackgroundColor(Color.rgb(12, 12, 16))
        }

        val title = TextView(this).apply {
            text = "GRANDMA CONTROL PRO"
            textSize = 25f
            setTextColor(Color.rgb(180, 120, 255))
            gravity = Gravity.CENTER
        }

        val status = TextView(this).apply {
            text = "Устройство не подключено"
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        layout.addView(title)
        layout.addView(status)

        val start = Button(this).apply {
            text = "ВКЛЮЧИТЬ ЭФФЕКТ"
            setOnClickListener {
                status.text = "Ожидание подключения клиента"
            }
        }

        val stop = Button(this).apply {
            text = "ОСТАНОВИТЬ ВСЁ"
            setOnClickListener {
                status.text = "Эффекты остановлены"
            }
        }

        layout.addView(start)
        layout.addView(stop)

        setContentView(layout)
    }
}
