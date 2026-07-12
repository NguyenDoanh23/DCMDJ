# DCMDJ — Roadmap Tasks (Post-MVP) — Chi tiết kỹ thuật

**Trạng thái hiện tại (đã pass):**
- ✅ Build thành công
- ✅ AudioEngine (Oboe) khởi động
- ✅ MediaStore scan + load track từ thiết bị
- ✅ Decode MP3/WAV/FLAC (dr_libs)
- ✅ Audio playback có âm thanh
- ✅ UI layout hoàn chỉnh (waveform mock, deck controls, mixer)
- ✅ Room DB + WorkManager
- ✅ SAF Add Track

**Fixes gần đây (Sprint 0 — Stabilization):**
- ✅ **Waveform scroll mượt 60fps**: Fix position polling chạy trên `Dispatchers.Main` (vsync-aligned) thay vì default dispatcher → tránh scheduling jitter
- ✅ **Atomic position updates**: Đọc cả 2 deck position trước rồi emit cùng lúc → tránh recompose lẻ giữa Deck A và B
- ✅ **Stable windowMs**: Cache `windowMs` bằng `remember(bpm)` → chỉ thay đổi khi BPM thực sự thay đổi, không nhảy mỗi frame
- ✅ **Drag seek chính xác**: Thay `detectHorizontalDragGestures` bằng `awaitEachGesture` + `horizontalDrag` + `rememberUpdatedState` → drag realtime, không bị drift
- ✅ **Waveform offset fix**: Khi `positionMs = 0`, waveform bắt đầu từ thanh giữa (không từ cạnh trái) → phần trước track là đen, phần track bắt đầu từ playhead
- ✅ **BPM pipeline fix**: BPM từ analysis được lưu vào `waveform_cache` DB → merge vào Library list khi load → hiển thị ngay
- ✅ **Pitch fader + SYNC kết nối**: `AudioEngine.setBpm()` gọi sau analysis → native `mOriginalBpm` set → sync/pitch hoạt động
- ✅ **Xóa nhạc**: Nút ✕ trong Library → confirm dialog → xóa khỏi DB + list
`
---

## NHÓM G — Vertical Waveform Mode (Nút WAVE)

### Task G.1 — Waveform dọc (sóng chạy dưới lên) + Section Panel overlay

**Mục tiêu:** Khi nhấn nút WAVE, giao diện chuyển sang vertical waveform mode:
- Sóng nhạc chạy từ **dưới lên trên** (thay vì trái sang phải)
- Deck A bên trái, Deck B bên phải (cạnh nhau)
- Playhead ngang cố định ở giữa chiều cao
- Khi mở section panel (nút ⊞ MIXER trên track header):
  - Deck A mở → panel hiển thị bên **TRÁI**, waveform bên phải
  - Deck B mở → panel hiển thị bên **PHẢI**, waveform bên trái
  - Cả 2 mở → panel A trái + panel B phải, waveform ở giữa (thu nhỏ)

**Tham khảo từ ảnh WeDJ:**

**Ảnh 1 — Vertical waveform (không mở panel):**
```
┌─────────────────────┬─────────────────────┐
│                     │                     │
│   ── ── ── ──      │      ── ── ── ──   │
│      "1 Beats"     │     "1 Beats"       │
│   ◄◄ playhead ►► ──┼── ◄◄ playhead ►► ──│  ← playhead ngang
│      ◆             │         ◆           │
│   ▓▓▓▓▓▓▓▓▓       │      ▓▓▓▓▓▓▓▓▓     │  ← waveform bars
│   ▓▓▓▓▓▓▓▓▓       │      ▓▓▓▓▓▓▓▓▓     │    (ngang, amplitude)
│   ▓▓▓▓▓▓▓▓▓       │      ▓▓▓▓▓▓▓▓▓     │
│   "INTRO"          │      "INTRO"        │
│                     │                     │
│   Deck A            │      Deck B         │
│   (scroll ↑)       │      (scroll ↑)     │
└─────────────────────┴─────────────────────┘
```
- Waveform bars vẽ **ngang** (amplitude trái-phải), thời gian chạy **dưới lên trên**
- Beat grid = đường **ngang** (thay vì dọc)
- Playhead = đường **ngang trắng** cố định ở giữa chiều cao

**Ảnh 2 — Deck A mở section panel (panel trái, waveform phải):**
```
┌──────────────────────┬─────────────────────┐
│ ┌──────┬──────────┐ │                     │
│ │MIXER✓│ HOT CUE  │ │   Vertical          │
│ ├──────┼──────────┤ │   Waveform           │
│ │AUTO  │ MANUAL   │ │   (Deck A + B)       │
│ │LOOP  │ LOOP     │ │                     │
│ ├──────┼──────────┤ │   Playhead ngang     │
│ │COMBO │ PAD FX   │ │                     │
│ │FX    │          │ │                     │
│ ├──────┼──────────┤ │                     │
│ │SAMPLER│Panel Close⊗│                     │
│ └──────┴──────────┘ │                     │
└──────────────────────┴─────────────────────┘
```

**Ảnh 3 — Cả 2 deck mở MIXER (panel A trái + panel B phải):**
```
┌──────────────────┬────────┬──────────────────┐
│  ┌─ CLOSE ⊗ ─┐  │        │  ┌─ CLOSE ⊗ ─┐  │
│  │ 1          │  │Vertical│  │ 2          │  │
│  │ CH   LOW   │  │Waveform│  │ CH   LOW   │  │
│  │FADER MID HI│  │(nhỏ)  │  │FADER MID HI│  │
│  │ TRIM       │  │        │  │ TRIM       │  │
│  │ ○  ○ ○ ○ ○│  │        │  │ ○  ○ ○ ○ ○│  │
│  │ │  │ │ │ │ │  │        │  │ │  │ │ │ │ │  │
│  │ ○  ○ ○ ○  │  │        │  │ ○  ○ ○ ○  │  │
│  └────────────┘  │        │  └────────────┘  │
└──────────────────┴────────┴──────────────────┘
```
- Panel 1 (Deck A): viền xám, số "1" góc trên trái, nút CLOSE ⊗ góc trên phải
- Panel 2 (Deck B): viền cyan, số "2" góc trên trái, nút CLOSE ⊗ góc trên phải
- Mixer faders: CH FADER, LOW, MID, HI, TRIM — track tím, thumb tròn đen viền trắng

**Đặc điểm kỹ thuật:**

1. **Waveform dọc (scroll dưới lên):**
   - Bars vẽ ngang (từ center ra 2 bên theo amplitude)
   - Thời gian chạy từ dưới lên trên (future ở dưới, past ở trên)
   - Beat grid = đường ngang mỏng
   - Playhead = đường ngang trắng cố định ở giữa chiều cao
   - Deck A bên trái, Deck B bên phải, divider dọc ở giữa

2. **Section panel trigger:**
   - Dùng nút ⊞ MIXER trên track header (đã có `onToggleSection`)
   - Deck A mở → panel slide từ trái
   - Deck B mở → panel slide từ phải
   - Cả 2 mở → 2 panel + waveform giữa

3. **Section panel content:**
   - Grid 4×2 chọn section (MIXER/HOT CUE/AUTO LOOP/MANUAL LOOP/COMBO FX/PAD FX/SAMPLER/Panel Close)
   - Khi chọn section → content hiển thị bên dưới grid
   - MIXER content: 5 faders dọc (CH FADER, LOW, MID, HI, TRIM) — track tím, thumb tròn

4. **Mixer panel (vertical mode):**
   - Số deck ("1" hoặc "2") ở góc trên trái
   - Nút "CLOSE ⊗" ở góc trên phải
   - 5 faders: CH FADER, LOW, MID, HI, TRIM
   - Track tím (purple), thumb tròn đen viền trắng
   - Viền panel: xám cho Deck A, cyan cho Deck B

**Files cần tạo/sửa:**
- `ui/components/VerticalSectionPanel.kt` — grid 4×2 + section content
- `ui/components/VerticalMixerPanel.kt` — mixer 5 faders (CH/LOW/MID/HI/TRIM) style tím
- `ui/components/WeDJMainWaveformArea.kt` — `WeDJVerticalWaveform` vẽ dọc (scroll dưới lên)
- `ui/screen/DJMainScreen.kt` — layout vertical mode với side panels
- `ui/components/AutoLoopPanel.kt` — buttons 1/4, 1/2, 1, 2, 4, 8, 16
- `ui/components/ManualLoopPanel.kt` — buttons IN, OUT, EXIT, HALVE, DOUBLE

**Tiêu chí hoàn thành:**
- Nhấn WAVE → waveform chuyển sang dọc (sóng chạy dưới lên)
- Bars vẽ ngang, beat grid ngang, playhead ngang
- Nhấn ⊞ MIXER (Deck A header) → panel mở bên trái
- Nhấn ⊞ MIXER (Deck B header) → panel mở bên phải
- Cả 2 mở → 2 panel + waveform giữa (như ảnh 3)
- MIXER panel: 5 faders tím, thumb tròn, viền deck color
- Panel Close → đóng panel, waveform mở rộng lại
- Nhấn WAVE lần nữa → quay lại horizontal mode

---

## NHÓM H — BPM / Tempo / Sync Pipeline (Critical Fixes)

### Task H.1 — Fix BPM detection half-time (69 thay vì 138)

**Mục tiêu:** BPM detection phải trả về tempo đúng — không bị chia đôi (half-time) hoặc nhân đôi (double-time).

**Vấn đề hiện tại:**
- Track remix 138 BPM → detector trả về 69 BPM (half-time)
- Tốc độ phát vẫn đúng (1x) nhưng BPM hiển thị sai → beat grid sai → sync sai
- Nguyên nhân: `BpmDetector.cpp` dùng autocorrelation cơ bản, không có half/double time resolution

**Tham khảo từ các app DJ chuyên nghiệp:**

**Rekordbox / WeDJ:**
- Sau khi detect BPM, kiểm tra: nếu BPM < 80 → thử BPM×2, nếu BPM > 170 → thử BPM/2
- Cross-correlate onset envelope với pulse train ở cả BPM gốc và BPM×2 → chọn cái có correlation cao hơn
- Range chuẩn cho EDM: 100–160 BPM. Ngoài range → normalize

**Mixxx:**
- Dùng "tempo prior" — Gaussian weight centered tại 120 BPM (log-domain)
- Peaks trong autocorrelation ở lag tương ứng 60–180 BPM được ưu tiên
- Nếu peak mạnh nhất ở 69 BPM nhưng peak ở 138 BPM cũng đáng kể → chọn 138

**Essentia:**
- Multi-band onset detection → weighted autocorrelation
- Half/double resolution: so sánh energy tại BPM/2 và BPM×2 với BPM gốc
- Nếu energy tại BPM×2 > 70% energy tại BPM → chọn BPM×2

**Thuật toán fix cho DCMDJ:**
```cpp
float BpmDetector::resolveHalfDouble(float rawBpm, const float* onsetEnvelope, int envLen) {
    // Normalize về range 70–180 BPM
    float candidates[3] = { rawBpm, rawBpm * 2.f, rawBpm / 2.f };
    float bestBpm = rawBpm;
    float bestScore = 0.f;
    
    for (float candidate : candidates) {
        if (candidate < 70.f || candidate > 180.f) continue;
        
        // Cross-correlate onset envelope với ideal pulse train tại candidate BPM
        float score = crossCorrelateWithPulseTrain(onsetEnvelope, envLen, candidate);
        if (score > bestScore) {
            bestScore = score;
            bestBpm = candidate;
        }
    }
    
    // Fallback: nếu tất cả candidates ngoài range, force normalize
    if (bestBpm < 70.f) bestBpm *= 2.f;
    if (bestBpm > 180.f) bestBpm /= 2.f;
    
    return bestBpm;
}
```

**Checklist:**
- [ ] **Half/double resolution**: Sau khi detect raw BPM, test cả BPM×2 và BPM/2
- [ ] **Pulse train cross-correlation**: Implement `crossCorrelateWithPulseTrain()` trong `BpmDetector.cpp`
- [ ] **Tempo range normalization**: Force output vào range 70–180 BPM (EDM standard)
- [ ] **Tempo prior weighting**: Gaussian prior centered 120 BPM trong autocorrelation
- [ ] **Test cases**: 
  - Track 138 BPM → phải detect 138 (không phải 69)
  - Track 128 BPM → phải detect 128 (không phải 64 hoặc 256)
  - Track 90 BPM hip-hop → phải detect 90 (không phải 180)
  - Track 174 DnB → phải detect 174 (không phải 87)
- [ ] **Re-analyze existing tracks**: Khi fix xong, cần invalidate cache cũ (xóa `waveform_cache` entries có BPM < 70 hoặc > 180)

**Files cần sửa:**
- `cpp/dsp/BpmDetector.cpp` — thêm `resolveHalfDouble()`, thêm tempo prior
- `cpp/dsp/BpmDetector.h` — declare helper methods
- `data/analyzer/TrackAnalyzer.kt` — (optional) Kotlin-side validation: nếu BPM < 70 → ×2

**Tiêu chí hoàn thành:**
- Track 138 BPM remix → detect đúng 138 (không phải 69)
- Track 128 BPM house → detect đúng 128
- Accuracy < 1 BPM error trên 80% test tracks trong range 90–174 BPM
- Không false positive half/double time

---

### Task H.2 — BPM hiển thị trong Library

**Mục tiêu:** BPM hiển thị đúng trong Library list cho tất cả track đã được analyze.

**Vấn đề hiện tại:**
- `MediaStoreScanner` set `bpm = 0f` cho tất cả track (MediaStore không lưu BPM)
- `mergeWithAnalyzedData()` query `waveform_cache.bpm` — nhưng track chỉ có BPM sau khi load vào deck lần đầu (trigger analysis)
- Track chưa từng load vào deck → chưa analyze → BPM = 0 → Library hiển thị `"--"`

**Tham khảo từ các app DJ:**

**Rekordbox:**
- Analyze TẤT CẢ tracks khi import vào library (background job)
- BPM hiển thị ngay trong library list sau khi analyze xong
- User không cần load vào deck để biết BPM

**Mixxx:**
- Analyze on-demand khi load vào deck HOẶC batch analyze từ library
- Có nút "Analyze" trong library → analyze tất cả tracks chưa có BPM

**Serato:**
- Auto-analyze khi first play hoặc khi drag vào deck
- Library hiển thị BPM sau khi analyze xong

**Giải pháp cho DCMDJ:**

**Option A — Background pre-analysis (recommended):**
```
App start → scan library → for each track without BPM in waveform_cache:
  → Launch background coroutine (low priority)
  → analyzeTrack(trackId, filePath) — chỉ detect BPM, không cần full waveform
  → Save BPM vào waveform_cache
  → Update library list UI
