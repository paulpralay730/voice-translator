# Voice Translator for Android

This app listens to speech in one language and shows and speaks the translation in another. For example, it can turn spoken Chinese into English, or Hindi into Japanese. You can pick from 35 language options.

**How it works**
1. **Listening:** the phone's own speech recognizer, the same one Google voice typing uses, turns what it hears into text.
2. **Translation:** Google ML Kit translates the text on the phone itself. It's free and needs no account or API key. Each language pair downloads a small pack (about 30 MB) the first time, and after that translation works offline.
3. **Speaking:** the phone's text-to-speech reads the translation aloud. You can turn this off.

**Features:** choose the From and To languages, and swap them in one tap so both sides of a conversation can take turns. Live text appears as people speak. "Keep listening" mode starts the mic again after every sentence. Tap a translation to hear it again, long-press any bubble to copy it, and your settings are remembered between launches.

---

## Get the APK built by GitHub (free, no software to install)

1. Sign in at github.com and create a new **public** repository, for example `voice-translator`. Leave "Add a README" unticked.
2. Click **uploading an existing file**. Open the `VoiceTranslator` folder in Finder and drag everything inside it into the upload box, then click **Commit changes**.
   - Finder hides the `.github` folder, which holds the build instructions. To see it, press **Cmd + Shift + .** (period) in Finder, then drag it in too.
   - If the `.github` folder still isn't uploaded, choose **Add file → Create new file**, name it `.github/workflows/build-apk.yml`, paste in the contents of that file from this folder, and click **Commit changes**.
3. Open the **Actions** tab. The "Build Android APK" job starts by itself and takes about 4–6 minutes. Wait for the green tick.
4. Open the **Releases** link on the right side of the repository page (or go to `…/releases`). Inside the newest release, tap **VoiceTranslator.apk** to download it. The easiest way is to open this page on your phone.

## Install on your Android phone

1. Open the downloaded `VoiceTranslator.apk`. Android will ask you to allow installs from this source (Chrome or Files). Allow it, then tap **Install**.
2. Google Play Protect may warn that the app is from an unknown developer. That's normal for apps you build yourself. Tap **More details → Install anyway**.
3. Open **Voice Translator**, choose the languages, tap **Start listening**, and allow microphone access.

## For the best results
- **Chinese speech recognition:** keep the **Google** app up to date. To listen without internet, go to Google app → Settings → Voice → Offline speech recognition and download Chinese (Mandarin).
- **Spoken translations:** go to Settings → System → Languages → Text-to-speech → Google → Install voice data, and add the language you translate into, for example English.
- Hold the phone close to the speaker. In noisy rooms, turn off "Keep listening" and tap the mic for each sentence.
- The translation pack for a new language pair needs internet the first time.

## Change or add languages
The language list is at the top of `app/src/main/java/com/voicetranslator/app/MainActivity.kt`. Each line is one language:
`Lang("Display name", "speech-locale", TranslateLanguage.CODE)`. Commit the change on GitHub, and a new APK is built automatically.

## Using Android Studio instead (optional)
Install Android Studio, choose **Open**, and select the `VoiceTranslator` folder. Wait for the Gradle sync to finish, plug in your phone with USB debugging turned on, and press ▶ Run.
