"""The three scenarios every language's SDK implements; all must produce the same response JSON."""

from __future__ import annotations

from datetime import date, time, timedelta
from uuid import UUID

from veloquix_botrunner import (
    BackgroundListener,
    CallbackPrompts,
    CallReceived,
    ChannelType,
    Choice,
    ClearAudio,
    CloseChannel,
    CloseConnection,
    CloseStrategy,
    ConnectCall,
    Conversation,
    Documentation,
    DocumentationFile,
    DocumentSearch,
    EnterQueue,
    ExpectedOutcome,
    Field,
    FunctionCall,
    InputMode,
    KeyTrigger,
    LLMChat,
    LLMOnePass,
    MenuOption,
    NLPEntity,
    NLPIntent,
    OutboundDial,
    Prompt,
    PromptFile,
    Ready,
    Replacement,
    RequestInput,
    Speaker,
    StringAnswerReceived,
    ToolResult,
    TypedField,
    placeholder,
)

from . import fixtures

SECONDARY = UUID("00000000-0000-0000-0000-000000000003")


def conversation_from(name: str) -> Conversation:
    return Conversation.from_json(fixtures.read(name), account_id="1001", application_id="app-1")


def test_call_received_greets_and_asks() -> None:
    conversation = conversation_from("requests/call-received.json")

    assert isinstance(conversation.event, CallReceived)
    assert conversation.last_action is None
    assert conversation.channel == ChannelType.PHONE
    assert conversation.user_number == "+15551230001"
    assert conversation.bot_number == "+15559870000"
    assert conversation.language == "en-US"
    assert conversation.save_customer_history
    assert conversation.event.sip_headers["X-Campaign"] == "spring"

    conversation.variables["greeted"] = "yes"
    conversation.tags.add("inbound")
    conversation.say(
        "greeting", "Thanks for calling Dr. Seda.", spoken_message="Thanks for calling Dr. say-duh."
    )
    (
        conversation.ask("ask-reason", "How can we help?")
        .accept_menu(MenuOption("1", ["appointment", "booking"]), MenuOption("2", ["billing"]))
        .allow_help()
        .allow_wait("Take your time.", "Are you still there?", max_minutes=2)
        .with_voice_timeouts(silence=timedelta(seconds=6), pause=timedelta(milliseconds=800))
    )

    fixtures.assert_matches("responses/call-received.json", conversation.to_response_json())


def test_chat_answer_updates_variables_and_tags() -> None:
    conversation = conversation_from("requests/chat-answer.json")

    answer = conversation.event
    assert isinstance(answer, StringAnswerReceived)
    assert answer.value == "Dana"
    assert answer.question_name == "ask-name"
    assert conversation.last_action == "ask-name"
    assert conversation.channel == ChannelType.CHAT
    assert conversation.language == "es-MX"
    assert conversation.failures == 2
    assert conversation.variables.is_sensitive("pin")
    assert conversation.variables.is_shared_with_agent("customer.tier")
    assert conversation.sender.is_verified
    assert conversation.sender.name == "Dana Reyes"
    assert conversation.sender.attribute("accountId") == "A-17"
    assert conversation.sender.channel == "webchat"
    assert conversation.sender.address == "chat-123"
    assert conversation.sender.page_url == "https://shop.example.test/help"
    assert len(conversation.transcript) == 2
    assert conversation.transcript[1].speaker == Speaker.USER
    assert conversation.customer_history is not None
    assert conversation.customer_history.customer is not None
    assert conversation.customer_history.customer.name == "Dana Reyes"
    assert conversation.customer_history.conversations[0].summary == "Asked about a late order."
    assert conversation.secret_names == ["crm-key"]
    assert conversation.files == ["prompts/support.json", "docs/returns.md"]
    assert len(conversation.tags) == 2

    conversation.variables["name"] = answer.value
    conversation.variables["customer.tier"] = "platinum"
    conversation.variables.set("card", "4111111111111111", sensitive=True)
    conversation.variables.set("visits", 3)
    del conversation.variables["scratch"]
    conversation.failures = 0
    conversation.time_zone = "America/Chicago"
    conversation.park_conversation = True
    conversation.parking_minutes = 30
    conversation.customer_history_details = "asked about order 42"
    conversation.expect_contacts("+15551230001", "dana@example.test", "code:123456")
    conversation.tags.add("returning")
    conversation.tags.add("vip")
    conversation.tags.discard("billing")

    conversation.say("thanks", f"Gracias, {placeholder.variable('name')}.")
    (
        conversation.ask("ask-topic", "¿En qué podemos ayudarte?")
        .show_choices(Choice("order", "Mi pedido"), Choice("other", "Otra cosa"))
        .accept_natural_language(
            instructions="Summarize what the customer wants in one sentence.",
            intents=[NLPIntent("order", "Asking about an order"), NLPIntent("other", "Anything else")],
            entities=[NLPEntity("orderId", "The order number", "integer", required=True)],
        )
        .with_chat_timeouts(silence=timedelta(0))
    )

    fixtures.assert_matches("responses/chat-answer.json", conversation.to_response_json())


