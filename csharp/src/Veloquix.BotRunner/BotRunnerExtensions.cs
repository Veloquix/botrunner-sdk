using System;
using System.Threading;
using System.Threading.Tasks;
using Microsoft.AspNetCore.Builder;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Routing;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.DependencyInjection.Extensions;
using Microsoft.Extensions.Logging;

namespace Veloquix.BotRunner;

/// <summary>Wires a bot into an ASP.NET Core application.</summary>
public static class BotRunnerExtensions
{
    /// <summary>
    /// Registers your bot. <typeparamref name="THandler"/> is created once per call, so it can take
    /// scoped services in its constructor.
    /// </summary>
    public static IServiceCollection AddBotRunner<THandler>(this IServiceCollection services, Action<BotRunnerOptions> configure)
        where THandler : class, IBotHandler
    {
        services.AddScoped<IBotHandler, THandler>();
        return services.AddBotRunnerCore(configure);
    }

    /// <summary>Registers a ready-made handler instance, such as a <see cref="BotRouter"/>, as your bot.</summary>
    public static IServiceCollection AddBotRunner(this IServiceCollection services, IBotHandler handler, Action<BotRunnerOptions> configure)
    {
        ArgumentNullException.ThrowIfNull(handler);
        services.AddSingleton(handler);
        return services.AddBotRunnerCore(configure);
    }

    /// <summary>Registers a single function as your bot.</summary>
    public static IServiceCollection AddBotRunner(this IServiceCollection services, Func<Conversation, CancellationToken, Task> handler,
        Action<BotRunnerOptions> configure)
    {
        ArgumentNullException.ThrowIfNull(handler);
        return services.AddBotRunner(new BotRouter().Otherwise(handler), configure);
    }

    /// <summary>
    /// Receives BotRunner's calls at <paramref name="pattern"/>; give that URL to Veloquix as your bot's
    /// webhook. Returns the endpoint so you can attach filters or metadata to it.
    /// </summary>
    public static IEndpointConventionBuilder MapBotRunner(this IEndpointRouteBuilder endpoints, string pattern)
        => endpoints.MapPost(pattern, async (HttpContext http) =>
        {
            var webhook = http.RequestServices.GetRequiredService<BotRunnerWebhook>();
            var handler = http.RequestServices.GetRequiredService<IBotHandler>();

            var result = await webhook.ProcessAsync(http.Request.Headers.Authorization.ToString(), http.Request.Body, handler,
                http.RequestAborted);

            http.Response.StatusCode = result.StatusCode;
            if (result.Body != null)
            {
                http.Response.ContentType = WebhookResult.ContentType;
                await http.Response.WriteAsync(result.Body, http.RequestAborted);
            }
        });

    private static IServiceCollection AddBotRunnerCore(this IServiceCollection services, Action<BotRunnerOptions> configure)
    {
        ArgumentNullException.ThrowIfNull(configure);

        var options = new BotRunnerOptions();
        configure(options);
        options.Validate();

        services.TryAddSingleton(options);
        services.TryAddSingleton(provider => new BotRunnerWebhook(options, provider.GetService<ILogger<BotRunnerWebhook>>()));
        return services;
    }
}
