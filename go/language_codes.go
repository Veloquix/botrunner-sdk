package botrunner

import "slices"

// LanguageCodes returns every language code BotRunner can speak and understand, sorted.
func LanguageCodes() []string { return slices.Clone(languageCodes) }
