# ZU Scripts — API 1

This is a reference for generating JavaScript automation for the ZArchiver 1.0.10 Scripts patch. Give this file to an AI and describe the automation you want. Ask it to return one complete UTF-8 .js file with the metadata below and only the API described here. Do not invent Node.js, browser, Android or shell APIs. Separately list the permissions to approve in Settings; never put permissions in metadata.

## Install and approve

Open Settings > Scripts (the entry appears in the existing settings fragment). Create or edit a script there, or copy the file to `/storage/emulated/0/.0/zu/scripts/`. Rescan. Files with valid metadata are discovered automatically on scan, but cannot execute until their exact SHA-256 content is approved. Changes revoke approval on scan. In Manage > Permissions and triggers, grant only required permissions and enable automatic triggers if desired. Use Run now or the main file manager's Run script menu for manual execution.

## Metadata

```js
// ===START===
// @name Organize
// @description Organize the current directory.
// @version 1.0.0
// @author Your name
// @api 1
// @trigger manual
// ===END===

debug.log("Running in " + za.cwd());
```

Only @name is required. Header must be at the beginning, with unique supported keys. @trigger defaults to manual and accepts a comma/space-separated list. Unknown metadata and triggers are rejected. Maximum file size: 256 KiB; UTF-8 only.

## Events

| Trigger | Meaning |
| --- | --- |
| manual | User selected Run script / Run now |
| onDirectoryOpen | Active local panel changes directories |
| onDirectoryCreate | A directory is created or moved into the watched directory |
| onFileCreate | A file is created or moved into the watched directory |
| onDirectoryDelete | Directory removed (when the OS supplies the directory flag) |
| onFileDelete | File removed |

`event.type`, `event.path`, `event.directory`, `event.name` are immutable string fields. For manual and directory-open events, path is the current directory. Events are foreground local panel FileObserver notifications, not transaction-level ZArchiver callbacks. External changes can trigger them as well. The observer watches one active local directory, not its descendants, and does not guarantee delivery for SAF, archives, Termux, Shizuku-only paths or inactive panels. Script-generated notifications while a script is running are ignored to reduce loops; events delivered afterwards may still occur. Make all scripts idempotent.

## API

All calls are synchronous and throw Error on denial or failure. Use try/catch when appropriate. Path arguments are absolute paths or paths relative to the current directory. Files are restricted to primary shared storage and Android's existing access permissions. The script directory and private app config are protected. Sudo grants every exposed permission, not Android root, arbitrary commands or Shizuku access.

| API | Result | Permission |
| --- | --- | --- |
| fs.exists(path) | boolean | read |
| fs.isDirectory(path) | boolean | read |
| fs.list(path) | sorted array of names (max 5,000) | read |
| fs.readText(path) | UTF-8 text (max 1 MiB) | read |
| fs.mkdir(path) | true; creates parents | write |
| fs.writeText(path,text,overwrite=false) | true; existing files refused by default, max 1 MiB | write |
| fs.rename(from,to) | true; destination must not exist | rename |
| fs.delete(path) | true; file or empty directory only | delete |
| za.cwd() | current directory string | none |
| za.refresh() | true; schedules file-list refresh | refresh |
| ui.toast(message) | true | ui |
| debug.log(message) | true; appends timestamped entry | log |

No network, native reflection, shell, raw Android access, module imports, timers or Node APIs. QuickJS creates a new 32 MiB runtime per invocation, with a 512 KiB JS stack, approximately five-second JS execution deadline and at most 150 API calls. Host file operations can take longer than the JS timeout. Run queue is bounded. There is no persistent JS global state across runs.

## Debug logs

Settings > Scripts > Debug logs shows the latest private log. Export creates a text document through Android SAF containing the current and previous rotated log. Standard events include discovery, invalid metadata, approval, revoke, pending, execution, success, failure, denied calls and queue overflow. Custom debug.log entries are labeled SCRIPT and include the script's name. Never log credentials or sensitive contents.

## Example

See `examples/rust-project.js`. Approve read, write, rename, refresh and log, and enable automatic triggers. In a local directly accessible folder, create `hello-r`. The script checks the name and destination, renames it to `hello`, creates Cargo.toml and src/main.rs, cli.rs, utils.rs, logs changes, then refreshes. This is not transactional; if a file operation fails after rename, inspect the log and complete the remaining files manually. No existing files are overwritten.

## AI generation checklist

- Provide complete metadata and a single script; list required permissions separately.
- Use the exact event and API names above.
- Validate filenames and check collisions before destructive operations.
- Do not assume root or SAF access.
- Use clear error messages and explicit overwrite only when requested.
- Avoid endless loops and recursive triggering.
