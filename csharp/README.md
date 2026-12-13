# BotRunner SDK for .NET

Handle Veloquix BotRunner webhooks in an ASP.NET Core app. Requires .NET 10 or later.

## Install

```sh
dotnet nuget add source https://code.veloquix.com/api/packages/Veloquix/nuget/index.json --name veloquix
dotnet add package Veloquix.BotRunner
```

## Receive a webhook

Set `BotRunner:AccountId` and `BotRunner:ApplicationId` in your ASP.NET Core configuration. Replace `Program.cs` in an ASP.NET Core web app with this example. It asks callers for their name and uses the answer.

```csharp
using System.Threading;
using System.Threading.Tasks;
using Microsoft.AspNetCore.Builder;
using Veloquix.BotRunner;
using Veloquix.BotRunner.Events;

var builder = WebApplication.CreateBuilder(args);
builder.Services.AddBotRunner<FrontDesk>(options =>
{
    options.AccountId = builder.Configuration["BotRunner:AccountId"];
    options.ApplicationId = builder.Configuration["BotRunner:ApplicationId"];
});

var app = builder.Build();
app.MapBotRunner("/botrunner");
app.Run();

public class FrontDesk : IBotHandler
{
    public Task HandleAsync(Conversation conversation, CancellationToken cancellationToken)
    {
        switch (conversation.Event)
        {
            case CallReceived:
                conversation.Ask("ask-name", "Who am I speaking with?").AcceptText();
                break;
            case StringAnswerReceived answer when answer.QuestionName == "ask-name":
                conversation.Say("greeting", $"Nice to meet you, {answer.Value}.");
                conversation.End("goodbye");
                break;
        }

        return Task.CompletedTask;
    }
}
```

Give Veloquix your public HTTPS webhook URL, such as `https://your-host/botrunner`, then call your bot to try it.

See the [.NET guide](https://code.veloquix.com/Veloquix/botrunner-sdk/src/branch/trunk/csharp/Guide.md) for more question types, conversation state, handoffs, and hosting options.
