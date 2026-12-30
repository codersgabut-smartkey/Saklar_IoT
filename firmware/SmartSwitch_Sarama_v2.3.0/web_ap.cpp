#include "web_ap.h"
#include "bt_ctrl.h"
#include "config.h"
#include "relay_ctrl.h"
#include <WiFi.h>
#include <DNSServer.h>

static DNSServer dnsServer;
static bool dnsRunning = false;
static String cachedScanJson = "[]";
static uint32_t lastScanCompleteMs = 0;
static const uint32_t SCAN_CACHE_TTL_MS = 10000;

static uint32_t apLastActivityMs = 0;
static bool apHasSavedFallbackConfig = false;

static void touchApActivity() {
  apLastActivityMs = millis();
}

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
        <p id="errMsg" class="hidden" style="color:#ef4444; font-size:13px; margin:0 0 8px 0;"></p>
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

document.getElementById('wifiForm').onsubmit = function(e){
  e.preventDefault();
  const form = e.target;
  const btn = document.getElementById('btnSave');
  const errEl = document.getElementById('errMsg');
  errEl.classList.add('hidden');
  btn.disabled = true;
  btn.textContent = 'Memproses...';

  const body = new URLSearchParams(new FormData(form));
  fetch('/save', { method: 'POST', body: body })
    .then(async res => {
      if (res.ok) {
        document.getElementById('setupForm').classList.add('hidden');
        document.getElementById('successMsg').classList.remove('hidden');
      } else {
        const msg = await res.text();
        errEl.textContent = msg || 'Gagal menyimpan konfigurasi';
        errEl.classList.remove('hidden');
        btn.disabled = false;
        btn.textContent = 'SIMPAN & RESTART';
      }
    })
    .catch(() => {
      document.getElementById('setupForm').classList.add('hidden');
      document.getElementById('successMsg').classList.remove('hidden');
    });
};

