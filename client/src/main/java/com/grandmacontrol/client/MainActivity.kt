package com.grandmacontrol.client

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
            text = "GRANDMA CLIENT"
            textSize = 25f
            setTextColor(Color.rgb(180, 120, 255))
            gravity = Gravity.CENTER
        }

        val status = TextView(this).apply {
            text = "Ожидание подключения"
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        layout.addView(title)
        layout.addView(status)

        val stop = Button(this).apply {
            text = "ОСТАНОВИТЬ ЭФФЕКТЫ"
            setOnClickListener {
                status.text = "Все эффекты остановлены"
            }
        }

        layout.addView(stop)
        setContentView(layout)
    }
}
