# Tasteo Android

A small Android app that opens a Tasteo installation full screen and prints to a USB thermal printer. Use it on the tablet or POS terminal behind the counter.

The [Tasteo web app](https://github.com/Solventus-Software/tasteo) talks to the printer through `window.TasteoPrinter`; without this app, Tasteo still works in any browser and prints through the browser instead.

## What it does

- Full-screen WebView with your Tasteo installation
- `window.TasteoPrinter` bridge: order tickets, bills ("la cuenta") and invoices
- Finds an ESC/POS printer on USB (printer class, or a vendor interface as fallback), asks for permission and prints
- A printer test screen for checking a new printer
- Opens automatically when a printer is plugged in

Tested on a TPS680P terminal. Tickets are laid out for 58 mm paper (32 characters per line, `PAPER_WIDTH_CHARS` in `EscPosBuilder.kt`). Other ESC/POS USB printers should work; tell us if yours does not.

## Build

Requirements: JDK 17 and the Android SDK (Android Studio is the easiest way to get both). Android 7.0 (API 24) or later on the device.

1. Set the address of your Tasteo installation, in `gradle.properties` or on the command line:

   ```properties
   tasteoUrl=https://pos.your-restaurant.com
   ```

   Without it the app opens `http://10.0.2.2:3000`, which is your computer's `pnpm dev` seen from the Android emulator. Release builds only allow `https`.

2. Build and install:

   ```bash
   ./gradlew assembleDebug                                    # emulator or test device
   ./gradlew assembleRelease -PtasteoUrl=https://pos.your-restaurant.com
   ./gradlew test                                             # unit tests
   ```

   Sign release builds with your own key (Android Studio → Build → Generate Signed Bundle / APK). Change `applicationId` in `app/build.gradle.kts` if you publish your own build.

## Invoices

The invoice layout follows the content Spanish simplified invoices list, but it is only a print layout: it is **not certified** for Verifactu, TicketBAI or any e-invoicing system. Invoicing is off by default in Tasteo, and whoever runs it is responsible for their tax obligations. See the main repository's `docs/self-hosting.md`.

## License

[MIT](LICENSE), provided "as is", without warranty.
