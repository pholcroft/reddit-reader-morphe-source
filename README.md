# Reddit Reader for Morphe

Reddit Reader gives the official Reddit Android app a Compact feed and simpler comment threads. It targets **Reddit 2026.49.0** (`com.reddit.frontpage`).

## Add to Morphe Manager

Tap [Add Reddit Reader to Morphe](https://morphe.software/add-source?github=pholcroft/reddit-reader-morphe-source) on Android, or paste this URL in **Sources → + → Remote**.

```text
https://github.com/pholcroft/reddit-reader-morphe-source
```

In the Reader source card, enable **Pre-release patches** and **Experimental app versions** to show the Reddit 2026.49.0 target. Select **Reddit Reader** when patching the original split APK bundle. You can also [download the `.mpp`](https://github.com/pholcroft/reddit-reader-morphe-source/releases/download/v0.1.0/reddit-reader-0.1.0.mpp) and import it from **Sources → + → Local**. [Morphe source documentation](https://github.com/MorpheApp/morphe-manager/blob/main/docs/patch-sources.md)

## Build

Use [build-reader-bundle.py](scripts/build-reader-bundle.py) with the original Morphe `.mpp`, Morphe Desktop 2.7.0 JAR, JDK 21, Gradle 9.8.2 `lib` directory, and Android SDK platform and build-tools 36. Run `--help` for the arguments. The script checks the upstream bundle's SHA-256 before compiling the Reader patch.

The Reader source and build script in this repository are the changes layered onto Morphe Patches v2.6.0-dev.10. The upstream tag contains the corresponding upstream source. See [LICENSE](LICENSE) and [NOTICE](NOTICE). [Pinned upstream source and release](https://github.com/MorpheApp/morphe-patches/releases/tag/v2.6.0-dev.10)
