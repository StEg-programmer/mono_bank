package md.mono_bank.common.dto;

import java.util.UUID;

public record NotificationCommand(UUID customerId, String type, String title, String text) {
}
