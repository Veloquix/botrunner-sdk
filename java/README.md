# BotRunner SDK for Java

Build voice, text and web chat bots on the Veloquix BotRunner platform.

BotRunner runs the conversation: it answers the call, speaks, listens, and sends messages. Your bot
decides what happens next. Every time something happens (a call arrives, the caller answers a
question, a chat message comes in) BotRunner POSTs to your webhook, and you reply with what to do.
This SDK receives those calls, checks they really come from BotRunner, and gives you a
`Conversation` to work with.

Requires Java 21 or later. The only dependency is Jackson.

## Install

```xml
<repositories>
  <repository>
    <id>veloquix</id>
    <url>https://code.veloquix.com/api/packages/Veloquix/maven</url>
  </repository>
</repositories>

<dependency>
  <groupId>com.veloquix</groupId>
  <artifactId>botrunner</artifactId>
  <version>…</version>
</dependency>
```

With Gradle: `implementation("com.veloquix:botrunner:…")`, with the same repository.

The module name is `com.veloquix.botrunner`, for projects that use `module-info.java`.

## Quick start

This uses the HTTP server that ships with the JDK. For Spring Boot or a servlet container, see
[Hosting in a web framework](#hosting-in-a-web-framework).

```java
import com.sun.net.httpserver.HttpServer;
import com.veloquix.botrunner.BotRunner;
import com.veloquix.botrunner.Conversation;
import com.veloquix.botrunner.events.CallReceived;
import com.veloquix.botrunner.events.InvalidAnswerReceived;
import com.veloquix.botrunner.events.StringAnswerReceived;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;

public final class FrontDesk {
    public static void main(String[] args) throws Exception {
        BotRunner bot = BotRunner.builder()
                .accountId(System.getenv("BOTRUNNER_ACCOUNT_ID"))
                .applicationId(System.getenv("BOTRUNNER_APPLICATION_ID"))
                .build();

        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        server.createContext("/botrunner", bot.httpHandler(FrontDesk::handle));
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
    }

    static void handle(Conversation conversation) {
        switch (conversation.event()) {
            case CallReceived call -> {
                conversation.say("greeting", "Thanks for calling.");
                conversation.ask("ask-name", "Who am I speaking with?").acceptText();
            }
            case StringAnswerReceived answer when answer.questionName().equals("ask-name") -> {
                conversation.variables().set("name", answer.value());
                conversation.say("thanks", "Nice to meet you, " + answer.value() + ".");
                conversation.end("goodbye");
            }
            case InvalidAnswerReceived invalid ->
                conversation.ask("ask-name", "Sorry, I missed that. What's your name?").acceptText();
            default -> { }
        }
    }
}
```

Give Veloquix the public URL of that endpoint (`https://your-host/botrunner`) as your bot's webhook.
Your account id and application id are shown with the bot's settings.

A bot is anything that implements `BotHandler`, which has one method,
`void handle(Conversation conversation) throws Exception`, so a lambda or a method reference works.

## How a turn works

1. BotRunner calls your handler with a `Conversation`.
2. `conversation.event()` says what happened. `conversation.lastAction()` is the name of the action
   it relates to, which is why every action you queue takes a name.
3. You queue actions (`say`, `ask`, `end`, ...). They run in order once your handler returns.
4. Anything you changed in `variables()` or `tags()` is saved with the conversation.

A question waits for the person, so make it the last thing you queue in a turn. If a live phone call
is left with nothing to do, you get a `Stalled` event and one chance to say something before
BotRunner hangs up.

Every shortcut such as `say` or `dial` takes what the action cannot do without and returns the
action, so anything optional is chained onto it:

```java
conversation.say("greeting", "Thanks for calling Dr. Seda.")
        .spokenMessage("Thanks for calling Dr. say-duh.")
        .voice("voice-1");
```

## Asking questions

`ask` returns the question so you can chain what it accepts:

```java
conversation.ask("ask-zip", "What's your ZIP code?")
        .acceptNumber(number -> number.minLength(5).maxLength(5));

conversation.ask("menu", "Say billing or press 1. Say support or press 2.")
        .acceptMenu(new MenuOption("1", "billing"), new MenuOption("2", "support"))
        .allowHelp();

conversation.ask("confirm", "Is that right?").acceptYesNo();

// Web chat controls
conversation.ask("pick", "Which order?")
        .showChoices(new Choice("A-1", "Tea set"), new Choice("A-2", "Mugs"));

// Let BotRunner interpret a free-form answer for you
conversation.ask("reason", "How can we help today?")
        .acceptNaturalLanguage(nlp -> nlp
                .intents(new NlpIntent("cancel", "Wants to cancel"), new NlpIntent("billing", "Has a billing question"))
                .entities(new NlpEntity("orderId").description("The order number").dataType("integer")));
```

| You accept                | You receive                                                        |
|---------------------------|--------------------------------------------------------------------|
| `acceptText`              | `StringAnswerReceived`                                             |
| `acceptNumber`            | `NumericAnswerReceived`                                            |
| `acceptYesNo`             | `YesNoAnswerReceived`                                              |
| `acceptMenu`              | `DtmfAnswerReceived`                                               |
| `acceptNaturalLanguage`   | `NlpAnswerReceived`                                                |
| `allowHelp` / `allowDontKnow` / `allowWait` | `UserWantsHelp` / `UserDoesntKnow` / `UserNeedsTime` then `UserIsReady` |
| anything, unusable answer | `InvalidAnswerReceived` (silence, noise, or no match)              |

All of the answers except `InvalidAnswerReceived` implement `Answer`, which carries the question's
name and what the person said.

## Variables and tags

Variables are named text values that live as long as the conversation. Read and write them freely;
the SDK works out what changed.

```java
conversation.variables().set("name", "Dana");
String name = conversation.variables().get("name");                           // null when not set

conversation.variables().set("card", number, VariableOption.SENSITIVE);         // kept out of transcripts
conversation.variables().set("tier", "gold", VariableOption.SHARE_WITH_AGENT);  // shown to a human agent on handoff

conversation.variables().set("order", new Order(42, List.of("tea")));           // stored as JSON
Optional<Order> order = conversation.variables().getJson("order", Order.class);
int visits = conversation.variables().getInt("visits").orElse(0);

conversation.variables().remove("scratch");

conversation.tags().add("billing");
```

Use `Placeholder.variable("name")` inside any text BotRunner speaks or sends to have the variable's
value filled in at that moment, and `Placeholder.secret("api-key")` for an application secret.

Some settings are kept in the conversation too, each with a getter and a setter: `language`,
`timeZone`, `failures` (a counter for your own retry logic), `saveCustomerHistory`,
`customerHistoryDetails`, `parkConversation` and `parkingMinutes`, e.g.
`conversation.setTimeZone("America/Chicago")`.

## Routing a larger bot

`BotRouter` sends each turn to a function, so the bot does not become one long switch:

```java
BotRouter router = new BotRouter()
        .onStart(this::greet)                               // first turn of a conversation
        .on("ask-name", this::handleName)                   // what follows the action named "ask-name"
        .onEvent(ConversationEnded.class, this::saveNotes)  // an event type, whatever came before
        .otherwise(this::fallback);

server.createContext("/botrunner", bot.httpHandler(router));
```

## Languages

`conversation.language()` is the language the bot speaks and listens in; it starts as `en-US`.
Language codes are in `Languages`, e.g. `Languages.Spanish.MEXICO`. To keep your wording per
language, pass a `MessageCatalog` to `BotRunner.builder().messages(...)` at startup and read it with
`conversation.text("greeting")`.

## Who is on the other end

For web chat, email and text conversations, `conversation.sender()` describes the person. The
identity members (`id()`, `name()`, `email()`, `phone()`, `attribute(...)`) are only filled in when
`sender().isVerified()` is true. Everything else there is supplied by the sender and proves nothing.

For calls, `conversation.userNumber()` and `conversation.botNumber()` are the two phone numbers.

## Handing off

```java
conversation.say("hold", "Let me get someone for you.");
conversation.dialSkill("find-agent", "reception");
// next turn: ConnectionMade -> conversation.connect("bridge"), or ConnectionMissed -> take a message
```

`enterQueue` holds the caller in a call queue, `connectWithTranslation` bridges with live
translation, `transferToBot` hands the caller to another of your bots, and `recordMessage` takes a
voicemail.

## Language models

Hand part of the conversation to a language model by queueing an `LlmChat`. You describe the job
and the ways it can end; the model talks to the person and comes back with an `LlmComplete` event.

```java
conversation.add(new LlmChat("book", new Prompt()
        .topic("Book an appointment for the caller.")
        .tools(new RequestInput())
        .outcomes(ExpectedOutcome.values("BOOKED", "Booked", "An appointment was agreed.",
                new Field("day", "The day"), new Field("time", "The time")))));

// later
case LlmComplete done when !done.outcome().isFailure() -> {
    String day = done.outcome().values().get("day");
}
```

Add `FunctionCall` tools to let the model call your code: you receive `LlmToolCalls` and reply with
`conversation.answerToolCalls(...)`. `LlmOnePass` runs the model once on a piece of text without
talking to the person, and `conversation.analyze(...)` is a lighter way to classify or extract from
text you already have.

## Secrets and files

Secrets and files attached to your application are listed in `conversation.secretNames()` and
`conversation.files()`. Fetch them with your bot's own application token:

```java
String apiKey = conversation.getSecret(applicationToken, "crm-key");
BotFile prompt = conversation.getFile(applicationToken, "prompts/support.json");
```

Both calls block until BotRunner answers and throw `BotRunnerException` when it refuses.

## Hosting in a web framework

`BotRunner.process` does the work with no web framework: give it the `Authorization` header and the
request body, and send back the status and body it returns. The SDK has no dependency on Spring or
the servlet API; these snippets are all the glue you need.

Spring Boot:

```java
@RestController
class BotController {
    private final BotRunner bot = BotRunner.builder().accountId("...").applicationId("...").build();

    @PostMapping("/botrunner")
    ResponseEntity<String> webhook(@RequestHeader(value = "Authorization", required = false) String authorization,
                                   @RequestBody byte[] body) throws Exception {
        WebhookResult result = bot.process(authorization, body, FrontDesk::handle);
        return ResponseEntity.status(result.statusCode()).contentType(MediaType.APPLICATION_JSON).body(result.body());
    }
}
```

Jakarta servlet:

```java
@WebServlet("/botrunner")
public class BotServlet extends HttpServlet {
    private final BotRunner bot = BotRunner.builder().accountId("...").applicationId("...").build();

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        WebhookResult result;
        try {
            result = bot.process(request.getHeader("Authorization"), request.getInputStream(), FrontDesk::handle);
        } catch (IOException | RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ServletException(ex);
        }

        response.setStatus(result.statusCode());
        if (result.body() != null) {
            response.setContentType(WebhookResult.CONTENT_TYPE);
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write(result.body());
        }
    }
}
```

Anywhere else, such as a serverless function:

```java
WebhookResult result = bot.process(authorizationHeader, requestBody, handler);
// reply with result.statusCode() and, when not null, result.body() as application/json
```

Build the `BotRunner` once and reuse it: it keeps the keys it checks callers with. Exceptions thrown
by your handler come straight out of `process`, so your framework reports them as it would any other
failure.

## Testing your bot

`Conversation.fromJson` builds a conversation from a webhook body without any network or
authentication, and `toResponseJson` shows what would be sent back:

```java
Conversation conversation = Conversation.fromJson(Files.readString(Path.of("call-received.json")));
FrontDesk.handle(conversation);

assertEquals("ask-name", conversation.actions().getLast().name());
```

Sample webhook bodies are in [`spec/fixtures`](../spec/fixtures).

## Security

Every call is refused with `401` unless it carries a valid, unexpired token issued for your account
and application. Serve the webhook over HTTPS. If one endpoint serves several bots, use
`BotRunner.builder().authorize((accountId, applicationId) -> ...)` to decide which account and
application pairs to accept.

Refused calls are logged as warnings through `System.Logger` under the name
`com.veloquix.botrunner`, so they show up in whichever logging framework your application routes
the JDK's logging to.

## License

[MIT](LICENSE)
