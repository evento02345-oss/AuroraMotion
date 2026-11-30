# Feature Matrix & Known Limitations — AURORA Motion

## 1. ตารางฟังก์ชัน แหล่งเหตุการณ์ สิทธิ์ และสถานะการทดสอบ (v1 Core Scope)

| ฟังก์ชัน | แหล่งเหตุการณ์ / Android API | สิทธิ์ที่ต้องใช้ | Android Version | พฤติกรรมเมื่อไม่ได้รับสิทธิ์ / ถูกระบบหยุด | สถานะโค้ด | สถานะทดสอบจริง |
|---|---|---|---|---|---|---|
| **Settings UI & Live Preview** | `AuroraCanvasView` + `AuroraRenderer` (Engine เดียวกับ Overlay) | ไม่มี | API 26–35 | ทำงานได้เต็มรูปแบบเสมอ หยุดวาดทันทีเมื่อออกจากหน้า | เสร็จสมบูรณ์ | Not Tested |
| **Aurora Edge Mist (5 styles)** | `WindowManager` (`TYPE_APPLICATION_OVERLAY`) + `WindowInsets` / `DisplayCutout` | `SYSTEM_ALERT_WINDOW` | API 26–35 | ไม่ crash; แจ้งขอสิทธิ์ Overlay และใช้ Preview แทนได้ | เสร็จสมบูรณ์ | Not Tested |
| **Fluid Aurora Orb** | ปุ่มในแอป, App Shortcut (`shortcuts.xml`), Quick Settings `TileService` | `SYSTEM_ALERT_WINDOW` | API 26–35 (AGSL เฉพาะ API 33+) | Fallback เป็น Hardware Canvas อัตโนมัติหากไม่มี AGSL; ถอด Overlay หลังจบ ~3 วิ | เสร็จสมบูรณ์ | Not Tested |
| **Notification Glow & Capsule** | `NotificationListenerService` (Opt-in per app, ไม่อ่านเนื้อหาข้อความ) | `BIND_NOTIFICATION_LISTENER_SERVICE` + `SYSTEM_ALERT_WINDOW` | API 26–35 | ปิดเฉพาะฟีเจอร์ Notification; ฟีเจอร์อื่นทำงานปกติ | เสร็จสมบูรณ์ | Not Tested |
| **Charging Bloom** | Dynamic `BroadcastReceiver` (`ACTION_POWER_CONNECTED`) + `BatteryManager` ค่าจริง | `FOREGROUND_SERVICE_SPECIAL_USE` + `POST_NOTIFICATIONS` (API 33+) + Overlay | API 26–35 | ไม่ทำงานพื้นหลังหากผู้ใช้ไม่เปิด Monitor Service หรือระบบปิด Service; ไม่ปลุกหน้าจอ | เสร็จสมบูรณ์ | Not Tested |
| **Touch & Gesture Ripple** | `MotionEvent` บน `AuroraCanvasView` ภายในแอป AURORA เท่านั้น | ไม่มี | API 26–35 | ปิดแยกได้ในแท็บ Effects; ไม่ดักจับการแตะนอกแอป | เสร็จสมบูรณ์ | Not Tested |
| **AURORA Built-in Timer Capsule** | `Handler.postDelayed` แบบ One-shot ภายใน Coordinator (0 FPS ขณะรอ) | Overlay (หากต้องการแสดงเหนือแอปอื่น) | API 26–35 | แจ้งเตือนเมื่อครบเวลาเฉพาะตอนจอเปิด; ยกเลิกได้ด้วย Emergency Stop | เสร็จสมบูรณ์ | Not Tested |
| **Performance Modes & Adaptive** | `PowerManager.isPowerSaveMode`, `OnThermalStatusChangedListener` (API 29+), `ANIMATOR_DURATION_SCALE` | ไม่มี | API 26–35 (Thermal API 29+) | หาก API < 29 ใช้ Battery + Power Save แทนโดยไม่มี Polling | เสร็จสมบูรณ์ | Not Tested |
| **Emergency Stop** | `AuroraEffectCoordinator.emergencyStop()` + ปุ่ม Stop บน Notification | ไม่มี | API 26–35 | ถอด Overlay ปิด Master และหยุด Service ทันที | เสร็จสมบูรณ์ | Not Tested |

## 2. ฟังก์ชันระยะถัดไป (Planned Phase 2 — ยังไม่เปิดใช้งานใน v1)
- **Media Playback Capsule:** ต้องใช้ `MediaSessionManager.getActiveSessions(...)` ร่วมกับ `NotificationListenerService` (จำกัดเฉพาะแอปสื่อที่เผยแพร่ `MediaSession` ต่อระบบ)
- **Screen On / Unlock Effects:** ใช้ `ACTION_USER_PRESENT` ผ่าน Monitor Service (ต้องทดสอบผลกระทบต่อแบตเตอรี่ก่อนเปิดใช้จริง)
- **Volume & App Change Events (ข้อจำกัดทาง API):**
  - *Volume:* Android ไม่มี public broadcast ที่เสถียรสำหรับทุกแอป/ทุก OEM ในพื้นหลังโดยไม่ทำ Polling หรือใช้ Accessibility
  - *App Change / Per-App Exclusion List:* ต้องใช้ `UsageStatsManager` (`PACKAGE_USAGE_STATS`) หรือ `AccessibilityService` ซึ่งเวอร์ชันแรก**จงใจไม่เพิ่มสวิตช์ปลอมหรือ Polling Loop** เพื่อรักษาความโปร่งใสและประหยัดพลังงาน

## 3. ข้อจำกัดที่ระบุอย่างตรงไปตรงมา (Known Limitations)
1. **ไม่สามารถแทนที่ System Transition ของ Android / Funtouch OS:** แอปนี้ไม่ได้และไม่สามารถแทนที่แอนิเมชันเปิดแอป ปิดแอป หรือ System Navigation ของระบบปฏิบัติการ
2. **Fluid Orb เป็นเอฟเฟกต์ภาพเท่านั้น:** ไม่มีผู้ช่วย AI ไม่มีระบบฟังเสียงไมโครโฟน และไม่มีการเชื่อมต่อเครือข่าย
3. **ไม่สามารถตรวจพบหน้าจอธนาคาร รหัสผ่าน หรือหน้าจออ่อนไหวได้ครบทุกประเภท:** แอปเคารพหน้าจอที่ Android/Funtouch OS บล็อกหรือซ่อน Overlay โดยอัตโนมัติ และไม่พยายามหลบเลี่ยงข้อจำกัดดังกล่าว
4. **ไม่รับประกันการทำงานต่อหลัง Force Stop หรือ OEM Aggressive Kill:** หากผู้ใช้สั่ง Force Stop หรือระบบปฏิบัติการยุติ Process เพื่อคืนหน่วยความจำ Monitor Service จะหยุดจนกว่าผู้ใช้จะเปิดแอปและเริ่มใหม่
5. **ไม่ดักสัมผัสทั่วระบบ:** Touch Ripple ทำงานเฉพาะบนพื้นผิวภายในแอป AURORA เพื่อหลีกเลี่ยงการสร้าง Overlay ดัก Touch ที่รบกวนการพิมพ์หรือการเลื่อนหน้าจอ
6. **ยังไม่ได้ทดสอบบน Vivo Y100 5G:** ค่าเริ่มต้นด้านขนาดแสง (Core 1–2 dp, Halo 8–16 dp, Haze 20–36 dp) และประสิทธิภาพต้องยืนยันและปรับแต่งเพิ่มเติมหลังทดสอบบนเครื่องจริง
