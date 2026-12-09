# BotRunner SDK

Build voice, text and web chat bots on the Veloquix BotRunner platform, in the language you already
use.

BotRunner runs the conversation: it answers the call, speaks, listens and sends messages. Your bot
decides what happens next. Every time something happens, BotRunner POSTs to your webhook and you
reply with what to do. Each SDK here receives those calls, checks that they really come from
BotRunner, and hands you a conversation to work with.

| Language   | Package                                               | Folder               |
|------------|-------------------------------------------------------|----------------------|
| C# / .NET  | `Veloquix.BotRunner`                                  | [`csharp/`](csharp)  |
| TypeScript | `@veloquix/botrunner`, `@veloquix/botrunner-express`  | [`npm/`](npm)        |
| Python     | `veloquix-botrunner`                                  | [`python/`](python)  |
| Go         | `code.veloquix.com/veloquix/botrunner-sdk/go`         | [`go/`](go)          |
| Java       | `com.veloquix:botrunner`                              | [`java/`](java)      |

Each folder has its own README with installation, a quick start and the full feature tour.

## The same bot in every language

All five SDKs expose the same ideas under each language's own conventions:

- a **conversation** for the current turn: what just happened, the variables and tags, the transcript
- **events** you switch on: a call arrived, a question was answered, the conversation ended
- **actions** you queue: say, ask, dial, transfer, hand over to a language model, end
- **variables and tags** you read and write like a plain collection; the SDK tracks what changed

The C# SDK is the reference implementation. The others are ports of it and are tested against the
same fixtures in [`spec/`](spec), so they read and write identical JSON.

## Installing from this registry

Packages are published to the package registry of this site.

```sh
# .NET
dotnet nuget add source https://code.veloquix.com/api/packages/Veloquix/nuget/index.json --name veloquix
dotnet add package Veloquix.BotRunner

# npm
npm config set @veloquix:registry https://code.veloquix.com/api/packages/Veloquix/npm/
npm install @veloquix/botrunner

# Python
pip install --extra-index-url https://code.veloquix.com/api/packages/Veloquix/pypi/simple/ veloquix-botrunner

# Go
GOPROXY=https://code.veloquix.com/api/packages/Veloquix/go,https://proxy.golang.org,direct \
GONOSUMDB=code.veloquix.com \
  go get code.veloquix.com/veloquix/botrunner-sdk/go
```

```xml
<!-- Java (Maven) -->
<repository>
  <id>veloquix</id>
  <url>https://code.veloquix.com/api/packages/Veloquix/maven</url>
</repository>

<dependency>
  <groupId>com.veloquix</groupId>
  <artifactId>botrunner</artifactId>
  <version>…</version>
</dependency>
```

## Versions

Every release carries the date it was built and a build counter, `YEAR.MONTH.DAY.BUILD`, and one
build releases all five SDKs together. Each ecosystem writes that stamp in the form its own rules
allow:

| Ecosystem      | Example for build 41 on 8 December 2026 |
|----------------|------------------------------------------|
| NuGet, Maven   | `2026.12.8.41`                           |
| Python         | `2026.12.8.41`                           |
| npm            | `2026.1208.41`                           |
| Go             | `v1.20261208.41`                         |

## Verifying a download

Every release also has a page under
[Releases](https://code.veloquix.com/Veloquix/botrunner-sdk/releases), tagged with its version
(`v2026.12.8.41`), where the packages for all five languages are attached for downloading by hand,
with a detached GPG signature beside each one (`.asc`) and a signed list of SHA-256 checksums.

The same files are in this site's generic package registry, one folder to a language:

```
https://code.veloquix.com/api/packages/Veloquix/generic/botrunner-sdk-<language>/<version>/<file>
```

where `<language>` is `csharp`, `npm`, `python`, `go` or `java`.

Releases are signed with the Veloquix release key. Import it once:

```sh
curl -fsSL https://code.veloquix.com/Veloquix/keys/raw/branch/trunk/KEYS | gpg --import
gpg --fingerprint 7034A2F8299A4D5FB6E078F08280CE2659392D44
```

and check that the fingerprint shown is

```
7034 A2F8 299A 4D5F B6E0  78F0 8280 CE26 5939 2D44
```

Then, in the folder with the files you downloaded:

```sh
gpg --verify SHA256SUMS.asc SHA256SUMS
sha256sum --check --ignore-missing SHA256SUMS
```

The first command confirms the checksum list was signed by that key (`Good signature`); the second
confirms your files match the list.

## License

[MIT](LICENSE)