def test_ready_every_action() -> None:
    conversation = conversation_from("requests/ready.json")

    assert isinstance(conversation.event, Ready)
    assert conversation.secondary is not None
    assert conversation.secondary.id == SECONDARY
    assert conversation.secondary.channels.phone is not None
    assert conversation.secondary.channels.phone.is_outbound

    audio = bytes([0, 1, 2, 3, 250, 251, 252, 253])

    conversation.say(
        "say",
        "Hello.",
        channel=ChannelType.SMS,
        language="fr-FR",
        voice="voice-1",
        uses_ssml=True,
        connection_id=SECONDARY,
    )
    conversation.play_audio("play", audio, repeat_count=2)
    conversation.send_dtmf("keys", "1#")
    conversation.send_sms("text", "Your code is 1234.", to_number="+15550001111")
    conversation.analyze(
        "analyze",
        "I want to cancel",
        instructions="Why are they calling?",
        intents=[NLPIntent("cancel", "Wants to cancel")],
        entities=[NLPEntity("reason", allowed_values=["price", "moving"])],
        sensitive=True,
    )
    conversation.add(
        LLMChat(
            name="chat",
            chat_name="booking",
            initial_message="I need an appointment",
            max_rounds=8,
            sensitive=True,
            allow_omnichannel=True,
            voice="voice-2",
            replacements=[Replacement(r"Dr\. Seda", "Dr. Seda")],
            spoken_replacements=[Replacement("Seda", "say-duh")],
            prompt=Prompt(
                topic="Book an appointment for the caller.",
                role="A friendly scheduler.",
                documentation=Documentation("We are open 9 to 5 on weekdays."),
                max_seconds=60,
                max_total_rounds=10,
                max_interactive_rounds=4,
                tools=[
                    RequestInput(),
                    DocumentSearch(
                        name="policies",
                        description="Search office policies.",
                        collection_name="policies",
                        search_tags=["office"],
                    ),
                    FunctionCall(
                        name="findSlots",
                        description="Finds open appointment slots.",
                        parameters=[TypedField("day", "The day to search", "string")],
                        response_description="The open slots.",
                        response_values=[TypedField("slots", "Comma-separated times")],
                    ),
                ],
                outcomes=[
                    ExpectedOutcome.values(
                        "BOOKED",
                        "Booked",
                        "An appointment was booked.",
                        Field("day", "The day"),
                        Field("time", "The time"),
                    ),
                    ExpectedOutcome.text(
                        "MESSAGE", "Message", "The caller left a message.", "The message, word for word."
                    ),
                    ExpectedOutcome.json(
                        "TICKET", "Ticket", "A ticket is needed.", TypedField("priority", "low or high")
                    ),
                    ExpectedOutcome.json("RAW", "Raw", "Raw JSON.", schema='{"type":"object"}'),
                ],
                properties=[Field("callerName", "Dana")],
            ),
        )
    )
    conversation.add(
        LLMOnePass(
            name="one-pass",
            input="Tuesday at 3",
            prompt=PromptFile(
                path="prompts/support.json", documentation=DocumentationFile("docs/returns.md")
            ),
        )
    )
    conversation.answer_tool_calls(
        "tool-results",
        "booking",
        ToolResult("findSlots", {"slots": "15:00,16:00"}),
        ToolResult.failed("lookup", "not found"),
    )
    conversation.listen(
        "listen", ["agent", "representative"], stop_on_trigger=True, interrupt_current_step=False
    )
    conversation.add(BackgroundListener(name="listen-key", triggers=[KeyTrigger("zero", "0")]))
    conversation.stop_listening("stop-listening", listener_name="listen")
    conversation.dial(
        "dial", "+15554440002", timeout_seconds=20, present_caller_number=True, detect_answering_machine=False
    )
    conversation.dial_skill("dial-skill", "reception", timeout_seconds=25, use_queue=True)
    conversation.connect_call_to_skill("connect-call", "sales")
    conversation.connect_call(
        "connect-call-agent",
        ConnectCall.agent(UUID("00000000-0000-0000-0000-000000000080")),
        polite_hangup="Sorry, the caller hung up.",
        timeout_seconds=20,
    )
    conversation.connect_call(
        "connect-call-location", ConnectCall.location(UUID("00000000-0000-0000-0000-000000000081"))
    )
    conversation.add(
        OutboundDial(name="call-out", to="+15551230001", from_number="+15559870000", timeout_seconds=15)
    )
    conversation.connect("connect", on_hangup=CloseStrategy.KEEP_ALIVE_FOR_USER)
    conversation.connect_with_translation("connect-translated", "es-MX")
    conversation.add(CloseConnection(name="close-agent", connection_id=SECONDARY))
    conversation.add(CloseChannel(name="close-sms", channel=ChannelType.SMS))
    conversation.add(ClearAudio(name="clear"))
    conversation.add(
        EnterQueue(
            name="queue",
            queue_id=UUID("00000000-0000-0000-0000-000000000080"),
            update_every_seconds=30,
            offer_callback=True,
            close_strategy=CloseStrategy.KEEP_ALIVE,
            callback_prompts=CallbackPrompts(offer="Want a callback in {minutes} minutes?"),
        )
    )
    conversation.leave_queue("leave-queue")
    conversation.request_callback("callback", number="+15551230001")
    conversation.transfer_to_bot(
        "transfer",
        UUID("00000000-0000-0000-0000-000000000061"),
        reason="billing question",
        timeout_seconds=10,
    )
    conversation.record_message(
        "voicemail", skill_id=UUID("00000000-0000-0000-0000-000000000099"), max_seconds=90
    )
    (
        conversation.ask_with_audio("ask-audio", audio, repeat_count=1)
        .accept_number(
            min_length=4,
            max_length=6,
            allow_decimal=True,
            pattern=r"^\d+$",
            finish_key="#",
            mode=InputMode.KEYPAD,
        )
        .accept_text(min_length=1, max_length=50, mode=InputMode.VOICE)
        .accept_yes_no()
        .allow_dont_know()
        .show_yes_no_buttons(yes_label="Sí", no_label="No")
        .show_date_picker(minimum=date(2026, 1, 1), maximum=date(2026, 12, 31))
        .show_time_picker(minimum=time(9, 0), maximum=time(17, 30), step_seconds=900)
        .show_email_field()
        .show_phone_number_field()
        .show_call_in(number_to_call="+15559870000", instructions="Keep this chat open.")
        .with_sms_timeouts(silence=timedelta(seconds=120), pause=timedelta(seconds=5))
    )
    conversation.end("goodbye")

    fixtures.assert_matches("responses/ready.json", conversation.to_response_json())
