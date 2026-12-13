# BotRunner concepts

## Conversation turns

BotRunner sends a POST to your webhook when a conversation starts or when something happens, such as a caller answering a question. The SDK verifies the request and calls your handler with the current conversation. Check the event, queue named actions, and return. BotRunner runs those actions in order and saves any changes to conversation variables and tags.

Queue questions after actions that should run first. A question waits for an answer, which arrives in a later webhook request. Use the question name to match an answer to the right question. If a call or web chat has nothing left to do, BotRunner sends a `Stalled` event. The handler can queue more actions to continue the conversation. If it leaves the conversation idle again, BotRunner ends it.

## Webhook and sender identity

Expose your webhook over HTTPS. The SDK checks BotRunner's token and confirms it is for an account and application that your handler serves. It returns HTTP `401` when verification or authorization fails.

Webhook authentication identifies BotRunner. To identify the person in a messaging conversation, check the SDK's verified sender flag before using its verified identity fields.
