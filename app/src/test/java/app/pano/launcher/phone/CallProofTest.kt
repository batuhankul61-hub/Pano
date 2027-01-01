package app.pano.launcher.phone

import app.pano.launcher.phone.CallHub.Action
import app.pano.launcher.phone.CallProof.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallProofTest {
    private val p = CallProof()

    @Test fun `cevap görüşme başlayınca kanıtlanır`() {
        p.ask(Action.Answer, 0)
        assertNull(p.check(CallPhase.Incoming, 500))
        assertEquals(Action.Answer to Result.Worked, p.check(CallPhase.Active, 1_500))
        assertNull(p.check(CallPhase.Active, 1_600))
    }

    @Test fun `hâlâ çalıyorsa cevap işe yaramamıştır`() {
        p.ask(Action.Answer, 0)
        assertEquals(Action.Answer to Result.Failed, p.check(CallPhase.Incoming, CallProof.WAIT_MS))
    }

    @Test fun `cevaplarken arama biterse karar yok`() {
        p.ask(Action.Answer, 0)
        assertNull(p.check(CallPhase.Ended, 300))
        assertNull(p.check(CallPhase.Incoming, 9_000))
    }

    @Test fun `kapatma ve reddetme arama bitince kanıtlanır`() {
        p.ask(Action.HangUp, 0)
        assertNull(p.check(CallPhase.Active, 900))
        assertEquals(Action.HangUp to Result.Worked, p.check(CallPhase.Ended, 1_000))
        p.ask(Action.Reject, 2_000)
        assertEquals(Action.Reject to Result.Worked, p.check(null, 2_400))
    }

    @Test fun `kapanmayan görüşme başarısızdır`() {
        p.ask(Action.HangUp, 0)
        assertEquals(Action.HangUp to Result.Failed, p.check(CallPhase.Active, CallProof.WAIT_MS + 100))
    }

    @Test fun `eylem yoksa karar yok`() = assertNull(p.check(CallPhase.Active, 0))
}
