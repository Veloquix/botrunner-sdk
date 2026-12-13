# BotRunner SDK for Python

Handle Veloquix BotRunner webhooks in a Python app. Requires Python 3.11 or later.

## Install

```sh
python -m pip install --extra-index-url https://code.veloquix.com/api/packages/Veloquix/pypi/simple/ veloquix-botrunner
python -m pip install uvicorn
```

## Receive a webhook

Set `BOTRUNNER_ACCOUNT_ID` and `BOTRUNNER_APPLICATION_ID` to your bot's IDs, then save this as `front_desk.py`. The bot asks callers for their name and uses the answer.

```python
import os

from veloquix_botrunner import BotRunner, CallReceived, Conversation, StringAnswerReceived

bot = BotRunner(
    account_id=os.environ["BOTRUNNER_ACCOUNT_ID"],
    application_id=os.environ["BOTRUNNER_APPLICATION_ID"],
)


def front_desk(conversation: Conversation) -> None:
    match conversation.event:
        case CallReceived():
            conversation.ask("ask-name", "Who am I speaking with?").accept_text()
        case StringAnswerReceived(value, question_name="ask-name"):
            conversation.say("greeting", f"Nice to meet you, {value}.")
            conversation.end("goodbye")


app = bot.asgi(front_desk)
```

Run `uvicorn front_desk:app` and give Veloquix your public HTTPS webhook URL, such as `https://your-host/`. Call your bot to try it.

See the [Python guide](https://code.veloquix.com/Veloquix/botrunner-sdk/src/branch/trunk/python/Guide.md) for more question types, conversation state, handoffs, and hosting with FastAPI or Flask.
