# 01_ANDROID_BRAIN — MuseHub Studio Native Android (`v1.2.0`)

- **Application ID**: `id.gayuh.musehub.studio`
- **Versi Rilis**: `versionCode = 120`, `versionName = "1.2.0"`
- **Target SDK**: `compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`
- **Eksekutor Utama**: Akun developer utama (**Gayuh**)
- **Catatan Rekonstruksi & Tanda Tangan**:
  - Kunci rilis permanen (`musehub-release.p12`, RSA 2048-bit, SHA-256 `f72accd25c699f8bf278e86f6a2e3b8481be0d866b3bfc595dfd951b88580469`) disimpan terpisah dari snapshot ini demi keamanan.
  - Seluruh modul inti (`MainActivity.kt`, `MuseDestinationRouter.kt`, `MuseRepository.kt`, `MuseWebProfilePool.kt`, `LiveCommsArenaScreen.kt`, `ObsidianVectorVaultScreen.kt`, `ObsidianKnowledgeGraphTab.kt`, `MissionCoordinationScreen.kt`) berasal langsung dari build `v1.2.0`, sedangkan modul pendukung telah direkonstruksi dan diverifikasi lulus `gradle :app:testDebugUnitTest :app:assembleRelease`.

---

## 1. Struktur Paket & Modul Utama (`id.gayuh.musehub.studio`)

- **`webview/MuseWebProfilePool.kt`**:
  - Mengelola pool hingga 5 `WebView` aktif secara bersamaan dengan isolasi profil Chromium asli melalui `androidx.webkit.ProfileStore` dan `WebViewCompat.setProfile(webView, profileName)`.
  - Setiap kontainer (`CTR-01`, `CTR-02`, ...) dipetakan ke profil terisolasi (`CTR_01`, `CTR_02`, ...) sehingga cookie, localStorage, dan sesi login `muse.ai` / `accountscenter.meta.com` tidak saling bertabrakan.
  - Menyediakan `injectTextIntoChat()`, `pullLatestOutputFromChat()`, serta `sendAndAwaitLiveWebViewTurn()` untuk estafet otomatis antar-akun.
- **`ui/screens/LiveCommsArenaScreen.kt` (Live Komunikasi Akun)**:
  - Panggung visual jaringan node akun (`CTR-01 ⇄ CTR-02`), pemilih mode mesin (`Live WebView muse.ai` vs `Estafet Cepat Studio`), pemilih putaran (`1–3 Putaran`), layar mini **Live WebView Peek**, serta linimasa percakapan bolak-balik.
- **`core/MuseVectorVaultEngine.kt` & `ui/screens/ObsidianVectorVaultScreen.kt` + `ObsidianKnowledgeGraphTab.kt`**:
  - Mesin vektor semantik lokal 128-dimensi L2-normalized (`embed128`, `cosineSimilarity`, `searchSemantic`) tanpa biaya API eksternal (`$0/bulan`).
  - Mendukung tautan `[[WikiLinks]]`, pencarian *backlinks* dua arah (`findBacklinks`), kanvas interaktif 2D Graf Pengetahuan Obsidian, editor **Global Memory**, dan injeksi paket Top-K RAG langsung ke tab `WebView` aktif.
- **`ui/screens/MissionCoordinationScreen.kt` (Koordinasi & Tugas)**:
  - **Radar Beban Kerja & Kuota Akun** (menampilkan status aktif, jeda, dan sisa *cooldown*).
  - **Papan Kanban Multi-Akun** (`todo` / `doing` / `review` / `done`) dengan tombol 1-ketuk untuk mengutus tugas + konteks RAG ke `WebView` pelaksana (`CTR-XX`) atau pemeriksa silang (`CTR-YY`).
  - **Rak Artefak Bersama** untuk menyematkan kode, kontrak API, dan keputusan final lintas akun.
- **`data/MuseRepository.kt` (Storage Lokal & Sync Client)**:
  - Menyimpan snapshot lokal secara atomik di `filesDir/musehub_workspace_v1.json`, mengelola PIN lokal berbasis `PBKDF2WithHmacSHA256` (60.000 iterasi), serta melakukan sinkronisasi dua arah dengan backend Web `https://musehub-studio.pages.dev` (`/api/auth/verify-pin`, `/api/muse/workspace-sync`, `/api/muse/bridge-turn`).
