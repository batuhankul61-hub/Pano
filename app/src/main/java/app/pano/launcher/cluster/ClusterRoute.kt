package app.pano.launcher.cluster

import android.content.Context
import android.util.Log
import androidx.compose.runtime.snapshotFlow
import app.pano.launcher.navigation.NavPhase
import app.pano.launcher.navigation.PanoNav
import app.pano.launcher.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * DENEYSEL, varsayılan kapalı (`StyleSettings.clusterMapOnRoute`), araçta DENENMEDİ: Pano'nun kendi rotası başlayınca göstergeye
 * haritayı getirir, rota bitince aracın göstergesini geri verir. Vitese bakmaz. Açılış, araç yeniden açıldığındaki koşulları
 * arar ([ClusterMap.startWhenSafe]). Başka uygulamaların (Maps, Yandex, Waze) rotası sayılmaz: Pano'nun haritası onların yolunu çizemez.
 */
object ClusterRoute {
    private const val TAG = "ClusterRoute"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val rule = Rule()
    private var started = false

    /** Ana iş parçacığından, [ClusterMap.resume]'dan sonra çağrılmalı. */
    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        scope.launch {
            combine(snapshotFlow { Settings.state.value.clusterMapOnRoute }, PanoNav.state, ClusterMap.status) { on, nav, map ->
                Triple(on, routeOf(nav?.phase), map.phase)
            }.collect { (on, route, _) ->
                // Durum, işlem anında yeniden okunur: araya giren elle açma/kapama kaçmasın.
                when (rule.next(on, route, ClusterMap.status.value.phase, ClusterMap.openedForRoute)) {
                    Action.Open -> { Log.i(TAG, "rota başladı, harita açılıyor"); ClusterMap.startWhenSafe(app) }
                    Action.Close -> { Log.i(TAG, "rota bitti, harita kapanıyor"); ClusterMap.stop("Rota bitti") }
                    Action.None -> Unit
                }
            }
        }
    }

    internal enum class Route { None, Choosing, Active }
    internal enum class Action { None, Open, Close }

    /** Varış ekranı rotadan sayılır; rota önizlemesi (yeni hedef seçimi) haritayı ne açar ne kapatır. */
    internal fun routeOf(phase: NavPhase?): Route = when (phase) {
        null -> Route.None
        NavPhase.Preview -> Route.Choosing
        NavPhase.Active, NavPhase.Arrived -> Route.Active
    }

    /**
     * Rota başına en çok bir kez açar: kullanıcı, güvenlik ya da hata kapattıysa aynı rotada yeniden açılmaz.
     * Yalnızca kendi açtığını kapatır; elle açılmış harita rota bitince de kalır.
     */
    internal class Rule {
        private var handled = false

        /** [ours]: açık haritayı rota açtı. Yeniden denemede durum bir an Off göründüğü için burada değil, [ClusterMap]'te tutulur. */
        fun next(on: Boolean, route: Route, map: ClusterMap.Phase, ours: Boolean): Action {
            val open = map != ClusterMap.Phase.Off && map != ClusterMap.Phase.Closing
            return when (route) {
                Route.Choosing -> Action.None
                Route.None -> {
                    handled = false
                    if (open && ours) Action.Close else Action.None
                }
                Route.Active -> when {
                    !on || handled || map == ClusterMap.Phase.Closing -> Action.None
                    else -> {
                        handled = true
                        if (open) Action.None else Action.Open
                    }
                }
            }
        }
    }
}
