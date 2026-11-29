# Rishav Drone RC

Android twin-stick controller for the ESP8266 micro-quad (`esp8266_drone.ino`).
Sends ESP-Drone/Crazyflie CRTP commander packets over UDP to `192.168.43.42:2390` at 50 Hz.

## Get the APK (no Android Studio needed)
1. Create a new GitHub repo and upload everything in this folder (keep the `.github` folder).
2. Open the repo's **Actions** tab. The "Build APK" run starts on its own (or press *Run workflow*).
3. When it turns green (~3-5 min), open the run and download **RishavDroneRC-apk** (a zip with `app-debug.apk`).
4. Copy it to your phone, open it, allow "Install unknown apps" for your file manager.

## Fly
1. Power the drone flat and still (gyro calibration).
2. Join Wi-Fi `ESP-DRONE_RISHAV` (password `12345678`). If Android says "no internet, stay connected?" choose **Yes**.
3. Open the app and press **ARM**. The status bar should show ~50 pkt/s.
4. Left stick: throttle (stays put) + yaw. Right stick: pitch/roll (springs back).
5. **KILL** or leaving the app stops packets, and the drone cuts the motors after 0.5 s.

Bench test with props off first; see the bottom of the firmware file.