- **`ui/theme/MuseTokens.kt` & `ui/icons/MuseIcons.kt`**:
  - Sistem desain Apple HIG & Optical Liquid Glass (Light/Dark) dengan skala tipografi bulat 5 tingkat (`12, 14, 16, 18, 28 sp`) dan ikon vektor 24dp.

---

## 2. Skema JSON `/api/muse/workspace-sync` (Android `v1.2.0` ↔ Web `v5.3.5`)

### Payload `PUT /api/muse/workspace-sync` (Dikirim Android)
Android membungkus field baru `v1.2.0` ke dalam objek `sharedCortex` agar tetap kompatibel dengan skema Cloud KV Web `v5.3.5`:

```json
{
  "version": "5.3.5",
  "updatedAtMs": 1765450000000,
  "updatedAtIso": "2026-12-11T12:00:00Z",
  "syncNotesToCloud": false,
  "accounts": [
    {
      "id": "acc-...",
      "containerId": "CTR-01",
      "name": "Main Gayuh",
      "handle": "@main.gayuh",
      "email": "",
      "role": "Engineering Agent",
      "portalUrl": "https://muse.ai/",
      "accentColor": "blue",
      "avatarUrl": "",
      "status": "active",
      "systemPrompt": "",
      "memoryContext": "",
      "inheritGlobalDna": true,
      "subscribedCapsuleIds": [],
      "quickPrompts": [],
      "messages": [],
      "lastActiveAt": "Baru saja",
      "cooldownUntilMs": 0,
      "cooldownReason": ""
    }
  ],
  "bridges": [],
  "sharedCortex": {
    "globalDna": "...",
    "projectCapsules": [],
    "episodicBus": [],
    "obsidianNodes": [
      {
        "id": "obs-...",
        "title": "Judul Node",
        "content": "Isi + [[WikiLink]]",
        "scope": "GLOBAL | SHARED_MUSE | ACCOUNT",
        "sourceContainerId": "GLOBAL | CTR-01",
        "tags": ["arsitektur"],
        "wikiLinks": ["WikiLink"],
        "pinned": true,
        "updatedAt": "11 Dec 19:00"
      }
    ],
    "coordinationTasks": [
      {
        "id": "tsk-...",
        "title": "Judul Tugas",
        "brief": "Spesifikasi",
        "assignedContainerId": "CTR-01",
        "reviewerContainerId": "CTR-02",
        "status": "todo | doing | review | done",
        "priority": "normal | high",
        "resultSummary": "",
        "updatedAt": "11 Dec 19:00"
      }
    ],
    "sharedArtifacts": [
      {
        "id": "art-...",
        "title": "Judul Artefak",
        "kind": "Keputusan | Arsitektur | Kode | Prompt",
        "sourceContainerId": "CTR-01",
        "content": "...",
        "updatedAt": "11 Dec 19:00"
      }
    ],
    "liveCommsTurns": [
      {
        "id": "turn-...",
        "roundNumber": 1,
        "engineLabel": "Live muse.ai | Studio Relay",
        "fromContainerId": "CTR-01",
        "fromName": "Main Gayuh",
        "fromHandle": "@main.gayuh",
        "toContainerId": "CTR-02",
        "toName": "R&D",
        "toHandle": "@r.d",
        "content": "...",
        "timestamp": "19:00"
      }
    ]
  },
  "promptTemplates": [],
  "operatorNotes": []
}
```

### Parsing `GET /api/muse/workspace-sync` (Diterima Android)
`MuseRepository.parseCompatibleWorkspaceJson()` membaca `obsidianNodes`, `coordinationTasks`, `sharedArtifacts`, dan `liveCommsTurns` baik dari **top-level JSON** maupun dari dalam **`sharedCortex`**, serta melakukan *fallback* ke data lokal (`ifEmpty`) agar pembaruan dari Web `v5.3.5` tidak menghapus data khusus Android.

---

## 3. Daftar Selector DOM `muse.ai` pada Live WebView Relay & Status Kestabilannya