```

**Option B — Quick BPM-only analysis:**
```
Tạo AnalysisEngine.detectBpmOnly(filePath) — chỉ decode + BPM detect
  → Nhanh hơn full analysis (skip waveform colors, skip key detection)
  → ~500ms per track thay vì 2-3s
  → Chạy background cho tất cả tracks khi app idle
```

**Checklist:**
- [ ] **Background BPM scan**: Khi `loadLibrary()` xong, launch background job analyze BPM cho tracks chưa có
- [ ] **Quick BPM mode**: Tạo `AnalysisEngine.detectBpmOnly(filePath)` — decode + BPM only, skip waveform
- [ ] **Progressive update**: Mỗi khi 1 track analyze xong → update `_library` StateFlow → UI refresh
- [ ] **Rate limiting**: Analyze tối đa 2 tracks song song, delay 100ms giữa mỗi track (tránh lag UI)
- [ ] **Cancel on exit**: Cancel background job khi user thoát app
- [ ] **Skip analyzed**: Tracks đã có BPM trong `waveform_cache` → skip
- [ ] **Error handling**: Nếu decode fail → set BPM = 0, không retry liên tục

**Files cần sửa:**
- `ui/viewmodel/DJViewModel.kt` — thêm `backgroundAnalyzeBpm()` sau `loadLibrary()`
- `data/analyzer/TrackAnalyzer.kt` — thêm `analyzeBpmOnly(trackId, filePath)` (lightweight)
- `audio/AnalysisEngine.kt` — (optional) thêm `detectBpmOnly()` JNI nếu muốn skip waveform
- `data/repository/TrackRepository.kt` — thêm `saveBpmOnly(trackId, bpm)`

**Tiêu chí hoàn thành:**
- Mở Library → tracks đã analyze trước hiển thị BPM ngay (từ DB cache)
- Tracks chưa analyze → BPM hiển thị `"--"` ban đầu, sau 1-5s tự update thành số thật
- Không lag UI khi background analysis đang chạy
- Đóng/mở app → BPM vẫn hiển thị (persisted trong DB)

---

### Task H.3 — Pitch fader kết nối waveform + beat grid

**Mục tiêu:** Thanh pitch fader (tăng/giảm BPM) phải:
1. Thay đổi tốc độ phát thật sự (đã fix)
2. Cập nhật BPM display realtime (đã fix)
3. **Waveform beat grid phải thay đổi mật độ** — tăng BPM → beat lines dày hơn, giảm BPM → beat lines thưa hơn

**Vấn đề hiện tại:**
- Pitch fader thay đổi `mPlaybackRate` trong native → tốc độ phát thay đổi ✅
- BPM display update ✅
- **Beat grid trên waveform KHÔNG thay đổi** — vẫn dùng `windowMs = 64 * 60000 / bpm` nhưng `bpm` ở đây là `deckState.bpm` (đã update) → thực ra windowMs đã thay đổi → beat grid density đã thay đổi tự động

**Kiểm tra lại:** Nếu `windowMs` dùng `deckState.bpm` (đã update khi pitch thay đổi) thì beat grid density đã đúng. Vấn đề có thể là `remember(bpm)` cache windowMs → không update khi bpm thay đổi do pitch.

**Tham khảo từ các app DJ:**

**Rekordbox / WeDJ:**
- Pitch fader thay đổi playback rate → waveform scroll nhanh/chậm hơn
- Beat grid lines giữ nguyên vị trí tuyệt đối (ms) nhưng vì waveform scroll nhanh hơn → beat lines đi qua playhead nhanh hơn → visual density tăng
- Window size (bao nhiêu ms visible) KHÔNG thay đổi theo pitch — chỉ scroll speed thay đổi
- Kết quả: khi tăng pitch → beats đi qua nhanh hơn → trông dày hơn (tự nhiên)

**Mixxx:**
- Waveform scroll speed = playback rate × base scroll speed
- Beat grid overlay tính từ absolute time → khi scroll nhanh hơn, beats appear closer together
- Zoom level (beats visible) có thể cố định hoặc theo BPM

**Traktor:**
- "Beats" zoom mode: hiển thị cố định N beats trên màn hình
- Khi pitch tăng → mỗi beat ngắn hơn (ms) → window (ms) nhỏ hơn → waveform zoom in tự động

**Giải pháp cho DCMDJ:**

Hiện tại `windowMs = 64 * 60000 / bpm` — khi `bpm` tăng (pitch up), `windowMs` giảm → zoom in → beat lines trông dày hơn. Đây là hành vi ĐÚNG (giống Traktor "beats" mode).

Vấn đề: `remember(bpm)` trong `BitmapWaveformView` cache `windowMs` — nếu `bpm` thay đổi liên tục (drag pitch fader) thì `remember` sẽ recompute mỗi frame (vì key thay đổi). Cần verify:
- `remember(bpm)` recompute khi `bpm` thay đổi → ✅ đúng behavior
- Nhưng nếu `bpm` thay đổi mỗi frame (drag liên tục) → windowMs nhảy mỗi frame → waveform zoom in/out liên tục → có thể gây giật

**Fix:** Smooth transition khi windowMs thay đổi — dùng `animateFloatAsState` thay vì instant jump.

**Checklist:**
- [ ] **Verify beat grid density**: Khi pitch +8% → beat lines phải trông dày hơn (closer together)
- [ ] **Smooth windowMs transition**: Dùng `animateFloatAsState(windowMs)` để tránh jump đột ngột khi drag pitch
- [ ] **Scroll speed match**: Waveform scroll speed phải khớp với playback rate — nếu pitch +8% → scroll 8% nhanh hơn
- [ ] **Beat grid alignment**: Beat grid lines phải khớp với audio beats sau khi thay đổi pitch
- [ ] **Visual test**: Drag pitch fader lên → beat lines dày hơn, drag xuống → thưa hơn (smooth, không giật)

**Files cần sửa:**
- `ui/render/WaveformRenderer.kt` — verify `windowMs` update khi `bpm` thay đổi, thêm smooth transition
- `ui/components/WeDJMainWaveformArea.kt` — verify `BpmPitchColumn` drag → `onPitch` → `deckState.bpm` update → waveform recompose

**Tiêu chí hoàn thành:**
- Drag pitch fader lên → BPM tăng + beat lines dày hơn + tốc độ phát nhanh hơn (3 thứ đồng bộ)
- Drag pitch fader xuống → BPM giảm + beat lines thưa hơn + tốc độ phát chậm hơn
- Transition mượt, không giật khi drag liên tục
- Beat grid vẫn khớp với audio beats sau khi thay đổi pitch

---

### Task H.4 — SYNC liên kết đúng với Tempo (giữ BPM khi tắt sync)

**Mục tiêu:** Nút SYNC phải hoạt động đúng như các app DJ chuyên nghiệp:
1. Bật SYNC → match BPM + align phase
2. Tắt SYNC → **giữ nguyên BPM đã sync** (không reset về BPM gốc)
3. Pitch fader phản ánh đúng mức pitch sau sync

**Vấn đề hiện tại:**
- Bật SYNC → match BPM ✅
- Tắt SYNC → **reset BPM về gốc + pitch về 0%** ← SAI

**Tham khảo từ các app DJ:**

**Rekordbox / WeDJ:**
- SYNC ON: match BPM của master deck, pitch fader tự động di chuyển đến vị trí tương ứng
- SYNC OFF: **giữ nguyên BPM hiện tại**, pitch fader giữ nguyên vị trí
- User phải tự kéo pitch fader về 0 nếu muốn restore BPM gốc
- Lý do: DJ muốn tắt sync nhưng giữ tempo đã match để mix tiếp

**Traktor:**
- SYNC lock: continuous phase + tempo sync
- Tắt SYNC: tempo giữ nguyên, chỉ tắt phase correction
- Pitch fader reflect đúng offset so với BPM gốc

**Mixxx:**
- SYNC button = one-shot sync (match BPM + phase một lần)
- Sau khi sync: BPM giữ nguyên, pitch fader reflect offset
- Không có "sync lock" mode (chỉ one-shot)

**Serato:**
- Simple sync: one-shot BPM + phase match
- Smart sync: continuous sync (giống Traktor)
- Tắt sync: giữ tempo, tắt phase correction

**Giải pháp cho DCMDJ (theo Rekordbox model):**

```kotlin
fun syncA() {
    val currentState = _deckA.value
    
    if (currentState.syncState == SyncState.SYNCED) {
        // TẮT SYNC — giữ nguyên BPM hiện tại, chỉ tắt sync state
        // KHÔNG reset pitch, KHÔNG reset BPM
        _deckA.update { it.copy(syncState = SyncState.OFF) }
        return
    }
    
    // BẬT SYNC — match BPM của deck B
    val masterBpm = _deckB.value.bpm.takeIf { it > 0f } ?: return
    val baseBpm = currentState.track?.bpm?.takeIf { it > 0f } ?: return
    
    // Tính pitch percent tương ứng với BPM mới
    val newPitchPercent = ((masterBpm / baseBpm) - 1f) * 100f
    
    AudioEngine.syncToBpm(0, masterBpm)
    _deckA.update { it.copy(
        syncState = SyncState.SYNCED,
        bpm = masterBpm,
        pitchPercent = newPitchPercent.coerceIn(-8f, 8f)
    ) }
    
    // Phase alignment...
}
```

**Key insight:** Khi SYNC bật, `pitchPercent` phải được tính từ `(syncedBpm / originalBpm - 1) × 100`. Khi SYNC tắt, giữ nguyên `pitchPercent` và `bpm` — user tự kéo pitch fader nếu muốn thay đổi.

**Checklist:**
- [ ] **SYNC ON**: Match BPM + tính pitchPercent tương ứng + phase align
- [ ] **SYNC OFF**: Chỉ set `syncState = OFF`, KHÔNG thay đổi bpm/pitchPercent
- [ ] **Pitch fader reflect sync**: Sau khi sync, pitch fader thumb di chuyển đến vị trí đúng (ví dụ: sync từ 128→138 → pitch = +7.8%)
- [ ] **Pitch fader override sync**: Nếu user kéo pitch fader khi SYNC đang bật → tắt SYNC tự động (user override)
- [ ] **Out-of-range handling**: Nếu sync cần pitch > ±8% → sync BPM nhưng clamp pitch fader ở ±8%, hiển thị warning
- [ ] **Visual**: SYNC button sáng cyan khi ON, xám khi OFF
- [ ] **Pitch fader position**: Thumb phải ở đúng vị trí sau sync (không phải ở 0)

**Files cần sửa:**
- `ui/viewmodel/DJViewModel.kt` — rewrite `syncA()` và `syncB()` theo logic mới
- `ui/components/WeDJMainWaveformArea.kt` — verify pitch fader thumb position reflect `pitchPercent`
- `ui/components/WeDJBottomControls.kt` — SYNC button visual state

**Tiêu chí hoàn thành:**
- Deck A (128 BPM) + Deck B (138 BPM) → SYNC A → Deck A BPM = 138, pitch = +7.8%
- Tắt SYNC → Deck A vẫn giữ 138 BPM, pitch vẫn +7.8%
- Kéo pitch fader về 0 → BPM trở về 128 (manual restore)
- Pitch fader thumb ở đúng vị trí sau sync (không ở giữa)
- Kéo pitch fader khi SYNC đang bật → SYNC tự động tắt

---

### Thứ tự thực hiện NHÓM H

```
1. H.1 — Fix half-time BPM (critical, ảnh hưởng tất cả features khác)
2. H.4 — SYNC logic đúng (phụ thuộc H.1 cho BPM chính xác)
3. H.3 — Pitch fader + waveform (phụ thuộc H.4 cho pitch state đúng)
4. H.2 — BPM Library (independent, có thể làm song song)
```

---

## NHÓM I — Recording, Zoom, CUE

### Task I.1 — Nút Ghi âm ở TopBar + lưu file WAV vào thiết bị + hiển thị trong REC tab

**Mục tiêu:** Nút ghi âm trên TopBar ghi lại output mix (Deck A + B) thành file WAV, khi kết thúc file xuất hiện trong tab REC của Library, có thể lưu vào thiết bị.

**Tham khảo từ các app DJ:**

**Rekordbox / WeDJ:**
- Nút REC trên toolbar — tap bắt đầu ghi, tap lại dừng
- Ghi output stereo mix (sau crossfader + EQ + FX)
- File lưu dạng WAV 44.1kHz 16-bit hoặc AAC
- Hiển thị trong tab "REC" của library — có thể play lại, rename, share, delete
- Timer hiển thị thời gian đang ghi (mm:ss)
- LED đỏ nhấp nháy khi đang ghi

**Traktor:**
- Record button trên mixer section
- Ghi WAV hoặc AIFF
- File tự động đặt tên theo timestamp
- Có thể export ra folder tùy chọn

**Mixxx:**
- Record button trên toolbar
- Ghi WAV/FLAC/OGG/MP3
- Output path configurable trong settings
- Hiển thị file size + duration realtime

**Vấn đề hiện tại:**
- `AudioEngine.startRecording(path)` / `stopRecording()` đã có JNI binding ✅
- `Mixer.cpp` đã có recording logic (ghi output buffer vào file) ✅
- `DJViewModel.toggleRecording()` đã có ✅
- `RecordState` model đã có (isRecording, durationMs, outputPath) ✅
- `WeDJTopBar` đã có nút record ✅
- **Missing**: File ghi xong không xuất hiện trong REC tab
- **Missing**: REC tab chỉ là placeholder (timer giả)
- **Missing**: Không lưu vào MediaStore (không thấy trong Files app)
- **Missing**: Không có danh sách recordings đã ghi

**Implementation plan:**

```
1. Recording flow:
   User tap REC button (TopBar)
   → DJViewModel.toggleRecording()
   → AudioEngine.startRecording("/storage/emulated/0/Music/DCMDJ/rec_<timestamp>.wav")
   → Mixer::startRecording() ghi output buffer vào WAV file
   → UI: nút REC sáng đỏ, timer chạy
   
   User tap REC lần nữa
   → AudioEngine.stopRecording()
   → Mixer::stopRecording() đóng file
   → Thêm file vào danh sách recordings
   → Scan MediaStore để file hiện trong Files app
   → UI: nút REC tắt, file xuất hiện trong REC tab

