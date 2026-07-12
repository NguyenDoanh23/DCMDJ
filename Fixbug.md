# DCMDJ — Quy trình Fix Lỗi

---

## 1. Phân loại lỗi theo nguồn gốc

| Layer | Loại lỗi phổ biến | Cách phát hiện |
|-------|-------------------|----------------|
| **C++ native** | Crash, memory leak, JNI type mismatch | AddressSanitizer, logcat crash |
| **JNI bridge** | Wrong method signature, null pointer | `UnsatisfiedLinkError`, `SIGSEGV` |
| **Gradle/Build** | Version conflict, missing dependency | Build output tab |
| **Room** | Schema mismatch, migration fail | `IllegalStateException` at startup |
| **WorkManager** | Worker crash, infinite retry | WorkInfo state |
| **Compose** | Recomposition loop, state leak | Layout Inspector |

---

## 2. Quy trình khi gặp lỗi build

**Bước 1 — Đọc lỗi từ dưới lên**
Gradle error thường có root cause ở cuối stack trace. Tìm dòng `Caused by:`.

**Bước 2 — Phân loại nhanh**
```
"Unresolved reference"       → thiếu import hoặc dependency
"UnsatisfiedLinkError"       → JNI method signature sai
"ClassNotFoundException"     → Hilt/kapt chưa generate
"SIGSEGV / signal 11"        → C++ null pointer hoặc out-of-bounds
"Schema export directory"    → Room cần exportSchema = false
"Unsupported class file"     → JDK version không khớp Gradle
"Cannot find symbol"         → kapt/ksp chưa chạy, cần Rebuild
```

**Bước 3 — Fix theo thứ tự ưu tiên**
1. Fix lỗi compile trước (đỏ trong IDE)
2. Fix lỗi runtime sau (crash khi chạy)
3. Fix lỗi logic cuối (sai kết quả)

---

## 3. Cách báo lỗi để fix nhanh nhất

Paste **1 trong 3 thứ** sau:

### A — Build error
```
Copy toàn bộ nội dung tab "Build" trong Android Studio
(hoặc chạy: gradlew assembleDebug 2>&1)
```

### B — Runtime crash
```
adb logcat -s AndroidRuntime DCMDJ | head -80
```
Hoặc copy từ tab **Logcat** → filter `Fatal` hoặc `Error`.

### C — Lỗi logic (sai kết quả)
Mô tả theo format:
> "Làm **X**, mong đợi **Y**, thực tế thấy **Z**"

---

## 4. Lỗi chắc chắn sẽ gặp — cách phòng sẵn

### JNI method signature sai
Xảy ra khi rename class hoặc package Kotlin.
```bash
# Kiểm tra signature đúng:
javap -s -p build/intermediates/javac/.../AnalysisEngine.class
```
→ Đã dùng đúng package `com_dcmdj_app_audio_AnalysisEngine` trong `AnalysisJNI.cpp`

### Room migration crash
Xảy ra khi thêm/đổi column trong Entity.
→ Đã set `fallbackToDestructiveMigration()` cho dev phase.
→ Khi release: viết `Migration(oldV, newV)` thay thế.

### dr_libs compile warning
Single-header có nhiều unused parameter warning.
→ Đã thêm `-Wno-unused-parameter` trong `CMakeLists.txt`.

### KSP vs kapt conflict
Room dùng KSP, Hilt dùng kapt — cả 2 cùng tồn tại.
→ Pattern chuẩn cho giai đoạn chuyển tiếp, không cần lo.

### Gradle sync thất bại sau khi thêm dependency
→ Xóa `.gradle/caches/` rồi sync lại.

### C++ build fail sau khi thêm file mới
→ Kiểm tra file đã được thêm vào `CMakeLists.txt` chưa.

---

## 5. Log Bug — Template

Khi phát hiện bug, thêm vào file `bug.md` theo format:

```markdown
## Bug #XXX
**Ngày:** YYYY-MM-DD
**Layer:** C++ / JNI / Gradle / Room / Compose / Logic
**Mô tả:** [Mô tả ngắn]
**Reproduce:** [Các bước tái hiện]
**Error log:**
\```
[paste error ở đây]
\```
**Root cause:** [Nguyên nhân gốc]
**Fix:** [Cách sửa]
**Files changed:** [Danh sách file đã sửa]
**Status:** OPEN / FIXED / WONTFIX
```

---

## 6. Checklist trước khi build

- [ ] Tất cả file C++ mới đã thêm vào `CMakeLists.txt`
- [ ] JNI method name khớp với package + class Kotlin
- [ ] Room Entity thay đổi → tăng `version` trong `@Database`
- [ ] Dependency mới đã thêm vào cả `libs.versions.toml` và `build.gradle.kts`
- [ ] `System.loadLibrary("dcmdj_engine")` trong `DJApplication.kt`
- [ ] Hilt `@Module` mới đã có `@InstallIn`

---

## 7. Lệnh debug hữu ích

```bash
# Xem crash log realtime
adb logcat -s AndroidRuntime DCMDJ DCMDJEngine DeckPlayer Mixer WaveformAnalyzer

# Kiểm tra native crash chi tiết
adb logcat | grep -E "FATAL|SIGSEGV|signal"

# Xóa cache Gradle khi sync lỗi lạ
rmdir /s /q .gradle\caches

# Rebuild hoàn toàn
gradlew clean assembleDebug

# Kiểm tra JNI symbols
nm -D app/build/intermediates/cmake/debug/obj/arm64-v8a/libdcmdj_engine.so | grep Java_
```
