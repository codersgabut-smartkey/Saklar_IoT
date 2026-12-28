#include "../SmartSwitch_Sarama_v2.3.0/fw_logic.h"
#include <assert.h>
#include <stdio.h>
#include <string.h>

static void test_trim_and_control_chars() {
  char s1[] = "  \tSarama_IoT\r\n ";
  trimCString(s1);
  assert(strcmp(s1, "Sarama_IoT") == 0);

  char s2[] = "   \t\r\n";
  trimCString(s2);
  assert(strcmp(s2, "") == 0);

  assert(!containsControlChar("MyHomeWiFi-2.4G"));
  assert(containsControlChar("Bad\nSSID"));
  assert(containsControlChar("Bad\rToken"));
  assert(containsControlChar("Ctrl\x01Char"));
}

static void test_constant_time_equals() {
  assert(constantTimeEquals("secret123", "secret123"));
  assert(!constantTimeEquals("secret123", "secret124"));
  assert(!constantTimeEquals("secret123", "secret12"));
  assert(!constantTimeEquals("", "a"));
  assert(constantTimeEquals("", ""));
  assert(!constantTimeEquals(nullptr, "a"));
}

static void test_md5_and_json_sanitize() {
  assert(isValidHexMd5("0123456789abcdefABCDEF0123456789"));
  assert(!isValidHexMd5("0123456789abcdef")); // too short
  assert(!isValidHexMd5("0123456789abcdefABCDEF012345678g")); // non-hex 'g'
  assert(!isValidHexMd5(nullptr));

  char out[64];
  sanitizeJsonInto("Err \"bad\" \\path\r\nok", out, sizeof(out));
  assert(strcmp(out, "Err bad pathok") == 0);
}

static void test_two_step_armer_and_rollover() {
  TwoStepArmer armer;
  // 1st press arms
  assert(!armer.armOrConfirm(1000, 5000));
  // 2nd press within 5s confirms
  assert(armer.armOrConfirm(4500, 5000));
  // Next press must re-arm
  assert(!armer.armOrConfirm(4600, 5000));
  // Expired after window -> re-arms instead of confirming
  assert(!armer.armOrConfirm(10000, 5000));

  // uint32_t millis() wraparound (49-day rollover)
  TwoStepArmer wrap;
  assert(!wrap.armOrConfirm(0xFFFFFF00U, 5000));
  assert(wrap.armOrConfirm(0x00000500U, 5000)); // elapsed = 0x600 (1536 ms < 5000)
}

static void test_blynk_pulse_gate() {
  BlynkPulseGate gate;
  assert(!gate.trigger(0, 100, 350));
  assert(gate.trigger(1, 200, 350));        // rising edge triggers
  assert(!gate.trigger(1, 300, 350));       // within 350ms cooldown -> suppressed
  assert(gate.trigger(1, 600, 350));        // after 350ms -> triggers
  assert(!gate.trigger(0, 650, 350));       // low resets gate
  assert(gate.trigger(1, 700, 350));        // immediate rising edge triggers
}

static void test_auth_rate_limiter_and_rollover() {
  AuthRateLimiter limiter;
  uint32_t t = 0xFFFFFF00U;
  for (int i = 0; i < 4; i++) {
    assert(!limiter.isLocked(t));
    limiter.recordFailure(t, 5, 30000);
  }
  assert(!limiter.isLocked(t));
  // 5th failure locks for 30s across uint32_t rollover
  limiter.recordFailure(t, 5, 30000);
  assert(limiter.isLocked(t + 1000U));      // wrapped past 0, still locked
  assert(limiter.isLocked(t + 29999U));     // still locked
  assert(!limiter.isLocked(t + 30000U));    // unlocked after 30s

  // Success resets failure counter
  limiter.recordFailure(1000, 5, 30000);
  limiter.recordFailure(1100, 5, 30000);
  limiter.recordSuccess();
  assert(limiter.failedAttempts == 0);
  assert(!limiter.isLocked(1200));
}

static void test_spsc_ring_buffer_wraparound_and_flood() {
  SpscByteRingBuffer<8> rb; // usable capacity = 7 bytes
  const uint8_t msg1[] = { 'A', 'B', 'C', 'D', 'E' };
  assert(rb.pushBlock(msg1, sizeof(msg1)) == 5);

  char c = 0;
  assert(rb.pop(c) && c == 'A');
  assert(rb.pop(c) && c == 'B');

  // Push 10 bytes when only 4 slots free -> drops excess safely (anti-flood)
  const uint8_t flood[] = { '1', '2', '3', '4', '5', '6', '7', '8', '9', '0' };
  assert(rb.pushBlock(flood, sizeof(flood)) == 4);

  // Drain all 7 bytes in FIFO order
  const char expected[] = "CDE1234";
  for (size_t i = 0; i < 7; i++) {
    assert(rb.pop(c) && c == expected[i]);
  }
  assert(!rb.pop(c));
}

static void test_timezone_and_schedule_validation() {
  char posix[20], label[16];
  formatTimezoneStrings(420, posix, sizeof(posix), label, sizeof(label));
  assert(strcmp(posix, "WIB-7") == 0 && strcmp(label, "WIB") == 0);

  formatTimezoneStrings(480, posix, sizeof(posix), label, sizeof(label));
  assert(strcmp(posix, "WITA-8") == 0 && strcmp(label, "WITA") == 0);

  formatTimezoneStrings(540, posix, sizeof(posix), label, sizeof(label));
  assert(strcmp(posix, "WIT-9") == 0 && strcmp(label, "WIT") == 0);

  formatTimezoneStrings(0, posix, sizeof(posix), label, sizeof(label));
  assert(strcmp(posix, "UTC0") == 0 && strcmp(label, "UTC") == 0);

  formatTimezoneStrings(330, posix, sizeof(posix), label, sizeof(label));
  assert(strcmp(posix, "UTC-5:30") == 0 && strcmp(label, "UTC+5:30") == 0);

  formatTimezoneStrings(-300, posix, sizeof(posix), label, sizeof(label));
  assert(strcmp(posix, "UTC+5") == 0 && strcmp(label, "UTC-5") == 0);

  assert(isValidScheduleTuple(0, 8, 18, 30, 127));
  assert(isValidScheduleTuple(7, 8, 23, 59, 0));
  assert(!isValidScheduleTuple(-1, 8, 18, 0, 127));
  assert(!isValidScheduleTuple(8, 8, 18, 0, 127));
  assert(!isValidScheduleTuple(0, 8, 24, 0, 127));
  assert(!isValidScheduleTuple(0, 8, 18, 60, 127));
  assert(!isValidScheduleTuple(0, 8, 18, 0, 128));
}

int main() {
  test_trim_and_control_chars();
  test_constant_time_equals();
  test_md5_and_json_sanitize();
  test_two_step_armer_and_rollover();
  test_blynk_pulse_gate();
  test_auth_rate_limiter_and_rollover();
  test_spsc_ring_buffer_wraparound_and_flood();
  test_timezone_and_schedule_validation();
  printf("[PASS] All ESP32 firmware native logic unit tests passed!\n");
  return 0;
}
