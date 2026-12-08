package botrunner

import (
	"slices"
	"strings"
)

// Tags are the conversation's tags: short labels for reporting and searching, such as "billing"
// or "escalated". Add and remove them freely; the SDK reports what changed with your response.
type Tags struct {
	original []string
	current  []string
}

func newTags(original []string) *Tags {
	t := &Tags{original: slices.Clone(original)}
	for _, tag := range original {
		if !slices.Contains(t.current, tag) {
			t.current = append(t.current, tag)
		}
	}
	return t
}

// Len returns how many tags the conversation has.
func (t *Tags) Len() int { return len(t.current) }

// Has reports whether the conversation has the tag.
func (t *Tags) Has(tag string) bool { return slices.Contains(t.current, tag) }

// All returns the conversation's tags.
func (t *Tags) All() []string { return slices.Clone(t.current) }

// Add adds a tag; adding one that is already there does nothing.
func (t *Tags) Add(tag string) {
	if strings.TrimSpace(tag) != "" && !t.Has(tag) {
		t.current = append(t.current, tag)
	}
}

// Remove removes a tag and reports whether it was there.
func (t *Tags) Remove(tag string) bool {
	index := slices.Index(t.current, tag)
	if index < 0 {
		return false
	}
	t.current = slices.Delete(t.current, index, index+1)
	return true
}

func (t *Tags) added() []string {
	var added []string
	for _, tag := range t.current {
		if !slices.Contains(t.original, tag) {
			added = append(added, tag)
		}
	}
	return added
}

// Every copy of a removed tag is named so none is left behind.
func (t *Tags) removed() []string {
	var removed []string
	for _, tag := range t.original {
		if !t.Has(tag) {
			removed = append(removed, tag)
		}
	}
	return removed
}
