# Music Persona

Native Android hybrid music-player project using Kotlin and Jetpack Compose.

First build includes local audio scanning via MediaStore, playback with AndroidX Media3 ExoPlayer, a navy-blue Library/Discover interface, and GitHub Actions APK builds.

The supplied YouTube Music scraper is a Node.js CLI, not an Android SDK or HTTP API. It needs backend adaptation before online search/catalogue can be connected. This build marks online features as not configured; it does not pretend streaming works. Do not embed scraper cookies or API keys in the APK. Online playback/downloads must comply with platform terms and copyright permissions.

Push to main or run the Build Music Persona APK workflow. Download the Music-Persona-debug artifact.