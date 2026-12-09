package com.livetv.iptvonline.smartiptv.Main.Activity

import android.os.Bundle
import android.widget.ImageView
import com.livetv.iptvonline.smartiptv.IPTV.utils.enableAppEdgeToEdge
import com.livetv.iptvonline.smartiptv.Main.adsmanege.AppControllerManege
import com.livetv.iptvonline.smartiptv.R

class ComingSoonActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableAppEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_coming_soon)

        findViewById<ImageView>(R.id.close_coming).setOnClickListener {
            finishAffinity()
        }

    }
    override fun onBackPressed() {
        super.onBackPressed()
        finishAffinity()
    }

    override fun onResume() {
        super.onResume()
        overridePendingTransition(0, 0)
    }

    override fun onDestroy() {
        super.onDestroy()
        AppControllerManege.removeListener()
    }
}