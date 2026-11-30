# Build & Installation Instructions — AURORA Motion

## 1. สภาพแวดล้อมและเวอร์ชันที่ตรึงไว้ (Pinned Versions)
- **JDK:** 17 (Temurin / JetBrains Runtime)
- **Android Gradle Plugin (AGP):** `8.7.3`
- **Kotlin:** `2.0.21`
- **Gradle:** `8.11.1` (กำหนดใน `gradle/wrapper/gradle-wrapper.properties`)
- **Compile SDK:** API 35 (Android 15)
- **Target SDK:** API 35 (Android 15)
- **Min SDK:** API 26 (Android 8.0)

> หมายเหตุ: ไฟล์ `gradle-wrapper.jar` ไม่ได้แนบเป็น binary ใน ZIP นี้ เมื่อเปิดโปรเจกต์ใน Android Studio หรือรัน `gradle wrapper` / GitHub Actions ระบบจะสร้างหรือใช้ Gradle 8.11.1 ให้อัตโนมัติ

## 2. วิธี Build ด้วย Android Studio (แนะนำ)
1. แตกไฟล์ `AuroraMotion-AndroidProject.zip`
2. เปิด Android Studio (Ladybug 2024.2 ขึ้นไป) → เลือก **Open** → โฟลเดอร์ `AuroraMotion`
3. รอ Gradle Sync (Android Studio จะดึง Dependencies จาก Google/MavenCentral โดยอัตโนมัติ)
4. รัน Unit Tests: `app/src/test/java/com/auroramotion/app/`
5. สร้าง Debug APK: เมนู **Build → Build Bundle(s) / APK(s) → Build APK(s)**
   - ไฟล์ที่ได้: `app/build/outputs/apk/debug/app-debug.apk`
6. สร้าง Release APK (เปิด R8 Minify & Resource Shrinking เพื่อขนาดเล็กสุด):
   - เมนู **Build → Generate Signed App Bundle or APK → APK**

## 3. วิธี Build ด้วย Command Line (Gradle CLI)
```bash
# ตรวจสอบว่ามี JDK 17 และ Android SDK (ANDROID_HOME) พร้อมใช้งาน
gradle wrapper --gradle-version 8.11.1
./gradlew testDebugUnitTest
./gradlew assembleDebug
# สำหรับ Release (ต้องตั้งค่า signingConfig ใน app/build.gradle.kts ก่อน)
./gradlew assembleRelease
```

## 4. วิธี Build APK อัตโนมัติโดยไม่ต้องติดตั้ง Android Studio (GitHub Actions)
โปรเจกต์แนบไฟล์ `.github/workflows/build-apk.yml` ไว้ให้แล้ว:
1. สร้าง Repository ใหม่บน GitHub (Private หรือ Public) แล้วอัปโหลดไฟล์ทั้งหมดในโฟลเดอร์ `AuroraMotion`
2. ไปที่แท็บ **Actions → Build AURORA Motion APK → Run workflow**
3. หลัง Build ผ่าน ดาวน์โหลด Artifact `AuroraMotion-debug-apk` เพื่อนำไปติดตั้งบน Android ได้ทันที

## 5. การติดตั้งบน Vivo Y100 5G / Android ทั่วไป
- ผ่าน ADB:
  ```bash
  adb install -r app/build/outputs/apk/debug/app-debug.apk
  ```
- หรือโอนไฟล์ `.apk` เข้าเครื่องแล้วติดตั้งผ่านตัวจัดการไฟล์ (อนุญาต Install unknown apps เฉพาะครั้ง)
