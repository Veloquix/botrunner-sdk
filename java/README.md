# BotRunner SDK for Java

Handle Veloquix BotRunner webhooks in a Java app. Requires Java 21 or later.

## Install

Add the Veloquix repository and BotRunner dependency to your Maven project. Replace `RELEASE_VERSION` with the version shown under [Releases](https://code.veloquix.com/Veloquix/botrunner-sdk/releases).

```xml
<repositories>
  <repository>
    <id>veloquix</id>
    <url>https://code.veloquix.com/api/packages/Veloquix/maven</url>
  </repository>
</repositories>

<dependencies>
  <dependency>
    <groupId>com.veloquix</groupId>
    <artifactId>botrunner</artifactId>
    <version>RELEASE_VERSION</version>
  </dependency>
</dependencies>
```

## Receive a webhook

Set `BOTRUNNER_ACCOUNT_ID` and `BOTRUNNER_APPLICATION_ID` to your bot's IDs. This example uses the JDK's HTTP server and asks callers for their name.

```java
import com.sun.net.httpserver.HttpServer;
import com.veloquix.botrunner.BotRunner;
import com.veloquix.botrunner.Conversation;
import com.veloquix.botrunner.events.CallReceived;
import com.veloquix.botrunner.events.StringAnswerReceived;
import java.net.InetSocketAddress;

public final class FrontDesk {
    public static void main(String[] args) throws Exception {
        BotRunner bot = BotRunner.builder()
                .accountId(System.getenv("BOTRUNNER_ACCOUNT_ID"))
                .applicationId(System.getenv("BOTRUNNER_APPLICATION_ID"))
                .build();

        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        server.createContext("/botrunner", bot.httpHandler(FrontDesk::handle));
        server.start();
    }

    static void handle(Conversation conversation) {
        switch (conversation.event()) {
            case CallReceived call ->
                conversation.ask("ask-name", "Who am I speaking with?").acceptText();
            case StringAnswerReceived answer when "ask-name".equals(answer.questionName()) -> {
                conversation.say("greeting", "Nice to meet you, " + answer.value() + ".");
                conversation.end("goodbye");
            }
            default -> { }
        }
    }
}
```

Run the server and give Veloquix your public HTTPS webhook URL, such as `https://your-host/botrunner`. Call your bot to try it.

See the [Java guide](Guide.md) for more question types, conversation state, handoffs, and hosting with Spring Boot or a servlet.
