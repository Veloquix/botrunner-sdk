"""Placeholders that BotRunner fills in wherever it speaks, sends, or prompts with your text."""


def variable(name: str) -> str:
    """Return a placeholder replaced with the conversation variable's value.

    An unknown variable becomes empty.
    """
    return f"$V{{{name}}}"


def secret(name: str) -> str:
    """Return a placeholder replaced with the application secret's value.

    The value is then masked out of the transcript. An unknown secret becomes empty.
    """
    return f"$S{{{name}}}"
