# BotRunner SDK for JavaScript and TypeScript

Handle Veloquix BotRunner webhooks in JavaScript or TypeScript. Requires Node.js 20 or later. The package uses ES modules and includes TypeScript types.

## Install

```sh
npm config set @veloquix:registry https://code.veloquix.com/api/packages/Veloquix/npm/ --location=project
npm install @veloquix/botrunner
```

## Receive a webhook

Set `BOTRUNNER_ACCOUNT_ID` and `BOTRUNNER_APPLICATION_ID` to your bot's IDs, then save this as `front-desk.mjs`. The bot asks callers for their name and uses the answer.

```js
import { createServer } from "node:http";
import { createBotRunner } from "@veloquix/botrunner";

const bot = createBotRunner({
  accountId: process.env.BOTRUNNER_ACCOUNT_ID,
  applicationId: process.env.BOTRUNNER_APPLICATION_ID,
});

function frontDesk(conversation) {
  const event = conversation.event;
  if (event.type === "CallReceived") {
    conversation.ask("ask-name", "Who am I speaking with?").acceptText();
  } else if (event.type === "StringAnswerReceived" && event.questionName === "ask-name") {
    conversation.say("greeting", `Nice to meet you, ${event.value}.`);
    conversation.end("goodbye");
  }
}

createServer(bot.node(frontDesk)).listen(3000);
```

Run `node front-desk.mjs` and give Veloquix your public HTTPS webhook URL, such as `https://your-host/`. Call your bot to try it.

See the [JavaScript and TypeScript guide](https://code.veloquix.com/Veloquix/botrunner-sdk/src/branch/trunk/npm/packages/botrunner/Guide.md) for more question types, conversation state, handoffs, and hosting options. For Express, use the [Express adapter](https://code.veloquix.com/Veloquix/botrunner-sdk/src/branch/trunk/npm/packages/botrunner-express).
