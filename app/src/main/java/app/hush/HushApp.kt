package app.hush

import android.app.Application
import android.content.Context

class HushApp : Application() {
    val engine by lazy { Engine(this) }
}

val Context.engine: Engine get() = (applicationContext as HushApp).engine
