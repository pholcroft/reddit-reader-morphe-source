# RIF views preview

The 0.3.0-dev.1 prerelease targets Reddit 2026.40.0 (2640091). See the [setup instructions](README.md#add-to-morphe-manager) for the two independent Morphe switches. Both default to off. The published 0.2.0 bundle lacks these views.

## Visual reference

The implementation uses equivalent Android views derived from the layout and value resources of RiF 5.6.22 in list mode with Large text. Reference files include `threads_list_item.xml`, `threads_list_item_info_layout.xml`, `vote_up_down.xml`, `thumbnail.xml`, `comments_list_item.xml` and the dimensions, colours, strings and plurals under `res/values`. The extension contains no RiF networking, authentication or storage code.

| Element | Preview |
| --- | --- |
| Post | 14sp title, 12sp metadata, 5dp horizontal text padding |
| Votes | 40 × 70dp column, 14dp score |
| Thumbnail | 70 × 70dp |
| Comment | 12sp header, 13sp body, 8dp top gap when actions are closed |
| Nesting | 1dp rule with 5dp left and 4dp right spacing per level |
| Light colours | #cde3f9 bar, #0000ff unread, #551a8b read |

## Integration

- [RifViewsPatch.kt](patches/src/main/kotlin/net/holcroft/morphe/reddit/reader/RifViewsPatch.kt) registers the settings and inserts the view hooks. The feed switch requests Reddit's thumbnail model at the layout getter without overwriting the stored layout. Some per-feed layout overrides may still use Reddit rows.
- The feed hooks run at the start of FeedPostSection and PostPreviewSection. The thread mapper associates title and metadata before Reddit splits them into separate elements. The custom header suppresses the duplicate title only when bound. The user comment lambda supplies comment state and its event sink.
- [Reader.java](extensions/src/main/java/net/holcroft/reader/Reader.java) connects Compose to Android views. [Reddit.java](extensions/src/main/java/net/holcroft/reader/Reddit.java) adapts host state and callbacks to [Row.java](extensions/src/main/java/net/holcroft/reader/Row.java). [ReaderView.java](extensions/src/main/java/net/holcroft/reader/ReaderView.java) builds the rows and action strips. Reddit owns the list, pagination, Glide image loading, viewer, navigation, event handling and reply editor.
- The class names, fields and Compose signatures are build-specific. Recheck the adapters and method fingerprints before adding another Reddit version. The earlier Reader patch retains its own compatibility list.

## Verification on 13 December 2026

Built using [build-reader-bundle.py](scripts/build-reader-bundle.py) with the pinned upstream 2.6.0-dev.11 bundle and the tools listed in the README. The build includes the patch classes for both loaders and the D8-compiled `extensions/reader.mpe`. From the local build directory, with JDK 21 and Android build-tools 36 on PATH, the Desktop test used the following commands.

```powershell
java -Xmx4g -jar morphe-desktop-2.7.0-all.jar patch reddit-2026.40.0-2640091-arm64.apkm --patches reddit-reader-0.3.0-dev.1.mpp --enable "RIF views" --out views4.apk --result-file views4-result.json
python ../reddit-reader-source/scripts/verify-views.py reddit-reader-0.3.0-dev.1.mpp views4-result.json
apksigner verify --verbose views4.apk
zipalign -c -P 16 4 views4.apk
```

The Desktop run applied 92 patches including Reddit Reader and Start as guest. Bundle and rebuilt APK marker checks, APK v2 signature verification and alignment passed. The hashes identify the tested local files. Signing a new build with another key changes the APK digest.

| File | SHA-256 |
| --- | --- |
| reddit-reader-0.3.0-dev.1.mpp | `6AFA2CBDE7AE81D856940C1D90106ECD76E18FEBAEAA46529BF42CFD3601A725` |
| views4.apk | `9AA97BB2CD3C5F3E13FC47D49257454BC04AEA71A0E155AC6FD98E6F49716722` |

Tested in a guest session on an Android 15 Google APIs x86_64 emulator with ARM64 translation, 1080 × 2400 at 420 dpi. Exercised each switch independently, both enabled together, reopening the app, opening a thread from the feed, comment actions, branch collapse and expansion, thread refresh, back navigation, thumbnail opening and swiping between gallery images. An earlier development build had a cold-start input timeout. It did not recur in the final test.

The local test gallery (excluded from the release) compares captures of the same patched Reddit app with the switches off and on. Both sides retain the earlier Reader defaults. This comparison does not establish pixel parity with the original RiF app.

## Remaining differences and testing gaps

Reddit still supplies the surrounding navigation, inline media, some flair and controls, deleted or restricted rows, and complex comments such as links or embedded media. The action strips cover a subset of RiF actions. Some compact models omit author or domain. Labels are in English. The reply editor is outside this preview.

The device test covered light mode and guest browsing. Dark mode, signed-in voting and posting, physical devices and patching through the Android Manager UI remain unverified. The Desktop-signed test APK is for the emulator. Use the local bundle with your existing Morphe signing key for a phone build.
