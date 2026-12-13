# BotRunner SDK for Express

Mount a BotRunner webhook in an Express 4.17+ or 5 app. Requires Node.js 20 or later and ES modules.

## Install

```sh
npm config set @veloquix:registry https://code.veloquix.com/api/packages/Veloquix/npm/ --location=project
npm install express @veloquix/botrunner @veloquix/botrunner-express
```

## Receive a webhook

Set `BOTRUNNER_ACCOUNT_ID` and `BOTRUNNER_APPLICATION_ID` to your bot's IDs. This route greets a caller and ends the call.

```js
import express from "express";
import { createBotRunner } from "@veloquix/botrunner";
import { botRunnerExpress } from "@veloquix/botrunner-express";

const bot = createBotRunner({
  accountId: process.env.BOTRUNNER_ACCOUNT_ID,
  applicationId: process.env.BOTRUNNER_APPLICATION_ID,
});

const app = express();
app.post("/botrunner", botRunnerExpress(bot, (conversation) => {
  if (conversation.event.type === "CallReceived") {
    conversation.say("greeting", "Thanks for calling.");
    conversation.end("goodbye");
  }
}));
app.listen(3000);
```

Give Veloquix your public HTTPS webhook URL, such as `https://your-host/botrunner`. The adapter accepts requests before or after `express.json()` and passes handler errors to Express.

See the [BotRunner SDK quick start](https://code.veloquix.com/Veloquix/botrunner-sdk/src/branch/trunk/npm/packages/botrunner) for writing a bot that handles replies.
