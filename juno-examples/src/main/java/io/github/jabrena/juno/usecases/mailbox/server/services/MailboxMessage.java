package io.github.jabrena.juno.usecases.mailbox.server.services;

import java.util.UUID;

/**
 * A mailbox message and the {@code YYYYMMDDHHMMSS} folder holding its file on the SD card.
 *
 * @since 0.1.0
 */
public record MailboxMessage(UUID uuid, MailboxText title, MailboxText body, MailboxText createAt, long directoryDate) {
}
