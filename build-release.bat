@echo off
echo ========================================
echo Build DCMDJ App cho Amazon Appstore
echo ========================================
echo.

:menu
echo Chon loai build:
echo 1. Build AAB (Android App Bundle) - Khuyến nghị cho Amazon
echo 2. Build APK (Release)
echo 3. Build ca hai AAB va APK
echo 4. Thoat
echo.
set /p choice="Nhap lua chon (1-4): "

if "%choice%"=="1" goto build_aab
if "%choice%"=="2" goto build_apk
if "%choice%"=="3" goto build_both
if "%choice%"=="4" goto end
echo Lua chon khong hop le!
goto menu

:build_aab
echo.
echo Dang build Android App Bundle (AAB)...
call gradlew bundleRelease
echo.
echo AAB file tai: app\build\outputs\bundle\release\app-release.aab
goto success

:build_apk
echo.
echo Dang build APK Release...
call gradlew assembleRelease
echo.
echo APK file tai: app\build\outputs\apk\release\app-release.apk
goto success

:build_both
echo.
echo Dang build ca AAB va APK...
call gradlew bundleRelease assembleRelease
echo.
echo AAB file tai: app\build\outputs\bundle\release\app-release.aab
echo APK file tai: app\build\outputs\apk\release\app-release.apk
goto success

:success
echo.
echo ========================================
echo Build thanh cong!
echo ========================================
echo.
echo Luu y:
echo - Upload file AAB len Amazon Appstore
echo - Kiem tra ky so: jarsigner -verify -verbose -certs app\build\outputs\bundle\release\app-release.aab
echo.
pause
goto end

:end
