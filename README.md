# RaOS Auto

YouTube, Netflix and Shahid on the car's screen through Android Auto, from their own websites and with your own account.

**Download:** [RaOS-Auto.apk](https://github.com/r3hd/raos-auto/releases/download/latest/RaOS-Auto.apk)

## Building

JDK 17, the Android SDK and NDK, and the submodules (`git clone --recurse-submodules`).

```bash
NO_GS=true ./gradlew fermata:packageAutoReleaseUniversalApk -PABI=arm64-v8a "-PAPP_NAME=RaOS Auto"
```

## Licence and credits

GNU General Public License v3.0, see [LICENSE](LICENSE). RaOS Auto is a modified version, changed since December 2026,
of Fermata Auto 2.0.3, copyright Andrey Pavlenko (https://github.com/AndreyPavlenko/Fermata), under the same licence.
It comes without any warranty. The Readex Pro font is under the [Open Font License](licenses/ReadexPro-OFL.txt).