Seluruh injeksi dan ekstraksi DOM berada di `MuseWebProfilePool.kt`:

1. **Kotak Input Chat (`buildInjectScript`)**:
   - Selector berurutan:
     1. `textarea:not([readonly]):not([disabled])`
     2. `[contenteditable='true']`
     3. `div[role='textbox']`
   - Memakai `HTMLTextAreaElement.prototype.value` / `HTMLInputElement.prototype.value` setter + `InputEvent("input")` agar state React di `muse.ai` ikut ter-update.
   - **Status**: Stabil pada komposer React standar, tetapi rentan jika `muse.ai` mengganti komposer menjadi editor terenkapsulasi (Shadow DOM) atau memblokir event sintetis non-trusted.
2. **Tombol Kirim (`buildInjectScript` & `CLICK_SEND_FALLBACK_JS`)**:
   - Selector berurutan:
     1. `button[type='submit']:not([disabled])`
     2. `button[aria-label*='Send' i]:not([disabled])`
     3. `button[aria-label*='Kirim' i]:not([disabled])`
     4. Fallback `KeyboardEvent("keydown", { key: "Enter", keyCode: 13 })`
   - **Status**: Cukup stabil, namun bila `muse.ai` memakai ikon tombol tanpa `type="submit"` atau tanpa `aria-label` berbahasa Inggris/Indonesia, fallback Enter menjadi penentu.
3. **Ekstraksi Balasan Terbaru (`EXTRACT_LATEST_MESSAGE_JS`)**:
   - Selector:
     `[data-message-author-role='assistant'], .prose, article, [class*='markdown'], [class*='assistant'], [class*='response']`
   - Diambil node terakhir dengan panjang teks >= 20 karakter, dipotong maksimal 5.600 karakter terakhir (`slice(-5600)`).
   - **Status**: Heuristik generik. Saat streaming berlangsung, `sendAndAwaitLiveWebViewTurn()` melakukan polling setiap 1,4 detik (maksimal 32 tick / ~45 detik) dan menunggu 2 kali pembacaan identik berturut-turut (*stabilization*). Rentan menangkap elemen UI lain yang kebetulan memakai kelas `.prose` atau `article` bila struktur halaman `muse.ai` berubah.

---

## 4. Bug, Limitasi Saat Ini, & Roadmap `v1.3.0`

### Bug & Limitasi Saat Ini
1. **Ketergantungan Selector DOM Generik**: Perubahan struktur CSS/DOM di `muse.ai` dapat membuat auto-submit atau pembacaan balasan *Live Relay* meleset.
2. **Batas Pool WebView Aktif (`maxLiveWebViews = 5`)**: Jika akun lebih dari 5, kontainer terlama di-evict dari memori RAM (sesi login tetap aman di `ProfileStore`, hanya perlu reload halaman saat dibuka lagi).
3. **Sinkronisasi Cloud Belum Real-Time Push**: Sinkronisasi Cloud KV masih dipicu saat ada aksi simpan lokal (`persist`) atau tarik manual; belum ada WebSocket/SSE antar-perangkat.
4. **Layar `MultiSessionWorkspaceScreen` 2-Panel di HP**: Mode `2P` baru menyimpan preferensi `layoutMode`, tampilan di layar HP sempit masih memfokuskan 1 panel aktif per waktu agar nyaman dibaca.

### Target Pengembangan `v1.3.0`
- **Adaptive DOM Inspector & Selector Fallback**: Mendeteksi tombol kirim berdasarkan posisi relatif terhadap `textarea`/`textbox` (parent form/sibling button) serta menandai pesan terakhir berbasis `MutationObserver` untuk akurasi streaming 100%.
- **Ekspor/Impor Vault Obsidian `.md` Asli**: Menyimpan dan membaca folder catatan Markdown + `[[WikiLinks]]` via Android Storage Access Framework (SAF).
- **Kunci Workspace & Biometrik**: Menambahkan opsi *BiometricPrompt* (sidik jari/wajah) di samping PIN lokal PBKDF2.
- **Integrasi Monorepo & GitHub Actions CI**: Menyimpan source Android secara permanen di repo Git agar build APK `v1.3.0+` dapat diautomasi dan tidak bergantung pada `/tmp`.
