package com.example

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BiometricConfirmationPolicyTest {
  @Test
  fun `biometric confirmation requires Android Q or newer`() {
    assertFalse(biometricConfirmationCanProceed(apiLevel = 28, biometricAvailable = true))
    assertTrue(biometricConfirmationCanProceed(apiLevel = 29, biometricAvailable = true))
  }

  @Test
  fun `biometric confirmation fails closed when hardware or enrollment is unavailable`() {
    assertFalse(biometricConfirmationCanProceed(apiLevel = 29, biometricAvailable = false))
    assertFalse(biometricConfirmationCanProceed(apiLevel = 36, biometricAvailable = false))
  }
}
