# Permission Guide & Funtouch OS Notes — AURORA Motion

## 1. หลักการขอสิทธิ์แบบ On-Demand (ไม่ขอสิทธิ์เกินจำเป็น)
- **ไม่มี `INTERNET` permission** — แอปทำงานแบบออฟไลน์ 100%
- **ไม่มี `WAKE_LOCK` และไม่มี `AccessibilityService`** ในเวอร์ชันแรก
- หากยังไม่อนุญาตสิทธิ์ใด ๆ แอปยังคงเปิดใช้งาน **Live Preview** และตั้งค่าทุกอย่างได้ตามปกติ

| สิทธิ์ | ฟังก์ชันที่ใช้ | เมื่อไรที่ขอ | พฤติกรรมหากปฏิเสธ |
|---|---|---|---|
| `SYSTEM_ALERT_WINDOW` (Display over other apps) | แสดง Edge Mist / Fluid Orb / Notification / Charging / Timer เหนือแอปอื่น | เมื่อผู้ใช้กดเปิด Master Enable หรือปุ่มสิทธิ์ Overlay | แอปไม่ crash; ใช้ Live Preview ในแอปได้ปกติ และแจ้งเตือนเมื่อเรียก Overlay |
| `BIND_NOTIFICATION_LISTENER_SERVICE` (Notification Access) | Notification Glow & Capsule (เฉพาะแอป Opt-in) | เมื่อผู้ใช้เปิดสวิตช์ Notification Effects | เอฟเฟกต์อื่น (Orb, Charging, Timer) ยังทำงานได้ตามปกติ |
| `POST_NOTIFICATIONS` (Android 13+) | แสดงสถานะ Foreground Service พร้อมปุ่มหยุดทันที | เมื่อผู้ใช้เปิดโหมด Monitor Service | ไม่เริ่ม Foreground Service และแจ้งสาเหตุชัดเจน |
| `FOREGROUND_SERVICE_SPECIAL_USE` | รับ Broadcast `ACTION_POWER_CONNECTED` และ `ACTION_SCREEN_OFF` ขณะแอปอยู่พื้นหลัง | เฉพาะเมื่อผู้ใช้กดเปิด Monitor Service เอง | หากปิด Service จะไม่เฝ้ารอ Charging ในพื้นหลัง (Idle 0% CPU) |

## 2. ความปลอดภัยด้านการสัมผัส (Touch Occlusion — Android 12+)
- Overlay ตั้งค่า `FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL`
- จำกัด `WindowManager.LayoutParams.alpha` ให้ต่ำกว่าค่า `InputManager.maximumObscuringOpacityForTouch` ของระบบ (เช่นระบบจำกัด `0.80f` → แอปจำกัดไม่เกิน `0.75f`)
- เปิด Overlay **ครั้งละ 1 หน้าต่างเท่านั้น** และสั่ง `removeViewImmediate` ทันทีเมื่อครบเวลา (~3 วิ), กด Stop, หรือหน้าจอดับ
- เคารพหน้าจอและแอปที่ Android/Funtouch OS บล็อก Overlay โดยไม่พยายามหลบเลี่ยง

## 3. ข้อแนะนำสำหรับ Vivo Y100 5G / Funtouch OS
> **สถานะการทดสอบ:** ยังไม่ได้ทดสอบบนเครื่องจริง Vivo Y100 5G — คำแนะนำด้านล่างอ้างอิงตามพฤติกรรมมาตรฐานของ Android 13–15 และ Funtouch OS โดยไม่สมมติชื่อเมนูตายตัวเนื่องจากแต่ละภูมิภาค/เวอร์ชันอาจใช้ชื่อเมนูต่างกัน

1. **ไม่บังคับปิดระบบประหยัดพลังงานเพื่อเริ่มใช้งาน:** ทดสอบการทำงานพื้นฐานก่อนเสมอ
2. **หาก Overlay ไม่แสดงเหนือแอปอื่น:** เปิดหน้า App Info ของ AURORA Motion (กดปุ่มในแอป) แล้วตรวจสิทธิ์การแสดงทับแอปอื่น
3. **หาก Notification หรือ Charging Monitor หยุดทำงานหลังพักหน้าจอนาน:**
   - ตรวจว่ามีไอคอนสถานะของ AURORA Monitor Service อยู่ในแถบแจ้งเตือนหรือไม่ (กรณีเปิด Charging Monitor)
   - ในหน้า App Info ตรวจหัวข้อการจัดการแบตเตอรี่/พื้นหลัง หากต้องการให้ระบบปิดแอปน้อยลง (หมายเหตุ: Android และ Funtouch OS ยังสามารถหยุด Service ได้เมื่อผู้ใช้ Force Stop หรือระบบต้องการคืน RAM)
4. **การหยุดฉุกเฉิน:** กดปุ่ม **Emergency Disable All Effects** ในแอป หรือปุ่ม **หยุดทันที** บนแถบแจ้งเตือน Monitor Service
