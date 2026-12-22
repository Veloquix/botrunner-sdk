# Shared test fixtures

The C# SDK in [`csharp/`](../csharp) is the reference implementation. The SDKs for the other
languages are ports of it, and every SDK's tests run against the files here so that they all read
and write exactly the same JSON.

| File | What it pins down |
|------|-------------------|
| `fixtures/requests/*.json` | Webhook bodies as BotRunner sends them. |
| `fixtures/responses/*.json` | What the SDK must answer for the scenario of the same name. Compared as JSON: formatting and property order do not matter, everything else does. |
| `fixtures/events.json` | One of every event (plus one from the future) to parse. |
| `fixtures/secrets.json` | Sealed secret values and what they open to. |
| `fixtures/dates.json` | Inputs and expected results for digit-only date parsing. |
| `fixtures/tokens.json` | Tokens every SDK must accept or refuse, and whether it may ask for the published keys to decide. Written by `generate_tokens.py` with throwaway keys. |
| `ca.crt` | Veloquix's certificate authority. Each SDK carries a copy, checked against this one, to verify the certificate a token brings with it. |
| `languages.json` | The language catalog each SDK exposes as constants. |

The three scenarios are implemented in `csharp/tests/Veloquix.BotRunner.Tests/ScenarioTests.cs`;
each language repeats them with its own API.

## Changing the wire format

1. Change the C# SDK and its tests.
2. Rewrite the expected responses: `UPDATE_FIXTURES=$PWD/spec/fixtures dotnet test csharp`.
3. Port the change to each language until its tests pass against the new fixtures.
