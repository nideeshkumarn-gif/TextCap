# TextCap

Android app (Kotlin, Jetpack Compose) that turns photos of text into editable text,
formats daily reports for WhatsApp, and writes clinical histories with Gemini.

## Features
- Camera / Gallery → crop & rotate → on-device OCR (Google ML Kit, offline)
- Printed lines re-joined into paragraphs (hyphenated words repaired); optional
- Recent home screen: every scan / AI result saved on the phone, searchable
- Editor: word-level bold / italic / underline, headings, alignment, lists, case, spacing, Auto-tidy, Undo / Redo
- Offline daily-report formatter (ALL CAPS → WhatsApp-ready text with bold headings)
- Gemini AI with "My prompts"; names & IDs masked on the phone before sending, restored afterwards
- Save / share as .txt or Word (.docx), Send to WhatsApp, upload to Google Drive
- Inter font bundled (see INTER-FONT-LICENSE.txt, SIL Open Font License)

## Get the APK (no PC needed)
Every push to `main` is built by GitHub Actions (`.github/workflows/build-apk.yml`).
Download the newest APK on the phone from **Releases → latest → TextCap-build-N.apk**.
Builds are signed with `app/debug.keystore` (debug key, same on GitHub and PC) so each APK installs over the last.

## Build on the PC
Android Studio → Git → Pull → Build → Build APK(s).
APK: `app/build/outputs/apk/debug/app-debug.apk`. minSdk 28.

## One-time setup in the app
- Gemini API key: aistudio.google.com → Get API key → Settings (use the paid tier for patient data).
- Google Drive upload needs an Android OAuth client (package `com.textcap.app` + debug SHA-1)
  in Google Cloud Console with the Drive API enabled.

## Code map
| File | Purpose |
|---|---|
| MainActivity.kt | Main screen, editor, menus, flows, undo/redo |
| CropScreen.kt | Crop / rotate + image loading |
| Screens.kt | Recent list, Settings, My prompts, AI preview |
| OcrEngine.kt / TextReflow.kt | ML Kit text recognition, paragraph re-joining |
| DocFormat.kt / FormattedTransformation.kt | Paragraph + word-level formatting model and rendering |
| Exporter.kt | .txt / .docx export |
| ReportFormatter.kt | Offline daily-report formatter |
| Masker.kt | Hide / restore names & IDs |
| GeminiClient.kt | Gemini API call |
| DriveUploader.kt | Google Drive upload |
| Store.kt | Recent storage, prompts, settings |
| Theme.kt | Colours, shapes, Inter typography |
