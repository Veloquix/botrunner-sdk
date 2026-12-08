package botrunner

// MessageCatalog is the bot's wording, by message key and language, so one bot can serve
// several languages. Fill it once at startup and read from it with [Conversation.Text]. The
// zero value is an empty catalog ready to use.
type MessageCatalog struct {
	messages map[string]map[string]string
}

// Add adds or replaces the wording of one message in one language and returns the catalog.
func (m *MessageCatalog) Add(key, languageCode, text string) *MessageCatalog {
	if m.messages == nil {
		m.messages = map[string]map[string]string{}
	}
	if m.messages[key] == nil {
		m.messages[key] = map[string]string{}
	}
	m.messages[key][languageCode] = text
	return m
}

// AddAll adds or replaces one message in several languages at once, keyed by language code,
// and returns the catalog.
func (m *MessageCatalog) AddAll(key string, textByLanguage map[string]string) *MessageCatalog {
	for languageCode, text := range textByLanguage {
		m.Add(key, languageCode, text)
	}
	return m
}

// Find returns the wording of a message in a language, and whether there is one.
func (m *MessageCatalog) Find(key, languageCode string) (string, bool) {
	if m == nil {
		return "", false
	}
	text, ok := m.messages[key][languageCode]
	return text, ok
}