2. REC tab hiển thị:
   - Danh sách recordings (title = timestamp, duration, file size)
   - Tap → play recording (load vào deck A hoặc B)
   - Long press → menu: Rename / Delete / Share
   - Nút "Save to device" → copy vào Music/DCMDJ/ + scan MediaStore
```

**Checklist:**
- [ ] **Output path**: Ghi vào `context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)/DCMDJ/` (không cần permission)
- [ ] **File naming**: `DCMDJ_Mix_yyyy-MM-dd_HH-mm-ss.wav`
- [ ] **Recording list**: `RecordingEntity` trong Room DB (id, fileName, path, durationMs, createdAt, fileSizeBytes)
- [ ] **REC tab real**: Thay placeholder bằng `LazyColumn` hiển thị recordings từ DB
- [ ] **Timer realtime**: Khi đang ghi, update `durationMs` mỗi 1s trong ViewModel
- [ ] **MediaStore scan**: Sau khi ghi xong, `MediaScannerConnection.scanFile()` để file hiện trong Files/Music app
- [ ] **Save to device**: Copy file từ app-private dir sang `Music/DCMDJ/` (public) + scan MediaStore
- [ ] **Delete recording**: Xóa file + xóa DB entry
- [ ] **Play recording**: Load file WAV vào deck (reuse `loadTrackToDeck`)
- [ ] **TopBar indicator**: Khi đang ghi → icon REC nhấp nháy đỏ + hiển thị timer "●REC 2:35"
- [ ] **Storage permission**: Android 10+ không cần permission cho `getExternalFilesDir`, nhưng cần cho public Music folder

**Files cần tạo/sửa:**
- `data/local/RecordingEntity.kt` — tạo mới (Room entity)
- `data/local/TrackDao.kt` — thêm recording queries
- `ui/components/LibraryPanel.kt` — rewrite `RecTab()` với real recording list
- `ui/viewmodel/DJViewModel.kt` — fix `toggleRecording()`, thêm recording list management
- `ui/components/WeDJTopBar.kt` — recording indicator (timer + blinking dot)
- `data/local/AppDatabase.kt` — thêm `RecordingEntity` vào entities, bump version

**Tiêu chí hoàn thành:**
- Tap REC → ghi bắt đầu, icon đỏ nhấp nháy, timer chạy
- Tap REC lần nữa → ghi dừng, file WAV xuất hiện trong REC tab
- REC tab hiển thị: tên file, duration, ngày ghi
- Tap recording → load vào deck để play lại
- File có thể tìm thấy trong Files app (sau MediaStore scan)

---

### Task I.2 — Nút mũi tên cạnh BPM = Zoom waveform (không phải tăng/giảm BPM)

**Mục tiêu:** Nút ▼ (dropdown arrow) cạnh BPM box trong `BpmPitchColumn` mở menu zoom waveform, KHÔNG phải để thay đổi BPM. Phần tăng/giảm BPM là thanh Pitch fader bên dưới.

**Tham khảo từ các app DJ:**

**Rekordbox / WeDJ:**
- Nút ▼ cạnh BPM → mở dropdown chọn zoom level: "1 Beat", "2 Beats", "4 Beats", "8 Beats", "16 Beats"
- Zoom level = bao nhiêu beats hiển thị trên waveform
- Mặc định: "4 Beats" (hiển thị 4 nhịp trên nửa màn hình)
- Thay đổi zoom → `windowMs` thay đổi → waveform zoom in/out

**Traktor:**
- Zoom buttons (+/-) trên waveform area
- Zoom levels: 1, 2, 4, 8, 16, 32, 64 beats

**Mixxx:**
- Scroll wheel trên waveform → zoom in/out
- Zoom level hiển thị ở góc (e.g., "4x")

**Vấn đề hiện tại:**
- Nút ▼ trong `BpmPitchColumn` hiện tại không có chức năng (chỉ là text tĩnh)
- `WeDJMainWaveformArea` đã có `onZoomA/B` callbacks ✅
- `DJViewModel.setZoomA/B()` đã có ✅
- `DeckState.zoomLevel` đã có ✅
- **Missing**: Nút ▼ chưa kết nối với zoom
- **Missing**: Không có dropdown menu chọn zoom level
- **Missing**: `windowMs` trong `BitmapWaveformView` chưa dùng `zoomLevel`

**Zoom level mapping:**
```
zoomLevel 1.0 = 64 beats visible (default, wide view)
zoomLevel 2.0 = 32 beats visible
zoomLevel 4.0 = 16 beats visible
zoomLevel 8.0 = 8 beats visible
zoomLevel 16.0 = 4 beats visible (close-up)
zoomLevel 32.0 = 2 beats visible (very close)
zoomLevel 64.0 = 1 beat visible (maximum zoom)

