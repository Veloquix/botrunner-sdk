The BotRunner SDK, build {version}, for C#, TypeScript, Python, Go and Java.

Most people install from this site's registries, and the [README](https://code.veloquix.com/Veloquix/botrunner-sdk#installing-from-this-registry) shows how. Each ecosystem writes the version in its own form: `{npm}` on npm, `{go}` for Go, `{version}` everywhere else.

The files attached here are the same packages, for downloading by hand:

| Files | What they are |
|---|---|
| `Veloquix.BotRunner.{version}.nupkg` | The SDK for C# / .NET |
| `veloquix-botrunner-{npm}.tgz`, `veloquix-botrunner-express-{npm}.tgz` | The npm packages, as `npm install ./file.tgz` takes them: the SDK for TypeScript and its Express adapter |
| `veloquix_botrunner-{version}`, as `.whl` and `.tar.gz` | The SDK for Python |
| `botrunner-sdk-go-{go}.zip` | The SDK for Go, as a module zip |
| `botrunner-{version}.jar`, with `-sources.jar`, `-javadoc.jar` and `.pom` | The SDK for Java |

Each file has a detached GPG signature beside it (`.asc`), and `SHA256SUMS` lists them all. To check what you downloaded, import the [Veloquix release key](https://code.veloquix.com/Veloquix/keys), then run these in the folder with the files:

```sh
gpg --verify SHA256SUMS.asc SHA256SUMS
sha256sum --check --ignore-missing SHA256SUMS
```
