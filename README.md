# Reddit Reader for Morphe

Reddit Reader gives the official Reddit Android app a Compact feed and simpler comment threads. The source includes the official Reddit patches from **Morphe Patches 2.6.0-dev.11** plus the **Reddit Reader** patch. Reader supports Reddit **2026.40.0** and **2026.49.0** (`com.reddit.frontpage`).

## Add to Morphe Manager

Tap [Add Reddit Reader to Morphe](https://morphe.software/add-source?github=pholcroft/reddit-reader-morphe-source) on Android, or paste this URL in **Sources → + → Remote**.

```text
https://github.com/pholcroft/reddit-reader-morphe-source
```

Use the refresh button on the source card to load **0.2.0**. In **Apps**, long-press **Reddit**, open **Patch sources**, and select only **Reddit Reader for Morphe** for this app. Reader and the official patches then share one set of dependencies. Patch a fresh original Reddit **2026.40.0** split bundle for the recommended target.

To use Reddit **2026.49.0**, enable **Pre-release patches** and **Experimental app versions** on the Reader source card. You can also [download the `.mpp`](https://github.com/pholcroft/reddit-reader-morphe-source/releases/download/v0.2.0/reddit-reader-0.2.0.mpp) and import it from **Sources → + → Local**. [Morphe source documentation](https://github.com/MorpheApp/morphe-manager/blob/main/docs/patch-sources.md)

## Build

Use [build-reader-bundle.py](scripts/build-reader-bundle.py) with the original Morphe `.mpp`, Morphe Desktop 2.7.0 JAR, JDK 21, Gradle 9.8.2 `lib` directory, and Android SDK platform and build-tools 36. Run `--help` for the arguments. The script checks the upstream bundle's SHA-256 before compiling the Reader patch.

The Reader source and build script in this repository are the changes layered onto Morphe Patches v2.6.0-dev.11. The upstream tag contains the corresponding upstream source. See [LICENSE](LICENSE) and [NOTICE](NOTICE). [Pinned upstream source and release](https://github.com/MorpheApp/morphe-patches/releases/tag/v2.6.0-dev.11)