windowMs = (beatsVisible * 60000 / bpm)
beatsVisible = 64 / zoomLevel
```

**Hoặc đơn giản hơn (dropdown options):**
```
"1 Beat"   → zoomLevel = 64.0
"2 Beats"  → zoomLevel = 32.0
"4 Beats"  → zoomLevel = 16.0
"8 Beats"  → zoomLevel = 8.0
"16 Beats" → zoomLevel = 4.0
"32 Beats" → zoomLevel = 2.0
"64 Beats" → zoomLevel = 1.0 (default)
```

**Checklist:**
- [ ] **Dropdown menu**: Tap ▼ → hiển thị popup menu với zoom options (1/2/4/8/16/32/64 Beats)
- [ ] **Zoom state**: Chọn option → update `DeckState.zoomLevel` → `windowMs` thay đổi
- [ ] **WaveformRenderer integration**: `windowMs = (64f / zoomLevel) * 60000f / bpm`
- [ ] **"X Beats" label**: Hiển thị zoom level hiện tại trên waveform (đã có text "1 Beats" — cần update dynamic)
- [ ] **Pinch-to-zoom**: (Optional) Pinch gesture trên waveform → thay đổi zoom level
- [ ] **Zoom per deck**: Mỗi deck có zoom level riêng (đã có `zoomLevel` trong `DeckState`)
- [ ] **Smooth zoom transition**: Khi thay đổi zoom → animate windowMs (không jump đột ngột)

**Files cần sửa:**
- `ui/components/WeDJMainWaveformArea.kt` — nút ▼ mở dropdown, truyền `onZoom` callback
- `ui/render/WaveformRenderer.kt` — `windowMs` tính từ `zoomLevel` thay vì fixed 64 beats
- `ui/screen/DJMainScreen.kt` — verify `onZoomA/B` đã kết nối

**Tiêu chí hoàn thành:**
- Tap ▼ cạnh BPM → dropdown hiện ra với options zoom
- Chọn "4 Beats" → waveform zoom in, chỉ hiển thị 4 beats
- Chọn "64 Beats" → waveform zoom out, hiển thị 64 beats (default)
- Label "X Beats" trên waveform update theo zoom level
- Pitch fader vẫn là nơi duy nhất để thay đổi BPM/tempo

---

### Task I.3 — CUE button hoạt động đúng (theo chuẩn Pioneer CDJ)

**Mục tiêu:** Nút CUE hoạt động đúng theo chuẩn Pioneer CDJ/XDJ — không chỉ set/jump cue mà còn có preview mode.

**Tham khảo từ các app DJ (Pioneer CDJ standard):**

**Pioneer CDJ / Rekordbox / WeDJ — CUE behavior:**

1. **Khi track ĐANG DỪNG (paused):**
   - Tap CUE → **Set cue point** tại vị trí hiện tại
   - Cue point = vị trí mà track sẽ quay về khi nhấn CUE

2. **Khi track ĐANG PHÁT (playing):**
   - Tap CUE → **Jump về cue point + pause** (dừng tại cue)
   - Track dừng ngay tại cue point, sẵn sàng play lại

3. **Giữ CUE (hold/press & hold):**
   - **Preview mode**: Track play từ cue point trong khi giữ nút
   - Thả CUE → track quay về cue point + pause
   - Dùng để preview đoạn nhạc từ cue mà không mất vị trí

4. **CUE → PLAY (stutter start):**
   - Giữ CUE (preview) → trong khi giữ, nhấn PLAY → track tiếp tục play từ vị trí hiện tại
   - Thả CUE → track vẫn play (không quay về cue)
   - Đây là kỹ thuật "stutter" phổ biến trong DJ

**Traktor:**
- CUE button = set cue khi paused, jump to cue khi playing
- Không có preview mode (khác Pioneer)

**Serato:**
- Giống Pioneer: tap = jump to cue + pause, hold = preview from cue

**Vấn đề hiện tại:**
```kotlin
fun cueA() {
    val state = _deckA.value
    if (!state.isPlaying) {
        AudioEngine.jumpToCue(0)      // Khi paused → jump to cue (ĐÚNG)
    } else {
        AudioEngine.setCue(0, state.positionMs)  // Khi playing → set cue (SAI!)
    }
    _deckA.update { it.copy(isCueActive = true) }
}
```

Logic hiện tại **ngược** với Pioneer standard:
- Khi playing → nên **jump to cue + pause** (không phải set cue)
- Khi paused → nên **set cue** tại vị trí hiện tại (không phải jump)

**Implementation plan (Pioneer CDJ standard):**

```kotlin
// Tap CUE
fun cueA() {
    val state = _deckA.value
    if (state.isPlaying) {
        // Đang phát → jump về cue point + pause
        AudioEngine.jumpToCue(0)
        AudioEngine.pause(0)
        _deckA.update { it.copy(isPlaying = false, isCueActive = true) }
    } else {
        // Đang dừng → set cue tại vị trí hiện tại
        AudioEngine.setCue(0, state.positionMs)
        _deckA.update { it.copy(isCueActive = true) }
    }
}

