# BotRunner guide for Python

Start with the [webhook example](README.md) and use these patterns in your handler. See [BotRunner concepts](../Concepts.md) for how turns work and what to trust in a request.

## Questions

`accept_yes_no` produces a `YesNoAnswerReceived` event. Handle `InvalidAnswerReceived` to retry or take another path when BotRunner can't use the answer.

```python
conversation.ask("confirm", "Is that right?").accept_yes_no()
```

For web chat, you can also present a list of choices.

```python
conversation.ask("pick", "Which order?").show_choices(Choice("A-1", "Tea set"), Choice("A-2", "Mugs"))
```

## Conversation state

Variables and tags persist across turns. The SDK sends changes back with your reply.

```python
conversation.variables["name"] = "Dana"
conversation.variables.set("tier", "gold", share_with_agent=True)
conversation.tags.add("billing")
```

Use `sensitive=True` when setting a sensitive variable. `placeholder.variable("name")` inserts a variable into a message at runtime. To localize messages, pass a `MessageCatalog` as `BotRunner(messages=...)` and use `conversation.text("greeting")`.

## Routing turns

Register handlers by event, conversation start, or the name of the last action. The router uses the first match in that order, then the fallback.

```python
router = BotRouter()
router.on_start(greet)
router.on("ask-name", handle_name)
router.on_event(ConversationEnded, save_notes)
router.otherwise(fallback)

app = bot.asgi(router)
```

## Handing off a call

```python
conversation.say("hold", "Let me get someone for you.")
conversation.connect_call_to_skill("to-reception", "reception")
```

BotRunner rings the skill's agents and locations, plays the caller a ring, and joins whoever answers. One `ConnectCallFinished` event follows, and its `outcome` says how it went: `CONNECTED`, `NO_ANSWER`, `REFUSED`, `UNAVAILABLE`, `CLOSED`, `NOT_FOUND` or `CALLER_HUNG_UP`. No `Ready` arrives while the phone rings, and after `CONNECTED` the next event is `ConversationEnded`, because either side hanging up ends the conversation.

To reach one agent or one of the account's locations, name it instead of a skill. A phone number works the same way.

```python
conversation.connect_call("to-pat", ConnectCall.agent(agent_id))
conversation.connect_call("to-downtown", ConnectCall.location(location_id))
```

A caller who hangs up while the phone rings stops the ring. To let it ring on and tell whoever answers, pass the words to say. `ConnectCallFinished` then arrives, as `CALLER_HUNG_UP`, only after they have heard them and been hung up on.

```python
conversation.connect_call_to_skill("to-reception", "reception", polite_hangup="Sorry, the caller hung up.")
```

`dial_skill` and `dial` followed by `connect` do the same work in three steps, for a bot that wants a queue, a word with the agent before the join, or its own rule for hang-ups. With those, handle `ConnectionMade` to connect the caller to the agent and `ConnectionMissed` to try another destination or take a message, and answer the `Ready` that arrives while the phone is still ringing with no actions.

## Language models

Queue `LLMChat` to let a model talk to the caller. Define named outcomes so your handler can decide what to do when it receives `LLMComplete`.

```python
conversation.add(
    LLMChat(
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
```

To let the model call your code, add a `FunctionCall` tool. Handle `LLMToolCalls` and return the results with `answer_tool_calls`.

## Application secrets and files

Pass your bot's application token to retrieve an attached secret or file. Use `get_secret` and `get_file` in synchronous code.

```python
api_key = await conversation.aget_secret(application_token, "crm-key")
prompt = await conversation.aget_file(application_token, "prompts/support.json")
```

## Hosting

The SDK provides ASGI and WSGI apps. With FastAPI, register the ASGI app as a POST route.

```python
from fastapi import FastAPI

app = FastAPI()
app.add_route("/botrunner", bot.asgi(front_desk), methods=["POST"])
```

With Flask, use the WSGI adapter with a synchronous handler.

```python
from flask import Flask
from werkzeug.middleware.dispatcher import DispatcherMiddleware

app = Flask(__name__)
app.wsgi_app = DispatcherMiddleware(app.wsgi_app, {"/botrunner": bot.wsgi(front_desk)})
```

When hosting in a serverless function, pass the signed request's `Authorization` header and body to `bot.handle` or `bot.handle_async`. Send back the returned status and JSON body.

For a webhook that serves multiple bots, use `BotRunner(authorize=...)` to allow the account and application pairs you serve.

## Testing

Use a [sample request](../spec/fixtures) to exercise a handler locally.

```python
conversation = Conversation.from_json(Path("call-received.json").read_text())
front_desk(conversation)

assert conversation.actions[-1].name == "ask-name"
```
