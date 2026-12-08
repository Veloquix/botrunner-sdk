# BotRunner SDK for Express

Receives [BotRunner](https://code.veloquix.com/Veloquix/botrunner-sdk) webhook calls in an Express
application. It is a thin adapter over [`@veloquix/botrunner`](https://code.veloquix.com/Veloquix/botrunner-sdk),
whose README covers everything about writing the bot itself.

Requires Node.js 20 or later and Express 4 or 5. ESM-only.

## Install

```sh
npm config set @veloquix:registry https://code.veloquix.com/api/packages/Veloquix/npm/
npm install @veloquix/botrunner @veloquix/botrunner-express
```

## Use

```ts
import express from "express";
import { createBotRunner, type Conversation } from "@veloquix/botrunner";
import { botRunnerExpress } from "@veloquix/botrunner-express";

const bot = createBotRunner({
  accountId: process.env.BOTRUNNER_ACCOUNT_ID,
  applicationId: process.env.BOTRUNNER_APPLICATION_ID,
});

function frontDesk(conversation: Conversation): void {
  conversation.say("greeting", "Thanks for calling.");
}

const app = express();
app.post("/botrunner", botRunnerExpress(bot, frontDesk));
app.listen(3000);
```

Give Veloquix the public URL of that route (`https://your-host/botrunner`) as your bot's webhook.

The handler works whether or not `express.json()` (or another body parser) has already read the
request. Calls that are not from BotRunner, or not for your bot, are answered with `401`; an
unreadable body with `400`. An error thrown by your bot is passed to `next`, so your Express error
handler deals with it.