function loadWifiList(retry){
  fetch('/scan')
    .then(r => r.json())
    .then(list => {
      const ssid = document.getElementById('ssid');
      if (!list.length && retry > 0) {
        setTimeout(() => loadWifiList(retry - 1), 1500);
        return;
      }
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
}
loadWifiList(3);
</script>
</body>
</html>
)rawliteral";

static void sendSetupPage() {
  touchApActivity();
  String html = FPSTR(PAGE_HTML);
  html.replace("%FW_VERSION%", FW_VERSION);
  httpServer.send(200, "text/html", html);
}

void startAP() {
  WiFi.mode(WIFI_AP_STA);
  WiFi.persistent(false);
  // WiFi modem-sleep & TX power limit untuk stabilitas coexistence bersama radio BLE
  WiFi.setSleep(true);
  WiFi.setTxPower(WIFI_POWER_17dBm);
  char apPass[65];
  size_t apPassLen = getFactoryOrSysString("ap_pass", AP_SETUP_PASS, apPass, sizeof(apPass));
  const char* chipHex = getUniqueChipHex();
  const char* apSsid = getUniqueApSsid();

  char prevSsid[33] = "";
  char prevTok[41] = "";
  pref.getString("ssid", prevSsid, sizeof(prevSsid));
  pref.getString("token", prevTok, sizeof(prevTok));
  trimCString(prevSsid);
  trimCString(prevTok);
  apHasSavedFallbackConfig = (prevSsid[0] != '\0' && prevTok[0] != '\0');
  touchApActivity();

  if (apPassLen >= 8) {
    WiFi.softAP(apSsid, apPass);
    Serial.printf("AP Mode aktif (WPA2): SSID %s | Chip: %s (192.168.4.1)\n", apSsid, chipHex);
  } else {
#if PRODUCTION_SECURITY_MODE
    char fallbackPass[20];
    snprintf(fallbackPass, sizeof(fallbackPass), "SRM-%s-SET", chipHex);
    WiFi.softAP(apSsid, fallbackPass);
    Serial.printf("AP Mode aktif (WPA2 Fallback Produksi): SSID %s | Chip: %s (192.168.4.1)\n", apSsid, chipHex);
#else
    WiFi.softAP(apSsid);
    Serial.printf("AP Mode aktif (TERBUKA): SSID %s | Chip: %s (192.168.4.1)\n", apSsid, chipHex);
    Serial.println("[WARN] Set AP_SETUP_PASS (config.h) atau NVS key \"ap_pass\" >= 8 karakter untuk unit produksi.");
#endif
  }

  // Captive Portal DNS: arahkan semua domain ke 192.168.4.1 agar halaman setup otomatis pop-up
  dnsRunning = dnsServer.start(53, "*", WiFi.softAPIP());

  httpServer.on("/", HTTP_GET, sendSetupPage);

  httpServer.on("/scan", HTTP_GET, []() {
    touchApActivity();
    pollAsyncScan();

    // Non-blocking: mulai scan async di latar belakang tanpa busy-wait memblokir saklar fisik
    uint32_t now = millis();
    bool cacheFresh = (lastScanCompleteMs > 0) && ((now - lastScanCompleteMs) < SCAN_CACHE_TTL_MS);
    if (!cacheFresh) {
      startAsyncScanIfIdle();
    }
    httpServer.send(200, "application/json", cachedScanJson);
  });

  httpServer.on("/save", HTTP_POST, []() {
    touchApActivity();
    char newSsid[34];
    char newPass[66];
    char newToken[42];
    strlcpy(newSsid, httpServer.arg("ssid").c_str(), sizeof(newSsid));
    strlcpy(newPass, httpServer.arg("pass").c_str(), sizeof(newPass));
    strlcpy(newToken, httpServer.arg("token").c_str(), sizeof(newToken));
    trimCString(newSsid);
    trimCString(newToken);

    size_t ssidLen = strlen(newSsid);
    size_t passLen = strlen(newPass);
    size_t tokenLen = strlen(newToken);

    if (ssidLen == 0 || ssidLen > 32 || containsControlChar(newSsid)) {
      httpServer.send(400, "text/plain", "SSID wajib diisi (1-32 karakter valid)");
      return;
    }
    if (passLen > 64) {
      httpServer.send(400, "text/plain", "Password WiFi maksimal 64 karakter");
      return;
    }
    if (tokenLen < 20 || tokenLen > 40 || containsControlChar(newToken)) {
      httpServer.send(400, "text/plain", "Blynk Token harus 20-40 karakter valid");
      return;
    }

    pref.putString("ssid", newSsid);
    pref.putString("pass", newPass);
    pref.putString("token", newToken);
    pref.putBool("cfg", true);

    httpServer.send(200, "text/plain", "OK");
    httpServer.client().flush();
    scheduleDeviceRestart(400);
  });

  // Redirect probe captive portal (Android /generate_204, iOS /hotspot-detect.html, dll.)
  httpServer.onNotFound([]() {
    httpServer.sendHeader("Location", "http://192.168.4.1/", true);
    httpServer.send(302, "text/plain", "");
  });

  httpServer.begin();
  WiFi.scanNetworks(true /* async */);
}

void handleAPClient() {
  if (dnsRunning) {
    dnsServer.processNextRequest();
  }
  pollAsyncScan();
  httpServer.handleClient();

  if (isBtClientConnected()) {
    touchApActivity();
  }

  // Auto-exit AP jika tidak ada aktivitas selama 15 menit dan konfigurasi lama masih tersimpan
  if (apHasSavedFallbackConfig && (millis() - apLastActivityMs) >= AP_AUTO_EXIT_TIMEOUT_MS) {
    Serial.println("[AP] 15 menit idle dengan konfigurasi tersimpan -> kembali ke mode normal...");
    apHasSavedFallbackConfig = false;
    pref.putBool("cfg", true);
    scheduleDeviceRestart(300);
  }
}
