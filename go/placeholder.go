package botrunner

// VariablePlaceholder builds a placeholder that BotRunner replaces with the conversation
// variable's value wherever it speaks, sends, or prompts with your text; an unknown variable
// becomes empty.
func VariablePlaceholder(name string) string { return "$V{" + name + "}" }

// SecretPlaceholder builds a placeholder that BotRunner replaces with the application secret's
// value, which is then masked out of the transcript. An unknown secret becomes empty.
func SecretPlaceholder(name string) string { return "$S{" + name + "}" }
