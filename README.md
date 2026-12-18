# PixPress

**Smaller photos, same memories.**

PixPress is an Android app that turns the photos in your **Pictures** folder into WebP files, which are usually much smaller than JPG or PNG. Every night at 3 AM it checks for new photos and converts them too.

## Download

Get **pixpress.apk** from the [latest release](../../releases/tag/latest) and open it on your phone. Inside the app, **About > Check for update** finds and installs newer versions.

## What it does

- Converts JPG, PNG and HEIC (and BMP) to WebP. GIFs are left alone so animations aren't lost.
- Keeps the photo's date, camera and location info, and turns sideways photos upright.
- Deletes each original **only after** the WebP is written, read back and checked.
- If a WebP wouldn't be smaller, the original is kept and not tried again.
- **3 AM nightly check.** If it fails, or doesn't run at all (phone off, battery saver), you get a notification and it runs as soon as it can.
- **Auto-organise** (optional): moves new WebP files into `Pictures/PixPress/<year>/<month>/<category>/`.
  - Date folders work without AI.
  - Category folders (Screenshots, Receipts, Documents, People, Food, Pets, Nature, Places, Memes, Other) need your own AI key: Google Gemini, OpenAI or Anthropic Claude. Without a key, nothing is sent anywhere and photos aren't sorted by category.
- **Gallery:** folders with photo count and size, full-screen viewer with zoom, photo details, share, open with, set as wallpaper, sort, grid size, search.
- **Delete** photos or whole folders (asks first). Deleted photos stay in Recently deleted (hidden folder `.PixPressBin`) for 30 days and can be restored.
- **Convert by folder:** pick folders or photos in the Gallery and convert just those.
- Quality slider, optional max size (4K, 2K, Full HD), optional camera (DCIM) folder.
- Update log with the 5 latest updates, and a Check for update button.

## Permissions

| Permission | Why |
|---|---|
| All files access | Read photos, write WebP files, delete originals. |
| Notifications | Tell you when the 3 AM check fails. |
| Alarms & reminders | Start the check right at 3 AM. |
| Install unknown apps | Only when you tap **Update**. |
| Internet | Only for the update check and, if you add a key, AI sorting. |

## Privacy

Photos never leave your phone unless you add an AI key. With a key, a small 512 px copy of each new photo is sent to the provider you picked, only to choose a category. The key is stored encrypted on your phone.

## Build

GitHub Actions builds every push to `main` and puts the APK on the `latest` release. The signing key is stored in repository secrets (`PIXPRESS_KEYSTORE_B64`, `PIXPRESS_KEYSTORE_PASSWORD`, `PIXPRESS_KEY_ALIAS`, `PIXPRESS_KEY_PASSWORD`), never in the code.

Local build: `./gradlew assembleRelease` (uses a debug key when no signing key is set).

## Adding to the update log

Add a new `AppUpdate` at the top of `UpdateLog.all` in `app/src/main/java/com/zul3/pixpress/ui/UpdateLog.kt`. The app shows the 5 newest.
