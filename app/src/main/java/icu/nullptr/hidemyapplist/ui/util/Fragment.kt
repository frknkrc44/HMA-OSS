package icu.nullptr.hidemyapplist.ui.util

import android.content.Intent
import androidx.fragment.app.Fragment
import org.frknkrc44.hma_oss.ui.activity.MainActivity

fun Fragment.recreateMainActivity(restart: Boolean = false) {
    val mainActivity = activity as MainActivity
    mainActivity.readyToKill = false

    if (restart) {
        mainActivity.finish()
        startActivity(Intent(mainActivity, mainActivity.javaClass))
    } else {
        mainActivity.recreate()
    }
}
