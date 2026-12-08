import { Buffer } from "node:buffer";
import type { ChannelType, Speaker } from "./enums.js";

/** One party in the conversation: the person who reached the bot, or someone the bot dialed. */
export interface Connection {
  /** The connection's id. */
  id: string;
  /** The channels open on the connection. */
  channels: Channels;
}

/** The channels open on a connection; a channel that is not open is `undefined`. */
export interface Channels {
  /** The phone call, when there is one. */
  phone?: PhoneChannel;
  /** The text message thread, when there is one. */
  sms?: SmsChannel;
  /** The web chat, when there is one. */
  chat?: ChatChannel;
}

/** A phone call. */
export interface PhoneChannel {
  /** The person's phone number. */
  userNumber?: string;
  /** The bot's phone number. */
  botNumber?: string;
  /** True when the bot placed the call. */
  isOutbound: boolean;
  /** True when the call looks like spam or an autodialer. */
  mayBeJunk: boolean;
  /** When the channel opened. */
  channelStarted: Date;
  /** When the channel closed, once it has. */
  channelEnded?: Date;
}

/** A text message thread. */
export interface SmsChannel {
  /** The person's phone number. */
  userNumber?: string;
  /** The bot's phone number. */
  botNumber?: string;
  /** True when the bot sent the first message. */
  isOutbound: boolean;
  /** When the channel opened. */
  channelStarted: Date;
  /** When the channel closed, once it has. */
  channelEnded?: Date;
}

/** A web chat. */
export interface ChatChannel {
  /** The site the chat was opened from. */
  origin?: string;
  /** When the channel opened. */
  channelStarted: Date;
  /** When the channel closed, once it has. */
  channelEnded?: Date;
}

/** One line of what has been said in the conversation. */
export interface TranscriptLine {
  /** The connection the line was said on. */
  connectionId: string;
  /** The channel the line was said on. */
  channelType: ChannelType;
  /** The name of the action that produced the line. */
  action?: string;
  /** The language of the line. */
  languageCode?: string;
  /** What was said. */
  text?: string;
  /** How BotRunner interpreted the line, when it did. */
  parseInfo?: string;
  /** Who said it. */
  speaker: Speaker;
  /** When it was said. */
  timestamp: Date;
  /** The LLM chat the line belongs to, if any. */
  chat?: string;
}

/**
 * What is known about the person from earlier conversations. Only present when the application
 * remembers conversations.
 */
export interface CustomerHistory {
  /** The customer on file, or `undefined` when the contact is new. */
  customer?: KnownCustomer;
  /** Their most recent remembered conversations, newest first. */
  conversations: PastConversation[];
}

/** A customer on file. */
export interface KnownCustomer {
  /** The customer's id. */
  id: number;
  /** The customer's name. */
  name?: string;
  /** Your own identifier for this person, when you set one. */
  customIdentifier?: string;
  /** The customer's phone number. */
  phoneNumber?: string;
  /** The customer's email address. */
  email?: string;
  /** Whether the customer may be sent text messages. */
  textingAllowed: boolean;
}

/** An earlier conversation with the same person. */
export interface PastConversation {
  /** The earlier conversation's id. */
  conversationId: string;
  /** Which of the account's bots ran it. */
  applicationId: string;
  /** The channels it used. */
  channels: string[];
  /** When it started. */
  started: Date;
  /** When it ended, once it had. */
  ended?: Date;
  /** A summary of what was said, with sensitive values left out. */
  summary?: string;
  /** The notes your bot stored in `conversation.customerHistoryDetails` that time. */
  clientDetails?: string;
}

/** A file attached to the application. */
export class BotFile {
  /** The file's path, as listed in `conversation.files`. */
  readonly path: string;
  /** The file's content type, when BotRunner reported one. */
  readonly contentType: string | undefined;
  /** The file's bytes. */
  readonly content: Uint8Array;

  /** @internal */
  constructor(path: string, contentType: string | undefined, content: Uint8Array) {
    this.path = path;
    this.contentType = contentType;
    this.content = content;
  }

  /** The content decoded as UTF-8 text. */
  asText(): string {
    return Buffer.from(this.content.buffer, this.content.byteOffset, this.content.byteLength).toString("utf8");
  }
}