// Hold CUE (preview mode) — cần gesture detection
fun cueHoldStartA() {
    // Bắt đầu giữ CUE → jump to cue + play (preview)
    AudioEngine.jumpToCue(0)
    AudioEngine.play(0)
    _deckA.update { it.copy(isPlaying = true, isCueActive = true, isCuePreviewing = true) }
}

fun cueHoldEndA() {
    // Thả CUE → quay về cue + pause (trừ khi PLAY đã được nhấn)
    if (_deckA.value.isCuePreviewing) {
        AudioEngine.jumpToCue(0)
        AudioEngine.pause(0)
        _deckA.update { it.copy(isPlaying = false, isCuePreviewing = false) }
    }
}
```

**Checklist:**
- [ ] **Fix CUE logic**: Khi playing → jump to cue + pause. Khi paused → set cue.
- [ ] **Hold CUE preview**: Detect press & hold → play from cue. Release → jump back + pause.
- [ ] **Stutter start**: Hold CUE + tap PLAY → continue playing (cancel preview mode)
- [ ] **CUE point visual**: Marker trên waveform tại cue position (triangle/line)
- [ ] **CUE button state**: Sáng khi tại cue point, tối khi đã di chuyển khỏi cue
- [ ] **DeckState update**: Thêm `isCuePreviewing: Boolean` vào `DeckState`
- [ ] **Gesture detection**: `WeDJCueButton` cần detect tap vs long-press (pointerInput)
- [ ] **Native CUE position**: Verify `DeckPlayer::jumpToCue()` hoạt động đúng (jump + không auto-play)

**Files cần sửa:**
- `ui/viewmodel/DJViewModel.kt` — rewrite `cueA()`, `cueB()`, thêm `cueHoldStart/End`
- `ui/components/WeDJBottomControls.kt` — `WeDJCueButton` detect tap vs hold gesture
- `domain/model/DJModels.kt` — thêm `isCuePreviewing` vào `DeckState`
- `cpp/engine/DeckPlayer.cpp` — verify `jumpToCue()` không auto-play

**Tiêu chí hoàn thành:**
- Track đang phát → tap CUE → track dừng tại cue point
- Track đang dừng → tap CUE → set cue tại vị trí hiện tại
- Giữ CUE → preview play từ cue, thả → quay về cue + dừng
- Giữ CUE + tap PLAY → track tiếp tục play (stutter start)
- Cue marker hiển thị trên waveform



---

## NHÓM J — Pad FX (DSP Effects theo kiểu WeDJ)

### Task J.1 — Implement Pad FX DSP Engine (Native C++)

**Mục tiêu:** Implement 4 Pad FX chính theo đúng behavior của WeDJ: SWEEP, FLANGER, ECHO, TRANS. Mỗi effect là DSP thật, xử lý audio realtime trong native layer.

**Tham khảo từ WeDJ/Rekordbox/Pioneer DJ:**

**Interaction model (WeDJ style):**
- **Press & Hold** = FX active (wet signal). Thả ra = FX tắt (dry signal).
- "Trigger Pad FX by pressing down on the pads" — Pioneer DJ official documentation.
- Track tiếp tục play bình thường, FX chỉ ảnh hưởng output sound.
- Mỗi deck có FX riêng (Deck A pad FX không ảnh hưởng Deck B).

**4 Pad FX mặc định (WeDJ):**

| FX | Mô tả | DSP Algorithm |
|---|---|---|
| SWEEP | LP filter sweep từ full → muffled khi giữ | Biquad LPF, cutoff giảm 20kHz→200Hz theo thời gian giữ |
| FLANGER | Hiệu ứng "jet plane" — comb filter dao động | Feed-forward comb filter + LFO sine (0.1–5ms delay), rate 0.5Hz |
| ECHO | Lặp lại theo beat, echo tail fade out khi thả | Delay line synced BPM (1 beat), feedback 0.5, wet tăng dần |
| TRANS | Cắt âm thanh theo nhịp (gate/stutter) | Volume gate on/off theo 1/4 beat, duty 50% |

---

**Chi tiết DSP từng effect:**

**1. SWEEP (Filter Sweep)**
```
Behavior:
- Press: cutoff bắt đầu từ 20kHz, giảm dần xuống ~200Hz (tốc độ ~2s full sweep)
- Hold: cutoff giữ ở vị trí hiện tại (tiếp tục giảm nếu chưa đến min)
- Release: cutoff nhảy ngay về 20kHz (bypass) — hoặc sweep ngược nhanh (~200ms)

