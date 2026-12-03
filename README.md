<h1 align="center">📡 FindIt</h1>

<p align="center">
  <i>"Lost it nearby? Find it without the internet."</i>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white">
  <img src="https://img.shields.io/badge/Language-Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white">
  <img src="https://img.shields.io/badge/Bluetooth-Low%20Energy-0082FC?style=for-the-badge&logo=bluetooth&logoColor=white">
</p>

FindIt helps you find a phone you misplaced nearby, such as in a room, a bag or a building. One phone sends a Bluetooth signal, and a second phone follows it, showing how close you're getting as you walk. You don't need internet, GPS, pairing or an account.

---

## How It Works

- 📱 **Protect Mode:** turn this on in the phone you might lose. It sends a small Bluetooth signal, even with the screen off.
- 🔍 **Find Mode:** use this on a second phone. It picks up the signal and shows how close the lost phone is.
- 🎯 **Target ID (optional):** type the lost phone's FindIt ID to look for that phone only. Tap the copy button to copy your own ID.

| Level | Distance | What to do |
|-------|----------|------------|
| 🔴 **RIGHT HERE** | under 0.4 m | Within arm's reach. Check bags and pockets. |
| 🟠 **VERY CLOSE** | under 1.6 m | Look around you. |
| 🔵 **NEARBY** | under 6 m | In this area. Walk slowly. |
| ⚪ **FAR AWAY** | over 6 m | Weak signal. Try another spot. |

---

## Getting Started

**You need:** two Android phones (Android 8.0 or later) with Bluetooth on, and Android Studio to build the app.

1. Clone this repo and open the folder in Android Studio.
2. Connect a phone and click **Run ▶**. Do this for both phones.
3. **Phone A:** turn on *Protect this phone* and note its FindIt ID.
4. **Phone B:** type that ID (or leave the box empty), tap **Start Finding**, and walk until it says RIGHT HERE.

> 💡 On Android 11 or lower, the finder phone might need its Location turned on.

---

## Test Results

Tested on a nubia Neo 3 (Android 16) and an OPPO F11 (Android 10).

| Test | Result |
|------|--------|
| Detection time | ✅ About 1 s |
| Level accuracy | ✅ 85% correct |
| Signal lost and recovered | ✅ Works |
| Find a specific ID | ✅ Only the typed ID is found |

---

## Known Limitations

- No phone notification when Bluetooth is turned off during Protect Mode. The red card only shows inside the app.
- On Android 10, turning Bluetooth off while finding can close the app.
- With the ID box empty, readings from two protected phones can mix.
- Distance is only approximate.
- Protect Mode stops after the phone restarts.

---

## Team

| Name | GitHub |
|------|--------|
| Fernandez, John Rommel P. | [@nicojin](https://github.com/nicojin) |  
| Davalos, Nicko Bryan J. | [@bercadets](https://github.com/bercadets) |
