@echo off
echo ========================================
echo Tao Keystore cho DCMDJ App
echo ========================================
echo.
echo Luu y: Ghi nho mat khau va thong tin ban nhap!
echo.

keytool -genkey -v -keystore dcmdj-release.keystore -alias dcmdj -keyalg RSA -keysize 2048 -validity 10000

echo.
echo ========================================
echo Keystore da duoc tao: dcmdj-release.keystore
echo Luu file nay o noi an toan!
echo ========================================
pause
