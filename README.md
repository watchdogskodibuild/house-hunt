# House Hunt

An Android app for keeping track of the houses you're interested in buying.

## Features
- Store any number of houses, each with:
  - photos (from the gallery or the camera)
  - price, rooms, size, floor, and the price per m²
  - address and city, which open in Google Maps
  - the owner's name and phone, with one-tap Call, SMS and WhatsApp
  - listing links (Yad2, Madlan, agent sites…)
  - status (Interested → Visit planned → Visited → Offer made / Not for me), a 1–5 star rating, and notes
- **Fill in from a listing link:** paste a link, or use **Share → House Hunt** in Yad2, Madlan or your browser. The page opens
  inside the app, and House Hunt reads the price, rooms, size, floor, address, contact name and phone, description and photos.
  It uses the page's structured data (JSON-LD, Open Graph, embedded app data) and falls back to reading the Hebrew or English text.
  You review the results before anything is filled in.
- Search, filter by status or favorites, and sort by date, price, rating or name
- Share a house's details as text
- Everything is stored privately on the phone. No account is needed, and the app only goes online to open listing links you give it.

## Getting the APK
Every push to `main` builds the app on GitHub Actions. To install it:
1. Open **Releases** on the repo page from your phone. The latest file is always at
   `https://github.com/<you>/<repo>/releases/latest/download/HouseHunt.apk`.
2. Download `HouseHunt.apk` and open it. Allow "install unknown apps" for your browser if Android asks.
3. Newer builds install as updates over the old one and keep your data.

## Building locally
Open the folder in Android Studio and press Run, or run `./gradlew assembleRelease`.

## Notes
- `app/release.keystore` is the signing key, so every build can update the previous install.
  If this repo is public, anyone could sign an APK with it. Keep the repo private.
- Kotlin, Jetpack Compose and Material 3; minSdk 26 (Android 8.0+).
