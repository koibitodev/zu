# Verification

The host script checks Linux primitives used by the implementation. It is not an Android instrumentation test or a build of the provider.

Before publishing, use an Android 15 disposable test installation and verify:

- Build, load and apply both bundles to the exact original APKs.
- Verify disabled and unauthorized access, different signing keys, certificate change, revocation, independent root controls and Prefix read-only default.
- Verify root and traversal rejection, encoded separators, symbolic-link ancestors, special file rejection and protected root deletion.
- Browse hidden files and metadata, create files and folders, rename, copy/move, search, recursive delete, file and directory size, free space.
- Copy large files in both directions, cancel partway through an overwrite, kill the client during an upload, fill disk, and verify original hashes and mode bits.
- Verify editor save, favorites after restart, permissions, symlinks and terminal launch.
- Verify compression/extraction workflows, stock features and existing plugins. Direct native archive writes are not implemented by this initial branch.
- Attempt the same calls from an unauthorized APK and verify no data is disclosed.

Do not publish a release until the build and device acceptance tests pass.
