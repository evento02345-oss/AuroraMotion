# Performance Targets & Verification Report — AURORA Motion

## 1. สถานะการตรวจสอบแยกตามสภาพแวดล้อม (Honest Reporting)
| ขั้นตอนการตรวจสอบ | สถานะ | หมายเหตุ |
|---|---|---|
| **Build Verification (Gradle / AGP 8.7.3)** | **Not Tested (No Android SDK in Sandbox)** | ตรวจความสมบูรณ์ของโครงสร้างไฟล์ XML, Resource ID, Manifest และ Kotlin syntax แบบ Static แล้ว |
| **Emulator Test** | **Not Tested** | แนบสคริปต์ `scripts/adb_verify_aurora.sh` สำหรับรันทดสอบ |
| **Physical Device Test — Vivo Y100 5G** | **ยังไม่ได้ทดสอบบน Vivo Y100 5G (Not Tested)** | มีหน้า Runtime Capability Check ในตัวแอปเพื่อตรวจค่าจริงทันทีเมื่อติดตั้ง |

## 2. เป้าหมายทางวิศวกรรม (Engineering Targets — ไม่ใช่ผลทดสอบที่รับรองแล้ว)
| ตัวชี้วัด | เป้าหมาย | ค่าจริง (Emulator) | ค่าจริง (Vivo Y100 5G) | เครื่องมือวัด |
|---|---|---|---|---|
| Release APK Size (R8 enabled) | <= 10 MB | Not Tested | Not Tested | APK Analyzer |
| Idle PSS RAM (ไม่มี Animation) | <= 30 MB | Not Tested | Not Tested | `adb shell dumpsys meminfo com.auroramotion.app` |
| Active PSS RAM (ขณะเล่น Edge/Orb) | <= 60 MB | Not Tested | Not Tested | `adb shell dumpsys meminfo` |
| Idle CPU Usage | ~ 0% | Not Tested | Not Tested | Android Profiler / `top` |
| Frame Rendering while Idle | 0 frames/sec | Not Tested | Not Tested | `dumpsys gfxinfo` / Choreographer check |
| Battery Impact (24-hr A/B) | <= +1–2 percentage points | Not Tested | Not Tested | Controlled 24-hr A/B Protocol |

## 3. รายการทดสอบการทำงาน (Functional & Stress Verification Checklist)
- [ ] **Idle & Active RAM:** วัดด้วย `adb shell dumpsys meminfo` ก่อน/ระหว่าง/หลังแสดงเอฟเฟกต์
- [ ] **Memory Stability (Leak Check):** สั่งเล่นและหยุดเอฟเฟกต์ซ้ำ 50 รอบ → ตรวจว่า PSS และ Graphic memory ไม่ไต่สูงขึ้นเรื่อย ๆ
- [ ] **CPU & Frame Time / Jank:** ตรวจด้วย `adb shell dumpsys gfxinfo com.auroramotion.app framestats` และ Perfetto
- [ ] **Screen Off / Unlock:** เริ่มเอฟเฟกต์แล้วกดล็อกจอทันที → ตรวจว่า Overlay ถูกถอดและไม่มี Frame ต่อ
- [ ] **Battery Saver & Adaptive Mode:** เปิด Battery Saver ของระบบ → ตรวจว่า Adaptive ลด Particle เหลือ 0 และลด FPS เป็น 20
- [ ] **Runtime Permission Revocation:** ถอนสิทธิ์ Overlay ระหว่างที่เอฟเฟกต์ทำงาน → แอปต้องไม่ Crash
- [ ] **Notification Flood:** ส่ง Notification 10 รายการติดกันใน 3 วินาที → ต้องรวม/กรองด้วย Cooldown 2.5 วิ ไม่ต่อคิวยาว
- [ ] **Rotation & Display Cutout:** หมุนจอแนวตั้ง/แนวนอนขณะแสดง Edge Mist → ขอบแสงปรับตาม Insets และไม่ทับเนื้อหากลางจอ
- [ ] **Touch, Scroll & Keyboard Safety:** พิมพ์คีย์บอร์ด เลื่อนหน้าจอ และกดปุ่ม Navigation ขณะมี Overlay → ต้องสัมผัสได้ปกติ 100%
- [ ] **Service Stop & Re-open:** กด Stop จากแถบแจ้งเตือน → Service หยุดสนิท และเปิดแอปใหม่ได้ปกติ
- [ ] **Emergency Stop:** กดปุ่ม Emergency Disable → ถอด Overlay ปิด Master และหยุด Timer ทันที
- [ ] **AGSL & Canvas Fallback:** สลับสวิตช์ AGSL (API 33+) เปรียบเทียบภาพและ Frame Time กับ Hardware Canvas Fallback

## 4. ระเบียบการทดสอบแบตเตอรี่ 24 ชั่วโมง (Controlled A/B Protocol)
ห้ามนำการทดสอบสั้น ๆ (เช่น 15–30 นาที) มาคูณเป็น 24 ชั่วโมง ต้องเปรียบเทียบ **เปิด vs ปิด AURORA** บนเครื่องเดียวกัน:
1. ตรึงเงื่อนไขทั้ง 2 รอบให้ใกล้เคียงที่สุด: ความสว่างจอเท่าเดิม, Refresh Rate เดิม (เช่น 60/120Hz Auto), เครือข่าย Wi-Fi/5G เดียวกัน, ระยะเวลา Screen-On Time ใกล้เคียงกัน และจำนวนเหตุการณ์ Notification/Charging ใกล้เคียงกัน (เช่น 40 Notification + 2 Charging ต่อ 24 ชม.)
2. ทำอย่างน้อย **3 รอบต่อโหมด** (3 รอบปิด + 3 รอบเปิด Balanced) เพื่อรายงานค่าเฉลี่ยและช่วงความคลาดเคลื่อน (±%)
3. รีเซ็ตสถิติก่อนเริ่มแต่ละรอบด้วย `adb shell dumpsys batterystats --reset`
