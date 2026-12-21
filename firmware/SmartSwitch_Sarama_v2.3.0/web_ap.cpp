#include "web_ap.h"
#include "config.h"
#include "relay_ctrl.h"
#include "net_blynk.h"
#include <WiFi.h>
#include <WebServer.h>
#include <esp_task_wdt.h>

static WebServer server(80);
static String cachedScanJson = "[]";
static uint32_t lastScanCompleteMs = 0;
static const uint32_t SCAN_CACHE_TTL_MS = 10000;

static void buildScanJson(int count) {
  String j = "[";
  if (count > 0) {
    j.reserve(count * 24 + 8);
    for (int i = 0; i < count; i++) {
      String s = WiFi.SSID(i);
      if (s.length() == 0) continue;
      s.replace("\\", "\\\\");
      s.replace("\"", "\\\"");
      if (j.length() > 1) j += ",";
      j += "\"" + s + "\"";
    }
    WiFi.scanDelete();
  }
  j += "]";
  cachedScanJson = j;
  lastScanCompleteMs = millis();
}

static void pollAsyncScan() {
  int status = WiFi.scanComplete();
  if (status >= 0) {
    buildScanJson(status);
  }
}

static void startAsyncScanIfIdle() {
  int status = WiFi.scanComplete();
  if (status == WIFI_SCAN_RUNNING) return;
  if (status >= 0) {
    buildScanJson(status);
    return;
  }
  WiFi.scanNetworks(true /* async */);
}