DSP:
- Biquad Low-Pass Filter (2nd order)
- Resonance (Q): 2.0 (tạo peak nhẹ tại cutoff — nghe rõ sweep)
- Cutoff modulation: exponential decay từ 20000 → 200 Hz
- Smoothing: cutoff thay đổi mỗi audio block (không mỗi sample — tránh zipper noise)
- Sample rate: 48000 Hz

Parameters:
- sweepSpeed: 2.0s (thời gian từ max → min cutoff)
- minCutoff: 200 Hz
- maxCutoff: 20000 Hz
- resonance: 2.0
```

**2. FLANGER**
```
Behavior:
- Press: LFO bắt đầu chạy, wet mix = 50%
- Hold: flanger tiếp tục sweep (LFO cycle)
- Release: wet mix = 0% ngay lập tức (bypass)

DSP:
- Delay line: circular buffer, max 10ms (480 samples @ 48kHz)
- LFO: sine wave, rate 0.3 Hz, depth 0.1–5.0 ms
- Feedback: 0.5 (tạo resonance — comb filter peaks rõ hơn)
- Mix: output = dry * 0.5 + delayed * 0.5
- Interpolation: linear interpolation cho fractional delay

Parameters:
- lfoRate: 0.3 Hz
- lfoDepth: 2.0 ms (delay oscillates 0.5ms – 4.5ms)
- feedback: 0.5
- wetMix: 0.5
- delayBufferSize: 480 samples (10ms @ 48kHz)
```

**3. ECHO (Beat-Synced Echo)**
```
Behavior:
- Press: echo bắt đầu, wet mix tăng dần 0→0.5 trong 200ms
- Hold: echo tiếp tục lặp theo beat
- Release: input vào delay line DỪNG, nhưng feedback tiếp tục → echo tail fade out tự nhiên
  (đây là "echo out" technique — rất phổ biến trong DJ)

