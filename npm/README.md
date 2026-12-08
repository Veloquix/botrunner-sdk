# BotRunner SDK for TypeScript and JavaScript

An npm workspace with two packages:

| Package | What it is |
|---------|------------|
| [`@veloquix/botrunner`](packages/botrunner) | The SDK. Works with any web framework or none. |
| [`@veloquix/botrunner-express`](packages/botrunner-express) | A thin adapter for Express 4 and 5. |

Start with the [SDK's README](packages/botrunner/README.md).

## Working on the SDK

Requires Node.js 20 or later. Run these from this folder:

```sh
npm ci           # install
npm run check    # typecheck, lint and test both packages
npm run build    # compile both packages to their dist folders
```

The tests read the shared fixtures in [`../spec`](../spec). After `spec/languages.json` changes, run
`npm run generate -w @veloquix/botrunner` to rewrite `src/languages.ts`.

The C# SDK in [`../csharp`](../csharp) is the reference implementation; this is a port of it.
