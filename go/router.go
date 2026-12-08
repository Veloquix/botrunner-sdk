package botrunner

import (
	"context"
	"reflect"
)

// Handler is your bot. BotRunner calls it every time something happens in a conversation; look
// at the conversation's Event, queue what should happen next on the conversation, and return.
type Handler interface {
	Handle(ctx context.Context, c *Conversation) error
}

// HandlerFunc adapts a function to a [Handler].
type HandlerFunc func(ctx context.Context, c *Conversation) error

// Handle calls f.
func (f HandlerFunc) Handle(ctx context.Context, c *Conversation) error { return f(ctx, c) }

// Router is a [Handler] that sends each turn to the function registered for it, so a larger bot
// does not become one long switch. Routes are tried in this order: by event type, the start of
// a conversation, the name of the last action, then the fallback. Register the routes before
// the bot starts serving.
type Router struct {
	byEvent  []eventRoute
	byAction map[string]HandlerFunc
	start    HandlerFunc
	fallback HandlerFunc
}

type eventRoute struct {
	eventType reflect.Type
	handler   HandlerFunc
}

// NewRouter returns an empty router.
func NewRouter() *Router {
	return &Router{byAction: map[string]HandlerFunc{}}
}

// OnStart handles the first turn of a conversation, before any action has run.
func (r *Router) OnStart(handler HandlerFunc) *Router {
	r.start = handler
	return r
}

// OnEvent handles every event of the same type as event, whatever the last action was. Pass an
// empty event of the type you mean, such as &botrunner.ConversationEnded{}.
func (r *Router) OnEvent(event Event, handler HandlerFunc) *Router {
	r.byEvent = append(r.byEvent, eventRoute{eventType: reflect.TypeOf(event), handler: handler})
	return r
}

// On handles what follows the action with this name, e.g. the answer to a question.
func (r *Router) On(actionName string, handler HandlerFunc) *Router {
	r.byAction[actionName] = handler
	return r
}

// Otherwise handles anything no other route matched.
func (r *Router) Otherwise(handler HandlerFunc) *Router {
	r.fallback = handler
	return r
}

// Handle sends the turn to the first route that matches; it does nothing when none does.
func (r *Router) Handle(ctx context.Context, c *Conversation) error {
	eventType := reflect.TypeOf(c.Event)
	for _, route := range r.byEvent {
		if route.eventType == eventType {
			return route.handler(ctx, c)
		}
	}

	if c.LastAction == "" && r.start != nil {
		return r.start(ctx, c)
	}
	if handler, ok := r.byAction[c.LastAction]; ok && c.LastAction != "" {
		return handler(ctx, c)
	}
	if r.fallback != nil {
		return r.fallback(ctx, c)
	}
	return nil
}
