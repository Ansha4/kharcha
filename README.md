# Kharcha: a personal UPI expense tracker

When you pay with GPay, BHIM, PhonePe or Paytm, or when your bank sends a debit SMS, Kharcha shows a popup asking what the payment was for. The amount and payee are already filled in from the alert, so you just tap a category. All data stays on your phone, and the Overview tab shows your monthly analysis.

## Build the APK

**Option A: Android Studio (laptop)**
1. Install Android Studio and open this folder.
2. Let it sync. The first sync downloads the Android SDK and Gradle.
3. Turn on USB debugging on your phone: tap Settings → About phone → Build number 7 times, then Developer options → USB debugging.
4. Plug in your phone and press ▶ Run.

**Option B: GitHub (no Android Studio)**
1. Create a private repo and upload this whole folder, including the `.github` folder.
2. Open the **Actions** tab. The *Build APK* workflow runs by itself.
3. When it finishes, open the run, download **Kharcha-apk**, unzip it, and install `app-debug.apk` on your phone.

## First run on the phone
Open the **Settings** tab and allow these:
1. **Notification access**: this is how payments are detected.
2. **Display over other apps**: this lets the popup appear.
3. **Notifications**: a backup prompt with one-tap category buttons.

If Android shows **"Restricted setting"**, it's because you installed the APK by hand. Go to App info → ⋮ → *Allow restricted settings*, then try again.
On Xiaomi, Oppo, Vivo or Samsung phones, also set Battery to *Unrestricted* so detection keeps running.

Tap **Try the popup** to check that everything works.

## Where things live
| File | What it does |
|---|---|
| `PaymentParser.kt` | Regex rules that turn an alert into amount + payee. Add your bank's SMS format here. |
| `PaymentListenerService.kt` | Watches notifications and skips duplicates (GPay alert + bank SMS for one payment). |
| `CategorizeActivity.kt` | The popup. |
| `Popup.kt` | The backup notification with category buttons. |
| `data/Db.kt` | SQLite storage. |
| `ui/OverviewScreen.kt` | Monthly analysis: donut, daily bars, top places, 6-month trend, insights. |
