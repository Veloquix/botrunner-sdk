# BotRunner SDK for Python

Build voice, text and web chat bots on the Veloquix BotRunner platform.

BotRunner runs the conversation: it answers the call, speaks, listens, and sends messages. Your bot
decides what happens next. Every time something happens (a call arrives, the caller answers a
question, a chat message comes in) BotRunner POSTs to your webhook, and you reply with what to do.
This SDK receives those calls, checks they really come from BotRunner, and gives you a
`Conversation` to work with.

Requires Python 3.11 or later. Fully type-annotated.

## Install

The package is served from the Veloquix package registry:

```sh
pip install --extra-index-url https://code.veloquix.com/api/packages/Veloquix/pypi/simple/ veloquix-botrunner
```

## Quick start

With FastAPI (or any other ASGI framework):

```python
import os

from fastapi import FastAPI
from veloquix_botrunner import (
    BotRunner,
    CallReceived,
    Conversation,
    InvalidAnswerReceived,
    StringAnswerReceived,
)

bot = BotRunner(
    account_id=os.environ["BOTRUNNER_ACCOUNT_ID"],
    application_id=os.environ["BOTRUNNER_APPLICATION_ID"],
)


async def front_desk(conversation: Conversation) -> None:
    match conversation.event:
        case CallReceived():
            conversation.say("greeting", "Thanks for calling.")
            conversation.ask("ask-name", "Who am I speaking with?").accept_text()

        case StringAnswerReceived(value, question_name="ask-name"):
            conversation.variables["name"] = value
            conversation.say("thanks", f"Nice to meet you, {value}.")
            conversation.end("goodbye")

        case InvalidAnswerReceived():
            conversation.ask("ask-name", "Sorry, I missed that. What's your name?").accept_text()


app = FastAPI()
app.add_route("/botrunner", bot.asgi(front_desk), methods=["POST"])
```

With Flask (or any other WSGI framework), the handler is a plain function:

```python
from flask import Flask
from werkzeug.middleware.dispatcher import DispatcherMiddleware


def front_desk(conversation: Conversation) -> None: ...  # the same body as above


app = Flask(__name__)
app.wsgi_app = DispatcherMiddleware(app.wsgi_app, {"/botrunner": bot.wsgi(front_desk)})
```

`bot.asgi(...)` and `bot.wsgi(...)` are ordinary ASGI and WSGI applications, so they can be mounted
anywhere those are accepted.

Give Veloquix the public URL of that endpoint (`https://your-host/botrunner`) as your bot's webhook.
Your account id and application id are shown with the bot's settings.

## How a turn works

1. BotRunner calls your handler with a `Conversation`.
2. `conversation.event` says what happened. `conversation.last_action` is the name of the action it
   relates to, which is why every action you queue takes a name.
3. You queue actions (`say`, `ask`, `end`, ...). They run in order once your handler returns.
4. Anything you changed in `variables` or `tags` is saved with the conversation.

A question waits for the person, so make it the last thing you queue in a turn. If a live phone call
is left with nothing to do, you get a `Stalled` event and one chance to say something before
BotRunner hangs up.

A handler is any callable that takes the conversation. It can be `async` when it is served through
`bot.asgi` or `bot.handle_async`; `bot.wsgi` and `bot.handle` run plain functions only and raise a
`BotRunnerError` for an `async` one.

## Asking questions

`ask` returns the question so you can chain what it accepts:

```python
conversation.ask("ask-zip", "What's your ZIP code?").accept_number(min_length=5, max_length=5)

conversation.ask("menu", "Say billing or press 1. Say support or press 2.").accept_menu(
    MenuOption("1", ["billing"]), MenuOption("2", ["support"])
).allow_help()

conversation.ask("confirm", "Is that right?").accept_yes_no()

# Web chat controls
conversation.ask("pick", "Which order?").show_choices(Choice("A-1", "Tea set"), Choice("A-2", "Mugs"))

# Let BotRunner interpret a free-form answer for you
conversation.ask("reason", "How can we help today?").accept_natural_language(
    intents=[NlpIntent("cancel", "Wants to cancel"), NlpIntent("billing", "Has a billing question")],
    entities=[NlpEntity("orderId", "The order number", "integer")],
)
```

| You accept                | You receive                                                        |
|---------------------------|--------------------------------------------------------------------|
| `accept_text`             | `StringAnswerReceived`                                             |
| `accept_number`           | `NumericAnswerReceived`                                            |
| `accept_yes_no`           | `YesNoAnswerReceived`                                              |
| `accept_menu`             | `DtmfAnswerReceived`                                               |
| `accept_natural_language` | `NlpAnswerReceived`                                                |
| `allow_help` / `allow_dont_know` / `allow_wait` | `UserWantsHelp` / `UserDoesntKnow` / `UserNeedsTime` then `UserIsReady` |
| anything, unusable answer | `InvalidAnswerReceived` (silence, noise, or no match)              |

## Variables and tags

Variables are named text values that live as long as the conversation. Read and write them like a
dictionary; the SDK works out what changed.

```python
conversation.variables["name"] = "Dana"
name = conversation.variables.get("name")  # None when not set

conversation.variables.set("card", number, sensitive=True)  # kept out of transcripts
conversation.variables.set("tier", "gold", share_with_agent=True)  # shown to a human agent on handoff

conversation.variables.set("order", {"id": 42, "items": ["tea"]})  # stored as JSON
order = conversation.variables.get_json("order")
visits = conversation.variables.get_int("visits")

del conversation.variables["scratch"]

conversation.tags.add("billing")
```

