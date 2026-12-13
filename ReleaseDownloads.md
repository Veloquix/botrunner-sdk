# Release downloads

Each [release](https://code.veloquix.com/Veloquix/botrunner-sdk/releases) includes a NuGet package, npm tarballs, a Python wheel and source archive, a Go module zip, and Maven artifacts. To install a downloaded npm tarball, run `npm install ./<filename>.tgz`.

## Verify a package

Import the [Veloquix release signing key](https://code.veloquix.com/Veloquix/keys). Download `SHA256SUMS` and `SHA256SUMS.asc` alongside the packages you want to verify, then run these commands in the download directory.

```sh
gpg --verify SHA256SUMS.asc SHA256SUMS && sha256sum --check --ignore-missing SHA256SUMS
```

Check that GnuPG reports a good signature from the Veloquix release key and that every package you downloaded is listed as `OK`. Each package also has a detached signature you can verify directly with `gpg --verify <filename>.asc <filename>`.

## Find the package version

The release tag uses `YEAR.MONTH.DAY.BUILD`. Use the package version shown on the release page when pinning a dependency. For example, tag `v2026.12.8.41` maps to these versions.

| Registry | Version |
| --- | --- |
| NuGet, PyPI, Maven | `2026.12.8.41` |
| npm | `2026.1208.41` |
| Go | `v1.20261208.41` |
