# ZArchiver patches

A ZArchiver-only source distribution derived from [hxreborn/morphe-patches](https://github.com/hxreborn/morphe-patches), compatible with the Morphe patching ecosystem. Contains material by hxreborn. This is a modified derivative, not an official ZArchiver or Morphe project.

Upstream snapshot: 1.107.0 (December 17, 2026). The standalone bundle defaults to version 1.0.4.

## Supported application

- Package: `ru.zdevs.zarchiver`
- APK version: 1.0.10 (version code 101035)
- The original signing certificate and app compatibility requirements are unchanged.

| Patch | Purpose |
|---|---|
| Archive image thumbnails | Enables image thumbnails inside archives |
| Edit files in archives | Saves changes to local ZIP, 7z and TAR archives (Android 6+) |
| Saved passwords | Saves and reuses archive passwords (Android 6+) |
| Unlock themes | Enables six color themes in settings |
| File manager extras | Shizuku package preference, configurable action menus, Termux launch and local Trash |

### File manager extras

- Settings → Root → Shizuku package name: the configured package is queried for installation, including renamed packages that are not visible through launcher queries. The existing Shizuku/Sui permission and binder protocol is preserved. The connection-status preference distinguishes package discovery from live binder delivery. Restart ZArchiver and re-enable its root/Android-data option after updating a package; a modified manager must still support the original Shizuku client protocol.
- Settings → Interface (GUI): separate controls for long-press files/folders, selected items, single-tap file actions, directory actions, Tools, New, Add and Selection submenus. Check/uncheck actions, move them up/down and save; Reset restores stock ordering. Native availability still applies, and Settings stays accessible. All settings use the application's default SharedPreferences and are included in its existing backup/restore.
- Open in Termux: available in the directory menu, including the selection action mode. Supports local/root filesystem paths and mapped primary-storage SAF paths; Termux itself must have permission to read the directory. Uses the official RunCommandService, with a new foreground Bash session and the current working directory. Set `allow-external-apps=true` in `~/.termux/termux.properties`, run `termux-reload-settings`, grant the Run command permission, and retry. Standard Termux package only.
- Open Editor: launch ZArchiver's own text editor for a single file (local, root or supported SAF). Known media, archives and binary extensions are excluded case-insensitively; unknown or extensionless names are allowed. Add custom exclusions in GUI → Editor excluded extensions, separated by spaces (leading dots optional). Native editor limits, including 10 MB, remain unchanged. Archive entries and plugin paths are not opened by this new standalone action.
- Trash: appears beside the native Delete action when applicable, and in Tools for a selection. Uses a distinct icon and optional GUI → Confirm before moving to Trash (off by default). Moves supported files to `/storage/emulated/0/.trashcan/<unique-id>/<original-name>` without replacing items, copying or permanently deleting originals. Successful moves are silent; failures are reported. The affected file panels refresh immediately using the native file-operation completion path, preserving scroll position. Unavailable or failed moves leave originals intact. Only direct local primary-storage moves are supported.
- Fixed the existing license-resource lookup for Morphe patcher 2.9.0; the compatibility minimum Android SDK is corrected to 23 to match the supplied APK. The native archive update JNI symbol was verified in its arm64 libcontrol.so.
- Runtime and patch-application validation are still required on stock version 1.0.10 (101035). Do not use the extras patch with unverified newer versions.


## Build with GitHub Actions

1. Extract this archive and push the contents of the `Zarchiver/` directory (including `.github/`) to your own GitHub repository.
2. Make sure Actions are enabled.
3. From the Actions tab, select **Build ZArchiver patches**, then **Run workflow**. Optionally supply a bundle version.
4. Download the workflow artifact. It contains the `.mpp` bundle and its generated `patches-list.json`.

For a GitHub Release, tag the desired commit and push the tag:

```sh
git tag v1.0.0
git push origin v1.0.0
```

Any push of a version tag matching `v*` triggers the workflow; the suffix must be a version like `1.0.0` or `1.0.0-beta.1`. The tag's version controls the bundle filename and internal metadata. A manual run on a branch uploads an artifact only. A successful tag build also publishes (or updates) a GitHub Release.

The workflow uses Java 21, Gradle via the original wrapper, Android SDK platform 36, and the upstream Morphe patcher dependencies. It does not use npm, semantic-release, issue automation, or upstream signing keys. The produced bundle is unsigned; use a separate signing process if your chosen client requires signing.

### Package registry access

The upstream Gradle plugin and libraries come from the Morphe GitHub Packages registry. The workflow first uses the repository's automatic GitHub token. If the registry rejects it (for example, with HTTP 401 or 403), create repository Actions secrets:

- `MORPHE_PACKAGES_TOKEN` — a GitHub token with `read:packages` and access to the required upstream packages.
- `MORPHE_PACKAGES_USER` — the username associated with that token, if different from the workflow actor.

No tokens need to be stored in the source tree.

## Build locally

Install JDK 21 and Android SDK platform 36, set `ANDROID_HOME` or configure your Android SDK in `local.properties`, and put registry credentials in your private Gradle user properties (`~/.gradle/gradle.properties`), if required:

```properties
gpr.user=YOUR_GITHUB_USERNAME
gpr.key=YOUR_GITHUB_TOKEN
```

Then run:

```sh
chmod +x gradlew
./gradlew :patches:generatePatchesList --no-daemon --no-configuration-cache -Pversion=1.0.0
```

Output: `patches/build/libs/patches-1.0.0.mpp`. The patch-list generator also refreshes patch metadata. Change the version as needed.

## Source layout / where to add features

```text
patches/src/main/kotlin/app/morphe/patches/
  zarchiver/
    archives/         # Archive editing and thumbnails
    passwords/        # Saved password hooks
    theme/            # Theme unlocking and FAB contrast
    PreferenceEdits.kt
  shared/
    compat/           # Only ZArchiver compatibility
    misc/
      extension/     # Extension hooks and license resources
      smali/          # Smali assembly and bytecode helper functions

extensions/zarchiver/
  src/main/java/app/hxreborn/extension/zarchiver/
    archives/         # Injected archive editing implementation
    passwords/        # Injected password storage and dialog UI
  edit-archives/classes.list
  saved-passwords/classes.list
  unused.list

config/extension/     # Shared Android payload manifest/build script
patches/src/tools/    # DEX payload stripping and patch catalog writer
gradle/              # Wrapper and external dependencies
.github/workflows/   # Single build/release workflow
```

- For a new bytecode or resource patch, create a Kotlin file under `patches/.../zarchiver/`, define a named `patch { ... }`, and use `compatibleWith(AppCompatibilities.ZARCHIVER)`.
- For runtime Java functionality, add the class under `extensions/zarchiver/src/main/java/`. Add its compiled class name (slash-separated without the extension) to the appropriate `classes.list`. If a new payload is needed, create another payload folder with its own `classes.list` and extension hook, following the two existing examples. The original class verification task detects missing, duplicate, or unlisted compiled classes.
- Keep the license dependency when adding new extension hooks. The bundle includes the required notices.
- Update the compatibility target only after checking fingerprints and patching against the intended APK.

## Validation

The dedicated source directories, compatibility entry, shared import dependencies and payload class lists were inspected, and the archive was checked for unrelated app source. The local Gradle build could not run because the environment could not download its Gradle distribution. The workflow retains the upstream Android API and payload class verification steps and checks the finished bundle and patch metadata. An actual APK patching test remains necessary.

## License

The original GPL-3.0 license, NOTICE and third-party license have been preserved. See [LICENSE](LICENSE) and [NOTICE](NOTICE).

### 1.0.4

Theme-aware menu vectors, scoped Android/data and Android/obb header color for authorized access, improved Trash eligibility and Shizuku status. System/root access indicators remain unchanged.

## Termux integration (development)

The Termux integration patch registers one native virtual storage location named Termux, with `home` and `usr` beneath it, using the companion provider in koibitodev/termux. Existing plugin file operations are reused, with a dedicated transactional copy-to-Termux path. In patched Termux Settings enable File Manager Integration and explicitly authorize the installed ZArchiver certificate. Both apps retain their package names and do not need matching signing keys.

This branch is an unverified development implementation for ZArchiver 1.0.10, versionCode 101035. No release is intended until build, patch application and Android runtime acceptance tests pass. Source includes a native text-editor save hook using staged transactions, Linux permission and symbolic-link controls, persistent Termux favorites and requested-directory session launch. Direct archive write integration, native symlink icons/traversal, and cancellation/regression verification remain incomplete. Use only disposable test files. The build could not run locally because the Gradle distribution download was blocked.