`variables` is a `MutableMapping[str, str]` and `tags` a `MutableSet[str]`, so everything you would do
with a `dict` or a `set` works. `get_int`, `get_float`, `get_bool` and `get_json` read a value back as
that type.

Use `placeholder.variable("name")` inside any text BotRunner speaks or sends to have the variable's
value filled in at that moment, and `placeholder.secret("api-key")` for an application secret.

Some settings are kept in the conversation too, as plain properties: `language`, `time_zone`,
`failures` (a counter for your own retry logic), `save_customer_history`,
`customer_history_details`, `park_conversation` and `parking_minutes`.

## Routing a larger bot

`BotRouter` sends each turn to a function, so the bot does not become one long `match`:

```python
router = BotRouter()


@router.on_start  # first turn of a conversation
def greet(conversation: Conversation) -> None: ...


@router.on("ask-name")  # what follows the action named "ask-name"
def handle_name(conversation: Conversation) -> None: ...


@router.on_event(ConversationEnded)  # an event class, whatever came before
def save_notes(conversation: Conversation) -> None: ...


@router.otherwise
def fallback(conversation: Conversation) -> None: ...


app.add_route("/botrunner", bot.asgi(router), methods=["POST"])
```

## Languages

`conversation.language` is the language the bot speaks and listens in; it starts as `en-US`.
Language codes are in `Languages`, e.g. `Languages.Spanish.MEXICO`. To keep your wording per
language, pass a `MessageCatalog` as `BotRunner(messages=...)` at startup and read it with
`conversation.text("greeting")`:

```python
messages = MessageCatalog({"greeting": {"en-US": "Hello", "es-MX": "Hola"}})
bot = BotRunner(account_id=..., application_id=..., messages=messages)
```

## Who is on the other end

For web chat, email and text conversations, `conversation.sender` describes the person. The identity
members (`id`, `name`, `email`, `phone`, `attribute(...)`) are only filled in when
`sender.is_verified` is true. Everything else there is supplied by the sender and proves nothing.

For calls, `conversation.user_number` and `conversation.bot_number` are the two phone numbers.

## Handing off

```python
conversation.say("hold", "Let me get someone for you.")
conversation.dial_skill("find-agent", "reception")
# next turn: ConnectionMade -> conversation.connect("bridge"), or ConnectionMissed -> take a message
```

`enter_queue` holds the caller in a call queue, `connect_with_translation` bridges with live
translation, `transfer_to_bot` hands the caller to another of your bots, and `record_message` takes a
voicemail.

## Language models

Hand part of the conversation to a language model by queueing an `LlmChat`. You describe the job
and the ways it can end; the model talks to the person and comes back with an `LlmComplete` event.

```python
conversation.add(
    LlmChat(
        name="book",
        prompt=Prompt(
            topic="Book an appointment for the caller.",
            tools=[RequestInput()],
            outcomes=[
                ExpectedOutcome.values(
                    "BOOKED",
                    "Booked",
                    "An appointment was agreed.",
                    Field("day", "The day"),
                    Field("time", "The time"),
                )
            ],
        ),
    )
)

# later
match conversation.event:
    case LlmComplete(outcome) if outcome and not outcome.is_failure:
        day = outcome.values["day"]
```

Add `FunctionCall` tools to let the model call your code: you receive `LlmToolCalls` and reply with
`conversation.answer_tool_calls(...)`. `LlmOnePass` runs the model once on a piece of text without
talking to the person, and `conversation.analyze(...)` is a lighter way to classify or extract from
text you already have.

## Secrets and files

Secrets and files attached to your application are listed in `conversation.secret_names` and
`conversation.files`. Fetch them with your bot's own application token:

```python
api_key = await conversation.aget_secret(application_token, "crm-key")
prompt = await conversation.aget_file(application_token, "prompts/support.json")
```

`get_secret`, `get_secrets` and `get_file` do the same from a plain function. They make a blocking
network call, so use the `aget_…` forms inside an `async` handler.

## Hosting without a web framework

`bot.handle` and `bot.handle_async` do the same work with no web framework, for a serverless function
or anything else that can receive an HTTP POST:

```python
result = await bot.handle_async(authorization_header, request_body, handler)
# reply with result.status_code and, when not None, result.body as application/json
```

`bot.asgi(handler)` is also a complete ASGI application, so `uvicorn my_bot:app` serves it on its own.

## Testing your bot

`Conversation.from_json` builds a conversation from a webhook body without any network or
authentication, and `to_response_json` shows what would be sent back:

```python
conversation = Conversation.from_json(Path("call-received.json").read_text())
front_desk(conversation)

assert conversation.actions[-1].name == "ask-name"
```

Sample webhook bodies are in the `spec/fixtures` folder of the
[SDK repository](https://code.veloquix.com/Veloquix/botrunner-sdk).

## Security

Every call is refused with `401` unless it carries a valid, unexpired token issued for your account
and application. Serve the webhook over HTTPS. If one endpoint serves several bots, pass
`BotRunner(authorize=...)` to decide which account and application pairs to accept. Refused calls are
logged at warning level to the `veloquix_botrunner` logger.

## License

MIT
