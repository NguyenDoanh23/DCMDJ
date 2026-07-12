# DCMDJ — Bug Tracker

---

## Bug #001
**Ngày:** 2026-05-18
**Layer:** Logic / Integration
**Mô tả:** Không thể load track từ thiết bị thật vào Library
**Reproduce:**
1. Mở app trên thiết bị thật
2. Mở Library
3. Không thấy nhạc từ thiết bị (chỉ thấy mock tracks hoặc trống)

**Root cause (dự đoán):**
- `READ_MEDIA_AUDIO` permission chưa được request runtime (chỉ khai báo trong Manifest, chưa có code xin quyền)
- MediaStore scan chạy trong `viewModelScope.launch` nhưng nếu permission bị deny → catch `SecurityException` → fallback mock
- Android 13+ bắt buộc request runtime permission trước khi query MediaStore

**Fix cần làm:**
1. Thêm runtime permission request trong `MainActivity.kt` hoặc `DJMainScreen`
2. Sau khi user grant → trigger `loadLibrary()` lại
3. Hiển thị dialog giải thích tại sao cần quyền

**Files cần sửa:**
- `MainActivity.kt` — thêm permission launcher
- `DJViewModel.kt` — expose `refreshLibrary()` function
- `DJMainScreen.kt` — trigger permission request khi mở Library

**Status:** FIXED ✅
**Fix applied:**
- `MainActivity.kt` — request `READ_MEDIA_AUDIO` + `RECORD_AUDIO` runtime permission khi app start
- `DJViewModel.kt` — `refreshLibrary()` được gọi sau khi permission granted
- `MediaStoreScanner.kt` — copy file vào cache dir để tránh scoped storage block

---

## Bug #002
**Ngày:** 2026-05-18
**Layer:** Logic / Audio Engine
**Mô tả:** Không thể play track — không có âm thanh khi nhấn Play
**Reproduce:**
1. Load track vào deck (từ mock hoặc real)
2. Nhấn ▶ Play
3. Không có âm thanh ra loa

**Root cause (dự đoán):**
Có nhiều nguyên nhân có thể:

A) **Mock tracks không có filePath** → `AudioEngine.loadTrack("", 44100)` → `DeckPlayer.loadFile("")` → path rỗng → decode fail → buffer toàn 0
   - Mock tracks có `filePath = ""` → decode sẽ fail → silent buffer

B) **Real tracks từ MediaStore** — `filePath` từ `MediaStore.Audio.Media.DATA` có thể bị restrict trên Android 10+ (scoped storage)
   - Android 10+: `DATA` column deprecated, cần dùng content URI + `openFileDescriptor`

C) **Oboe stream chưa start** — nếu `AudioEngine.create()` fail (thiếu permission RECORD_AUDIO hoặc device không hỗ trợ)

D) **Volume/mute** — device có thể đang mute hoặc media volume = 0

**Fix cần làm:**
1. Cho mock tracks: không gọi `AudioEngine.loadTrack()` nếu filePath rỗng
2. Cho real tracks: dùng file descriptor thay vì path trực tiếp, hoặc copy file vào cache dir
3. Thêm log để biết Oboe stream có start thành công không
4. Thêm fallback: nếu `DATA` path fail → thử mở qua content URI

**Files cần sửa:**
- `DJViewModel.kt` — skip `AudioEngine.loadTrack()` cho mock
- `DeckPlayer.cpp` — thêm log chi tiết khi decode fail
- `MediaStoreScanner.kt` — thêm content URI fallback
- `AudioEngine.cpp` — log stream state khi start

**Status:** FIXED ✅
**Fix applied:**
- `DJViewModel.kt` — skip `AudioEngine.loadTrack()` nếu `filePath` rỗng (mock tracks)
- `MediaStoreScanner.kt` — copy file vào `context.cacheDir/audio/` để dr_libs đọc được
- `DeckPlayer.cpp` — kết nối `AudioDecoder::decode()` thật thay vì silent buffer

---

## Bug #003
**Ngày:** 2026-05-18
**Layer:** UI / Integration
**Mô tả:** Library tab "ADD TRACK" chưa có chức năng thật — chỉ hiển thị placeholder UI
**Reproduce:**
1. Mở Library → tab ADD TRACK
2. Nhấn vào drop zone
3. Không có gì xảy ra (không mở file picker)

**Root cause:**
- `AddTrackTab()` trong `LibraryPanel.kt` chỉ có UI placeholder
- Chưa implement `ActivityResultContracts.OpenMultipleDocuments`
- Cần SAF (Storage Access Framework) integration

**Fix cần làm:**
1. Thêm `rememberLauncherForActivityResult` trong composable
2. Khi user chọn file → `takePersistableUriPermission()`
3. Trigger `WaveformAnalysisWorker` cho mỗi file được chọn

**Files cần sửa:**
- `LibraryPanel.kt` — thêm SAF launcher vào `AddTrackTab()`
- `DJViewModel.kt` — thêm `addTrackFromUri()` function

**Status:** FIXED ✅
**Fix applied:**
- `LibraryPanel.kt` — `AddTrackTab` dùng `rememberLauncherForActivityResult(OpenMultipleDocuments)` với MIME types audio/*
- `takePersistableUriPermission()` cho mỗi URI được chọn
- `DJViewModel.addTracksFromUris()` — copy URI → cache dir → thêm vào library list

---

## Ưu tiên fix

| Bug | Ưu tiên | Lý do |
|-----|---------|-------|
| #001 | **CAO** | Không có tracks = app vô dụng |
| #002 | **CAO** | Không có âm thanh = DJ app không hoạt động |
| #003 | TRUNG BÌNH | Có thể dùng MediaStore scan thay thế tạm |
