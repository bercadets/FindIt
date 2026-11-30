<h1 align="center">📡 FindIt</h1>

<p align="center">
  <i>"Lost it nearby? Find it without the internet."</i>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white">
  <img src="https://img.shields.io/badge/Language-Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white">
  <img src="https://img.shields.io/badge/Bluetooth-Low%20Energy-0082FC?style=for-the-badge&logo=bluetooth&logoColor=white">
</p>

FindIt helps you find a phone you misplaced nearby, such as in a room, a bag or a building. One phone sends a Bluetooth signal, and a second phone follows it, hot-and-cold style. You don't need internet, GPS, pairing or an account.

---

## How It Works

- 📱 **Protect Mode:** turn this on in the phone you might lose. It sends a small Bluetooth signal, even with the screen off.
- 🔍 **Find Mode:** use this on a second phone. It picks up the signal and shows how close the lost phone is.

| Level | Distance | Meaning |
|-------|----------|---------|
| 🔴 **HOT** | under 0.4 m | Very close |
| 🟠 **WARM** | under 1.6 m | Close |
| 🔵 **COLD** | under 6 m | In the area |
| ⚪ **FREEZING** | over 6 m | Far away, or signal lost |

---

## Getting Started

**You need:** two Android phones (Android 8.0 or later) with Bluetooth on, and Android Studio to build the app.

1. Clone this repo and open the folder in Android Studio.
2. Connect a phone and click **Run ▶**. Do this for both phones.
3. **Phone A:** turn on *Protect this phone*.
4. **Phone B:** tap **Start Finding** and walk toward HOT.

> 💡 On Android 11 or lower, the finder phone might need its Location turned on.

---

## Test Results

Tested on a nubia Neo 3 (Android 16) and an OPPO F11 (Android 10).

| Test | Result |
|------|--------|
| Detection time | ✅ About 1 s |
| Hot/cold accuracy | ✅ 85% correct |
| Signal lost and recovered | ✅ Works |

---

## Known Limitations

- Can't tell two protected phones apart.
- Distance is only approximate.
- Protect Mode stops after the phone restarts.

---

## Team

| Name | GitHub |
|------|--------|
| Fernandez, John Rommel P. | [@nicojin](https://github.com/nicojin) |  
| Davalos, Nicko Bryan J. | [@bercadets](https://github.com/bercadets) |