DSP:
- Delay line: circular buffer, size = 1 beat in samples = (60.0/BPM) * sampleRate
- Feedback: 0.5 (echo lặp ~4-5 lần rồi fade dưới -40dB)
- Wet mix: 0.5 khi active
- High-pass filter trên feedback path: 80Hz (tránh bass buildup)
- Max delay buffer: 2 seconds (96000 samples @ 48kHz) — đủ cho BPM 30+

Parameters:
- delayBeats: 1.0 (1 beat)
- feedback: 0.5
- wetMix: 0.5
- fadeInMs: 200 (wet mix ramp up)
- hpfCutoff: 80 Hz (trên feedback path)
```

**4. TRANS (Transform/Gate)**
```
Behavior:
- Press: gate bắt đầu chop audio theo beat subdivision
- Hold: gate tiếp tục chop
- Release: gate tắt, audio trở lại bình thường ngay lập tức

DSP:
- Volume gate: amplitude × gateValue (0.0 hoặc 1.0)
- Pattern: on/off theo 1/4 beat (16th note)
- Duty cycle: 50% (on 50% thời gian, off 50%)
- Sync: gate phase align với beat position (dùng BPM + current position)
- Smoothing: 2ms attack/release trên gate envelope (tránh click)

Parameters:
- subdivision: 4 (4 chops per beat = 16th notes)
- dutyCycle: 0.5
- smoothMs: 2.0 (anti-click envelope)
- syncToBeat: true
```

---

**Architecture (C++ native):**

```
┌─────────────────────────────────────────────────────┐
│ DeckPlayer::render()                                │
│   ↓ raw PCM output                                  │
├─────────────────────────────────────────────────────┤
│ PadFxProcessor::process(buffer, numFrames)          │
│   ├─ if (mFxType == NONE) → passthrough            │
│   ├─ if (mFxType == SWEEP) → SweepEffect.process() │
│   ├─ if (mFxType == FLANGER) → FlangerEffect.process() │
│   ├─ if (mFxType == ECHO) → EchoEffect.process()   │
│   └─ if (mFxType == TRANS) → TransEffect.process()  │
├─────────────────────────────────────────────────────┤
│ Mixer::process() — crossfade + EQ + master          │
└─────────────────────────────────────────────────────┘
```

**Vị trí trong signal chain:** Pad FX xử lý SAU DeckPlayer render, TRƯỚC Mixer. Mỗi deck có PadFxProcessor riêng.

---

**Files cần tạo:**

```
cpp/dsp/PadFxProcessor.h      — class chính, dispatch theo FX type
cpp/dsp/PadFxProcessor.cpp    — implementation
cpp/dsp/effects/SweepEffect.h     — Biquad LPF sweep
cpp/dsp/effects/SweepEffect.cpp
cpp/dsp/effects/FlangerEffect.h   — LFO + delay line
cpp/dsp/effects/FlangerEffect.cpp
cpp/dsp/effects/EchoEffect.h      — Beat-synced delay + feedback
cpp/dsp/effects/EchoEffect.cpp
cpp/dsp/effects/TransEffect.h     — Volume gate
cpp/dsp/effects/TransEffect.cpp
```

**Files cần sửa:**

```
cpp/engine/DeckPlayer.h        — thêm PadFxProcessor member
cpp/engine/DeckPlayer.cpp      — gọi mPadFx.process() sau render
cpp/engine/AudioEngine.h       — thêm setFxType(), setFxActive() API
cpp/engine/AudioEngine.cpp     — delegate to DeckPlayer
cpp/jni/AudioEngineJNI.cpp     — JNI bindings mới
cpp/CMakeLists.txt             — thêm source files mới
```

---

**Checklist:**

- [ ] **PadFxProcessor class**: Dispatch effect theo type (NONE/SWEEP/FLANGER/ECHO/TRANS)
- [ ] **SweepEffect**: Biquad LPF, cutoff modulation exponential, Q=2.0
- [ ] **FlangerEffect**: Circular delay buffer + LFO sine + feedback
- [ ] **EchoEffect**: Beat-synced delay line + feedback + HPF on feedback path
- [ ] **TransEffect**: Volume gate synced to BPM subdivision
- [ ] **Signal chain**: DeckPlayer → PadFx → Mixer (đúng thứ tự)
- [ ] **JNI API**: `setFxType(deckIndex, fxType)`, `setFxActive(deckIndex, active)`
- [ ] **BPM sync**: Echo và Trans cần biết BPM hiện tại → truyền từ DeckPlayer
- [ ] **Thread safety**: Tất cả parameter changes phải atomic (audio thread safe)
- [ ] **Anti-click**: Smooth transitions khi bật/tắt FX (2ms fade in/out)
- [ ] **Memory**: Pre-allocate delay buffers (không malloc trong audio thread)

**Tiêu chí hoàn thành:**
- Giữ pad SWEEP → nghe rõ filter sweep từ bright → muffled
- Giữ pad FLANGER → nghe rõ hiệu ứng jet/swoosh
- Giữ pad ECHO → nghe echo lặp theo beat, thả → echo fade out tự nhiên
- Giữ pad TRANS → nghe audio bị chop theo nhịp (stutter)
- Thả pad → audio trở lại bình thường ngay lập tức (trừ echo tail)
- Không click/pop khi bật/tắt FX
- Không lag/glitch trong audio playback

---

### Task J.2 — Kotlin/JNI Bridge + ViewModel Integration

**Mục tiêu:** Kết nối native Pad FX DSP với Kotlin UI layer thông qua JNI.

**API mới cần thêm vào AudioEngine.kt:**

```kotlin
object AudioEngine {
    // ... existing ...

