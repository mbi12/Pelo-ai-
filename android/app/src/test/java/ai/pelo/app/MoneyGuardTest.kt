package ai.pelo.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyGuardTest {

    @Test fun bankingAppAlwaysNeedsConfirmation() {
        assertTrue(MoneyGuard.mustConfirm(MoneyGuard.Screen("bw.co.fnb", "Welcome")))
    }

    @Test fun normalScreenRunsFree() {
        assertFalse(MoneyGuard.mustConfirm(MoneyGuard.Screen("com.whatsapp", "Chats")))
    }

    @Test fun paymentButtonIsCaught() {
        assertTrue(MoneyGuard.mustConfirm(MoneyGuard.Screen("com.shop.app", "Checkout — Pay Now")))
    }

    @Test fun pulaAmountIsCaught() {
        assertTrue(MoneyGuard.mustConfirm(MoneyGuard.Screen("com.browser", "Total P 250.00")))
        assertTrue(MoneyGuard.mustConfirm(MoneyGuard.Screen("com.browser", "pay P1,200")))
    }

    @Test fun plainPDoesNotTrigger() {
        assertFalse(MoneyGuard.mustConfirm(MoneyGuard.Screen("com.browser", "The letter P is in this sentence")))
    }

    @Test fun nullPackageIsSafe() {
        assertFalse(MoneyGuard.mustConfirm(MoneyGuard.Screen(null, "Home screen")))
    }
}