static const char PAGE_HTML[] PROGMEM = R"rawliteral(
<!DOCTYPE html>
<html lang="id">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>SAKLAR PINTAR – Setup</title>
<style>
:root{
  --brand:#1e40af; --brand-soft:rgba(30,64,175,0.18); --bg:#f8fafc;
  --card:#ffffff; --text:#0f172a; --muted:#64748b; --border:#c7d2fe;
}
@media (prefers-color-scheme: dark){
  :root{ --bg:#020617; --card:#0f172a; --text:#e5e7eb; --muted:#94a3b8; --border:#1e293b; }
}
*{box-sizing:border-box; transition: all 0.25s ease;}
body{ margin:0; font-family:system-ui,-apple-system,sans-serif; background:var(--bg); color:var(--text); }
.container{ min-height:100vh; display:flex; align-items:center; justify-content:center; padding:20px; }
.card{ width:100%; max-width:440px; background:var(--card); border-radius:24px; padding:35px; box-shadow:0 25px 50px -12px rgba(0,0,0,0.2); }
.brand{ display:flex; align-items:center; gap:14px; margin-bottom:30px; }
.logo{ width:54px; height:54px; border-radius:16px; background:linear-gradient(135deg,var(--brand),#2563eb); color:#fff; display:flex; align-items:center; justify-content:center; font-weight:800; font-size:22px; }
.brand-text h1{ font-size:20px; margin:0; }
.brand-text span{ font-size:13px; color:var(--muted); }
.form-group{ margin-bottom:18px; }
label{ display:block; font-size:13px; margin-bottom:8px; color:var(--muted); font-weight:500; }
input, select{ width:100%; padding:14px; font-size:14px; border-radius:12px; border:1px solid var(--border); background:var(--bg); color:var(--text); }
input:focus, select:focus{ outline:none; border-color:var(--brand); box-shadow:0 0 0 3px var(--brand-soft); }
.password-wrap{ position:relative; }
.toggle-pass{ position:absolute; right:14px; top:50%; transform:translateY(-50%); font-size:11px; font-weight:700; color:var(--brand); cursor:pointer; letter-spacing:1px; user-select:none; }
button{ width:100%; padding:16px; margin-top:10px; font-size:15px; font-weight:700; border:none; border-radius:14px; background:linear-gradient(135deg,var(--brand),#3b82f6); color:#fff; cursor:pointer; box-shadow:0 10px 15px -3px rgba(37,99,235,0.3); }
button:disabled{ background:#94a3b8; cursor:not-allowed; box-shadow:none; }
.footer{ margin-top:25px; text-align:center; font-size:12px; color:var(--muted); line-height:1.6; }
.hidden { display: none; }
.success-icon { font-size: 50px; color: #10b981; margin-bottom: 20px; text-align: center; }
</style>
</head>
<body>
<div class="container">
  <div class="card" id="mainCard">
    <div id="setupForm">
      <div class="brand">
        <div class="logo">AN</div>
        <div class="brand-text"><h1>SAKLAR PINTAR</h1><span>SARAMA TECHNO</span></div>
      </div>
      <form id="wifiForm" method="POST" action="/save">
        <div class="form-group">
          <label>Pilih WiFi SSID</label>
          <select id="ssid" name="ssid" required><option value="" disabled selected>Memuat WiFi...</option></select>
        </div>
        <div class="form-group password-wrap">
          <label>Kata Sandi Wi-Fi</label>
          <input id="pass" type="password" name="pass" placeholder="Masukkan kata sandi Wi-Fi">
          <span class="toggle-pass" onclick="togglePass()">LIHAT</span>
        </div>
        <div class="form-group">
          <label>Token Autentikasi Blynk</label>
          <input name="token" placeholder="Masukkan token Blynk" required minlength="20" maxlength="40">
        </div>
        <button type="submit" id="btnSave">SIMPAN & RESTART</button>
      </form>
    </div>
    <div id="successMsg" class="hidden" style="text-align:center;">
      <div class="success-icon">✓</div>
      <h2 style="margin:0 0 10px 0;">Konfigurasi Disimpan</h2>
      <p style="color:var(--muted); font-size:14px; line-height:1.5;">Perangkat sedang melakukan restart.<br>Silakan hubungkan kembali HP Anda ke jaringan WiFi utama Anda.</p>
    </div>
    <div class="footer">Firmware v%FW_VERSION%<br><strong>Created by AHMAD NURDIN</strong> © 2026</div>
  </div>
</div>
<script>
function togglePass(){
  const p = document.getElementById("pass");
  p.type = p.type === "password" ? "text" : "password";
}

document.getElementById('wifiForm').onsubmit = function(){
  const btn = document.getElementById('btnSave');
  btn.disabled = true;
  btn.textContent = 'Memproses...';
  setTimeout(() => {
    document.getElementById('setupForm').classList.add('hidden');
    document.getElementById('successMsg').classList.remove('hidden');
  }, 250);
};

fetch('/scan')
  .then(r => r.json())
  .then(list => {
    const ssid = document.getElementById('ssid');
    ssid.innerHTML = '';
    if (!list.length) {
      const opt = document.createElement('option');
      opt.value = '';
      opt.disabled = true;
      opt.selected = true;
      opt.textContent = 'Tidak ada WiFi ditemukan';
      ssid.appendChild(opt);
      return;
    }
    list.forEach(n => {
      const o = document.createElement('option');
      o.value = n;
      o.textContent = n;
      ssid.appendChild(o);
    });
  })
  .catch(() => {
    const ssid = document.getElementById('ssid');
    ssid.innerHTML = '<option value="" disabled selected>Gagal scan WiFi</option>';
  });
</script>
</body>
</html>
)rawliteral";

void startAP() {
  WiFi.mode(WIFI_AP_STA);
  String apPass = factoryPref.getString("ap_pass", "");
  if (apPass.length() == 0) {
    apPass = pref.getString("ap_pass", AP_SETUP_PASS);
  }
  apPass.trim();
  String chipHex = getUniqueChipHex();
  String apSsid = getUniqueApSsid();

  if (apPass.length() >= 8) {
    WiFi.softAP(apSsid.c_str(), apPass.c_str());
    Serial.printf("AP Mode aktif (WPA2): SSID %s | Chip: %s (192.168.4.1)\n", apSsid.c_str(), chipHex.c_str());
  } else {
    WiFi.softAP(apSsid.c_str());
    Serial.printf("AP Mode aktif (TERBUKA): SSID %s | Chip: %s (192.168.4.1)\n", apSsid.c_str(), chipHex.c_str());
    Serial.println("[WARN] Set AP_SETUP_PASS (config.h) atau NVS key \"ap_pass\" >= 8 karakter untuk unit produksi.");
  }

  server.on("/", HTTP_GET, []() {
    String html = FPSTR(PAGE_HTML);
    html.replace("%FW_VERSION%", FW_VERSION);
    server.send(200, "text/html", html);
  });

  server.on("/scan", HTTP_GET, []() {
    pollAsyncScan();

    uint32_t now = millis();
    bool cacheFresh = (lastScanCompleteMs > 0) && ((now - lastScanCompleteMs) < SCAN_CACHE_TTL_MS);
    if (!cacheFresh) {
      startAsyncScanIfIdle();
      // Keep physical switches, BOOT button, LED, and WDT alive while waiting for async scan
      uint32_t waitStart = millis();
      while (WiFi.scanComplete() == WIFI_SCAN_RUNNING && (millis() - waitStart) < 5000) {
        esp_task_wdt_reset();
        readSwitch();
        processSeq();
        handleBoot();
        ledTask();
        delay(10);
        yield();
      }
      pollAsyncScan();
    }

    server.send(200, "application/json", cachedScanJson);
  });

  server.on("/save", HTTP_POST, []() {
    String newSsid = server.arg("ssid");
    String newPass = server.arg("pass");
    String newToken = server.arg("token");
    newSsid.trim();
    newToken.trim();

    if (newSsid.length() == 0 || newSsid.length() > 32) {
      server.send(400, "text/plain", "SSID wajib diisi (maks 32 karakter)");
      return;
    }
    if (newPass.length() > 64) {
      server.send(400, "text/plain", "Password WiFi maksimal 64 karakter");
      return;
    }
    if (newToken.length() < 20 || newToken.length() > 40) {
      server.send(400, "text/plain", "Blynk Token harus 20-40 karakter");
      return;
    }

    pref.putString("ssid", newSsid);
    pref.putString("pass", newPass);
    pref.putString("token", newToken);
    pref.putBool("cfg", true);

    server.send(200, "text/plain", "OK");
    server.client().flush();
    delay(400);
    ESP.restart();
  });

  server.begin();
  // Kick off first background scan so /scan returns fast without stalling switches
  WiFi.scanNetworks(true /* async */);
}

void handleAPClient() {
  pollAsyncScan();
  server.handleClient();
}