    /** Set FX type cho deck. type: 0=NONE, 1=SWEEP, 2=FLANGER, 3=ECHO, 4=TRANS */
    external fun setFxType(deckIndex: Int, fxType: Int): Unit

    /** Bật/tắt FX (press/release). active=true khi đang giữ pad. */
    external fun setFxActive(deckIndex: Int, active: Boolean): Unit

    /** Set BPM cho FX sync (echo, trans cần BPM). Gọi khi BPM thay đổi. */
    external fun setFxBpm(deckIndex: Int, bpm: Float): Unit
}
```

**DJViewModel methods:**

```kotlin
/** Pad FX: user nhấn giữ pad → set type + activate */
fun padFxPress(deckIndex: Int, fxName: String) {
    val fxType = when (fxName) {
        "SWEEP"   -> 1
        "FLANGER" -> 2
        "ECHO"    -> 3
        "TRANS"   -> 4
        else      -> 0
    }
    AudioEngine.setFxType(deckIndex, fxType)
    AudioEngine.setFxActive(deckIndex, true)
    // Update BPM cho FX sync
    val bpm = if (deckIndex == 0) _deckA.value.bpm else _deckB.value.bpm
    if (bpm > 0f) AudioEngine.setFxBpm(deckIndex, bpm)
}

/** Pad FX: user thả pad → deactivate (giữ type cho echo tail) */
fun padFxRelease(deckIndex: Int) {
    AudioEngine.setFxActive(deckIndex, false)
}
```

**Checklist:**
- [ ] **JNI bindings**: `setFxType`, `setFxActive`, `setFxBpm` trong AudioEngineJNI.cpp
- [ ] **AudioEngine.kt**: Thêm 3 external functions
- [ ] **DJViewModel**: `padFxPress(deck, fxName)` + `padFxRelease(deck)`
- [ ] **BPM sync**: Khi BPM thay đổi (pitch fader, sync), gọi `setFxBpm()` cập nhật
- [ ] **State tracking**: ViewModel track active FX per deck cho UI highlight

**Files cần sửa:**
- `audio/AudioEngine.kt` — thêm external functions
- `ui/viewmodel/DJViewModel.kt` — thêm padFxPress/Release methods
- `cpp/jni/AudioEngineJNI.cpp` — JNI implementations
- `cpp/engine/AudioEngine.h/cpp` — delegate to DeckPlayer

---

### Task J.3 — UI Press & Hold Behavior (WeDJ Style)

**Mục tiêu:** Pad FX UI hoạt động theo kiểu WeDJ — press & hold = active, release = deactivate.

**Tham khảo WeDJ:**
- Pad sáng lên khi đang giữ (tím/xanh)
- Pad tối khi không giữ
- Không có toggle mode — chỉ momentary (hold)
- Visual feedback: pad glow/pulse khi active
- Có thể giữ nhiều pad cùng lúc? → WeDJ: KHÔNG, chỉ 1 FX active per deck

**UI Implementation (Compose):**

```kotlin
@Composable
fun PadFxButton(
    label: String,
    isActive: Boolean,
    onPress: () -> Unit,    // finger down → FX on
    onRelease: () -> Unit,  // finger up → FX off
    modifier: Modifier
) {
    Box(
        modifier = modifier
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        // Wait for press
                        val down = awaitFirstDown(requireUnconsumed = false)
                        onPress()
                        // Wait for release
                        waitForUpOrCancellation()
                        onRelease()
                    }
                }
            }
            .background(if (isActive) activeBg else inactiveBg)
            .border(...)
    )
}
```

**Checklist:**
- [ ] **Press & Hold gesture**: `pointerInput` detect down → onPress, up → onRelease
- [ ] **Visual state**: Pad sáng tím khi active, tối khi inactive
- [ ] **Animation**: Smooth color transition (animateColorAsState)
- [ ] **Single FX per deck**: Nhấn pad mới → tắt pad cũ trước
- [ ] **VerticalSectionPanel**: Update PadFx content dùng press/hold thay vì toggle
- [ ] **SectionPanels (horizontal)**: Update PadFxPanel dùng press/hold
- [ ] **Haptic feedback**: (Optional) vibrate nhẹ khi press pad

**Files cần sửa:**
- `ui/components/VerticalSectionPanel.kt` — VerticalPadFxContent dùng press/hold
- `ui/components/SectionPanels.kt` — PadFxPanel dùng press/hold
- `ui/screen/DJMainScreen.kt` — truyền padFxPress/Release callbacks

---

### Task J.4 — (Optional) Thêm ROLL và VINYL BRAKE

**Mục tiêu:** Thêm 2 FX phổ biến từ Rekordbox/XDJ-RX3.

**ROLL (Beat Repeat / Slip Roll):**
```
- Press: capture audio tại thời điểm nhấn, loop đoạn ngắn (1/2 beat)
- Hold: loop tiếp tục, track vẫn chạy ngầm (slip mode)
- Release: nhảy về vị trí track đúng (như chưa từng loop)
- Implementation: capture buffer + loop playback + position tracking
```

**VINYL BRAKE:**
```
- Press: playback rate giảm dần 1.0 → 0.0 (exponential, ~1.5s)
- Hold: rate giữ ở 0 (dừng)
- Release: rate nhảy về 1.0 ngay lập tức
- Implementation: modify playback rate trong DeckPlayer
```

**Checklist:**
- [ ] **RollEffect**: Capture buffer + loop + slip position tracking
- [ ] **VinylBrakeEffect**: Playback rate modulation (exponential decay)
- [ ] **UI**: Thêm 2 pads vào grid (6 pads total: 2 rows × 3)
- [ ] **FX type enum**: Thêm ROLL=5, VINYL_BRAKE=6

---

### Thứ tự thực hiện NHÓM J

```
1. J.1 — Native DSP (C++) — SWEEP + ECHO trước (đơn giản nhất)
         → Sau đó FLANGER + TRANS
2. J.2 — JNI Bridge + ViewModel (phụ thuộc J.1)
3. J.3 — UI Press & Hold (phụ thuộc J.2)
4. J.4 — ROLL + VINYL BRAKE (optional, sau khi 4 FX chính hoạt động)
```

**Ước lượng:**
- J.1: ~2-3 giờ (DSP code + testing)
- J.2: ~30 phút (JNI boilerplate)
- J.3: ~1 giờ (UI gesture + wiring)
- J.4: ~1-2 giờ (phức tạp hơn vì slip mode)
