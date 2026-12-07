package dev.bum.common.service.paymentgateway.notification;

public sealed interface GatewayPaymentNotificationResponse
        permits CardPaymentNotificationResponse, BankDepositNotificationResponse {
}
