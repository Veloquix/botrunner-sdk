# BotRunner guide for Java

Start with the [webhook example](README.md) and use these patterns in your handler. See [BotRunner concepts](../Concepts.md) for how turns work and what to trust in a request.

## Questions

`acceptYesNo` produces a `YesNoAnswerReceived` event. Handle `InvalidAnswerReceived` to retry or take another path when BotRunner can't use the answer.

```java
conversation.ask("confirm", "Is that right?").acceptYesNo();
```

For web chat, you can also present a list of choices.

```java
conversation.ask("pick", "Which order?")
        .showChoices(new Choice("A-1", "Tea set"), new Choice("A-2", "Mugs"));
```

## Conversation state

Variables and tags persist across turns. The SDK sends changes back with your reply.

```java
conversation.variables().set("name", "Dana");
conversation.variables().set("tier", "gold", VariableOption.SHARE_WITH_AGENT);
conversation.tags().add("billing");
```

Use `VariableOption.SENSITIVE` when setting a sensitive variable. `Placeholder.variable("name")` inserts a variable into a message at runtime. To localize messages, set `BotRunner.builder().messages(...)` and use `conversation.text("greeting")`.

## Routing turns

Register handlers by event, conversation start, or the name of the last action. The router uses the first match in that order, then the fallback.

```java
BotRouter router = new BotRouter()
        .onStart(this::greet)
        .on("ask-name", this::handleName)
        .onEvent(ConversationEnded.class, this::saveNotes)
        .otherwise(this::fallback);

server.createContext("/botrunner", bot.httpHandler(router));
```

## Handing off a call

```java
conversation.say("hold", "Let me get someone for you.");
conversation.dialSkill("find-agent", "reception");
```

Handle `ConnectionMade` to connect the caller to the agent. Handle `ConnectionMissed` to try another destination or take a message.

## Language models

Queue `LlmChat` to let a model talk to the caller. Define named outcomes so your handler can decide what to do when it receives `LlmComplete`.

```java
conversation.add(new LlmChat("book", new Prompt()
        .topic("Book an appointment for the caller.")
        .tools(new RequestInput())
        .outcomes(ExpectedOutcome.values("BOOKED", "Booked", "An appointment was agreed.",
                new Field("day", "The day"), new Field("time", "The time")))));
```

To let the model call your code, add a `FunctionCall` tool. Handle `LlmToolCalls` and return the results with `answerToolCalls`.

## Application secrets and files

Pass your bot's application token to retrieve an attached secret or file.

```java
String apiKey = conversation.getSecret(applicationToken, "crm-key");
BotFile prompt = conversation.getFile(applicationToken, "prompts/support.json");
```

## Hosting

`BotRunner.process` does the work with no web framework: give it the `Authorization` header and the
request body, and send back the status and body it returns.

### Spring Boot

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

### Jakarta servlet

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

Reuse the same `BotRunner` instance across requests so it can cache signing keys.

For a webhook that serves multiple bots, use `BotRunner.builder().authorize(...)` to allow the account and application pairs you serve.

## Testing

Use a [sample request](../spec/fixtures) to exercise a handler locally.

```java
Conversation conversation = Conversation.fromJson(Files.readString(Path.of("call-received.json")));
FrontDesk.handle(conversation);

assertEquals("ask-name", conversation.actions().getLast().name());
```
