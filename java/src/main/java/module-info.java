/**
 * The Veloquix BotRunner SDK: receives BotRunner's webhook calls, checks where they come from, and
 * gives your bot a conversation to work with.
 */
module com.veloquix.botrunner {
    requires transitive com.fasterxml.jackson.databind;
    requires transitive jdk.httpserver;
    requires com.fasterxml.jackson.annotation;
    requires com.fasterxml.jackson.datatype.jsr310;
    requires java.net.http;

    exports com.veloquix.botrunner;
    exports com.veloquix.botrunner.events;
    exports com.veloquix.botrunner.actions;

    opens com.veloquix.botrunner to com.fasterxml.jackson.databind;
    opens com.veloquix.botrunner.events to com.fasterxml.jackson.databind;
    opens com.veloquix.botrunner.actions to com.fasterxml.jackson.databind;
    opens com.veloquix.botrunner.internal to com.fasterxml.jackson.databind;
}
